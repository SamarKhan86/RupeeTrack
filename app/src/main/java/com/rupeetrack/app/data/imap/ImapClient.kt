package com.rupeetrack.app.data.imap

import com.rupeetrack.app.data.prefs.ImapCredentials
import com.rupeetrack.app.domain.model.RawEmailMessage
import jakarta.mail.Address
import jakarta.mail.FetchProfile
import jakarta.mail.Folder
import jakarta.mail.Message
import jakarta.mail.Multipart
import jakarta.mail.Part
import jakarta.mail.Session
import jakarta.mail.UIDFolder
import jakarta.mail.search.AndTerm
import jakarta.mail.search.ComparisonTerm
import jakarta.mail.search.FromStringTerm
import jakarta.mail.search.OrTerm
import jakarta.mail.search.SearchTerm
import jakarta.mail.search.SentDateTerm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import java.util.Properties

data class ImapConnectionTestResult(
    val success: Boolean,
    val latencyMs: Long,
    val messageCount: Int? = null,
    val errorMessage: String? = null
)

data class ImapFetchResult(
    val uidValidity: Long,
    val highestUid: Long?,
    val messages: List<RawEmailMessage>,
    val isInitialSync: Boolean,
    val usedFallback30DayWindow: Boolean
)

sealed class ImapFetchStrategy {
    data class InitialSixMonths(val sinceDateEpochMs: Long) : ImapFetchStrategy()
    data class IncrementalByUid(val minUid: Long) : ImapFetchStrategy()
    data class FallbackThirtyDays(val sinceDateEpochMs: Long) : ImapFetchStrategy()
}

private val IST_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")

internal fun computeFetchStrategy(
    storedUidValidity: Long?,
    lastSyncedUid: Long?,
    serverUidValidity: Long,
    nowEpochMs: Long
): ImapFetchStrategy {
    val today = Instant.ofEpochMilli(nowEpochMs).atZone(IST_ZONE).toLocalDate()
    return when {
        lastSyncedUid == null -> {
            val since = today.minusMonths(6).atStartOfDay(IST_ZONE).toInstant().toEpochMilli()
            ImapFetchStrategy.InitialSixMonths(sinceDateEpochMs = since)
        }
        storedUidValidity != null && storedUidValidity != serverUidValidity -> {
            val since = today.minusDays(30).atStartOfDay(IST_ZONE).toInstant().toEpochMilli()
            ImapFetchStrategy.FallbackThirtyDays(sinceDateEpochMs = since)
        }
        else -> ImapFetchStrategy.IncrementalByUid(minUid = lastSyncedUid + 1L)
    }
}

internal fun <T> sortNewestFirst(
    items: List<T>,
    sentEpochMs: (T) -> Long,
    uid: (T) -> Long
): List<T> = items.sortedWith(
    compareByDescending<T> { sentEpochMs(it) }.thenByDescending { uid(it) }
)

interface ImapClient {
    suspend fun testConnection(credentials: ImapCredentials): ImapConnectionTestResult

    suspend fun fetchHdfcAlerts(
        credentials: ImapCredentials,
        storedUidValidity: Long?,
        lastSyncedUid: Long?,
        nowEpochMs: Long = System.currentTimeMillis(),
        batchSize: Int = JakartaImapClient.DEFAULT_BATCH_SIZE,
        onBatch: suspend (List<RawEmailMessage>) -> Unit = {}
    ): ImapFetchResult
}

/**
 * Read-only IMAPS client backed by Jakarta Mail (`org.eclipse.angus:angus-mail`).
 *
 * Always opens folders with [Folder.READ_ONLY] and `mail.imaps.peek = true` so
 * messages on the server are never marked read, moved, labeled, or deleted.
 */
class JakartaImapClient : ImapClient {

    override suspend fun testConnection(credentials: ImapCredentials): ImapConnectionTestResult =
        withContext(Dispatchers.IO) {
            val startNs = System.nanoTime()
            try {
                openReadOnlyStore(credentials) { _, folder ->
                    val latencyMs = (System.nanoTime() - startNs) / 1_000_000L
                    ImapConnectionTestResult(
                        success = true,
                        latencyMs = latencyMs,
                        messageCount = folder.messageCount
                    )
                }
            } catch (t: Throwable) {
                val latencyMs = (System.nanoTime() - startNs) / 1_000_000L
                ImapConnectionTestResult(
                    success = false,
                    latencyMs = latencyMs,
                    errorMessage = t.message ?: t::class.java.simpleName
                )
            }
        }

    override suspend fun fetchHdfcAlerts(
        credentials: ImapCredentials,
        storedUidValidity: Long?,
        lastSyncedUid: Long?,
        nowEpochMs: Long,
        batchSize: Int,
        onBatch: suspend (List<RawEmailMessage>) -> Unit
    ): ImapFetchResult = withContext(Dispatchers.IO) {
        openReadOnlyStore(credentials) { _, folder ->
            val uidFolder = folder as? UIDFolder
                ?: throw IllegalStateException("IMAP folder '${credentials.folder}' does not support UIDs")

            val serverUidValidity = uidFolder.uidValidity
            val strategy = computeFetchStrategy(
                storedUidValidity = storedUidValidity,
                lastSyncedUid = lastSyncedUid,
                serverUidValidity = serverUidValidity,
                nowEpochMs = nowEpochMs
            )

            val candidateMessages: Array<Message> = when (strategy) {
                is ImapFetchStrategy.InitialSixMonths -> {
                    val searchTerm = AndTerm(
                        SentDateTerm(ComparisonTerm.GE, Date(strategy.sinceDateEpochMs)),
                        hdfcSenderTerm()
                    )
                    folder.search(searchTerm)
                }
                is ImapFetchStrategy.FallbackThirtyDays -> {
                    val searchTerm = AndTerm(
                        SentDateTerm(ComparisonTerm.GE, Date(strategy.sinceDateEpochMs)),
                        hdfcSenderTerm()
                    )
                    folder.search(searchTerm)
                }
                is ImapFetchStrategy.IncrementalByUid -> {
                    val range = uidFolder.getMessagesByUID(strategy.minUid, UIDFolder.LASTUID)
                    if (range.isEmpty()) {
                        emptyArray()
                    } else {
                        folder.search(hdfcSenderTerm(), range)
                    }
                }
            }

            val allParsedMessages = mutableListOf<RawEmailMessage>()
            var highestUid: Long? = lastSyncedUid

            if (candidateMessages.isNotEmpty()) {
                val metadataProfile = buildHdfcFetchProfile()
                for (metaChunk in candidateMessages.toList().chunked(METADATA_CHUNK_SIZE)) {
                    folder.fetch(metaChunk.toTypedArray(), metadataProfile)
                }

                val sortedNewestFirst = sortNewestFirst(
                    items = candidateMessages.map { msg ->
                        val sentMs = (msg.sentDate ?: msg.receivedDate)?.time ?: 0L
                        Triple(msg, sentMs, uidFolder.getUID(msg))
                    },
                    sentEpochMs = { it.second },
                    uid = { it.third }
                )

                val chunkSize = batchSize.coerceAtLeast(1)

                for (chunk in sortedNewestFirst.chunked(chunkSize)) {
                    currentCoroutineContext().ensureActive()
                    val batchMessages = chunk.map { (msg, _, uid) ->
                        toRawEmailMessage(msg, uid)
                    }
                    if (batchMessages.isNotEmpty()) {
                        allParsedMessages.addAll(batchMessages)
                        onBatch(batchMessages)
                    }
                    val chunkMaxUid = chunk.maxOfOrNull { it.third }
                    if (chunkMaxUid != null && (highestUid == null || chunkMaxUid > highestUid)) {
                        highestUid = chunkMaxUid
                    }
                }
            }

            ImapFetchResult(
                uidValidity = serverUidValidity,
                highestUid = highestUid,
                messages = allParsedMessages,
                isInitialSync = strategy is ImapFetchStrategy.InitialSixMonths,
                usedFallback30DayWindow = strategy is ImapFetchStrategy.FallbackThirtyDays
            )
        }
    }

    private inline fun <T> openReadOnlyStore(
        credentials: ImapCredentials,
        block: (jakarta.mail.Store, Folder) -> T
    ): T {
        val props = buildImapProperties(credentials)

        val session = Session.getInstance(props)
        val store = session.getStore("imaps")
        var folder: Folder? = null
        try {
            store.connect(credentials.host, credentials.port, credentials.email, credentials.appPassword)
            folder = store.getFolder(credentials.folder)
            folder.open(Folder.READ_ONLY)
            return block(store, folder)
        } finally {
            try {
                if (folder != null && folder.isOpen) {
                    folder.close(false)
                }
            } catch (_: Throwable) {
            }
            try {
                if (store.isConnected) {
                    store.close()
                }
            } catch (_: Throwable) {
            }
        }
    }

    internal fun buildImapProperties(credentials: ImapCredentials): Properties =
        Properties().apply {
            put("mail.store.protocol", "imaps")
            put("mail.imaps.host", credentials.host)
            put("mail.imaps.port", credentials.port.toString())
            put("mail.imaps.ssl.enable", credentials.useSsl.toString())
            put("mail.imaps.ssl.checkserveridentity", "true")
            put("mail.imaps.peek", "true")
            put("mail.imaps.partialfetch", "false")
            put("mail.imaps.fetchsize", FETCH_SIZE_BYTES)
            put("mail.imaps.connectiontimeout", TIMEOUT_MS)
            put("mail.imaps.timeout", TIMEOUT_MS)
            put("mail.imaps.writetimeout", TIMEOUT_MS)
        }

    internal fun buildHdfcFetchProfile(): FetchProfile =
        FetchProfile().apply {
            add(FetchProfile.Item.ENVELOPE)
            add(UIDFolder.FetchProfileItem.UID)
            add("Message-ID")
        }

    private fun hdfcSenderTerm(): SearchTerm = OrTerm(
        FromStringTerm(PRIMARY_HDFC_SENDER),
        FromStringTerm(LEGACY_HDFC_SENDER)
    )

    private fun toRawEmailMessage(message: Message, uid: Long): RawEmailMessage {
        val messageIdHeader = message.getHeader("Message-ID")?.firstOrNull()?.trim()
        val messageId = messageIdHeader?.takeIf { it.isNotEmpty() } ?: "<uid-$uid@rupeetrack.local>"
        val from = formatAddresses(message.from)
        val subject = message.subject.orEmpty()
        val sentEpochMs = (message.sentDate ?: message.receivedDate)?.time ?: System.currentTimeMillis()
        val bodyParts = BodyParts()
        extractBodyParts(message, bodyParts)

        return RawEmailMessage(
            messageId = messageId,
            imapUid = uid,
            from = from,
            subject = subject,
            sentEpochMs = sentEpochMs,
            textBody = bodyParts.textBody,
            htmlBody = bodyParts.htmlBody
        )
    }

    private fun formatAddresses(addresses: Array<Address>?): String =
        addresses?.joinToString(", ") { it.toString() }.orEmpty()

    private class BodyParts(
        var textBody: String? = null,
        var htmlBody: String? = null
    )

    private fun extractBodyParts(part: Part, out: BodyParts) {
        when {
            part.isMimeType("text/plain") && out.textBody == null -> {
                out.textBody = part.content as? String
            }
            part.isMimeType("text/html") && out.htmlBody == null -> {
                out.htmlBody = part.content as? String
            }
            part.isMimeType("multipart/*") -> {
                val multipart = part.content as? Multipart ?: return
                for (i in 0 until multipart.count) {
                    extractBodyParts(multipart.getBodyPart(i), out)
                }
            }
        }
    }

    companion object {
        private const val PRIMARY_HDFC_SENDER = "alerts@hdfcbank.bank.in"
        private const val LEGACY_HDFC_SENDER = "alerts@hdfcbank.net"
        private const val TIMEOUT_MS = "15000"
        private const val FETCH_SIZE_BYTES = "1048576"
        private const val METADATA_CHUNK_SIZE = 200
        const val DEFAULT_BATCH_SIZE = 50
    }
}
