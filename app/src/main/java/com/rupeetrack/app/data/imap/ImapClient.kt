package com.rupeetrack.app.data.imap

import com.rupeetrack.app.data.prefs.ImapCredentials
import com.rupeetrack.app.domain.model.RawEmailMessage
import jakarta.mail.Address
import jakarta.mail.FetchProfile
import jakarta.mail.Folder
import jakarta.mail.FolderClosedException
import jakarta.mail.Message
import jakarta.mail.Multipart
import jakarta.mail.Part
import jakarta.mail.Session
import jakarta.mail.StoreClosedException
import jakarta.mail.UIDFolder
import jakarta.mail.search.AndTerm
import jakarta.mail.search.ComparisonTerm
import jakarta.mail.search.FromStringTerm
import jakarta.mail.search.OrTerm
import jakarta.mail.search.SearchTerm
import jakarta.mail.search.SentDateTerm
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.eclipse.angus.mail.imap.IMAPFolder
import java.io.IOException
import java.net.SocketTimeoutException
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

internal fun <T> orderCandidatesNewestFirst(messages: List<T>): List<T> =
    messages.asReversed()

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
class JakartaImapClient(
    private val logger: (String) -> Unit = {}
) : ImapClient {

    override suspend fun testConnection(credentials: ImapCredentials): ImapConnectionTestResult =
        withContext(Dispatchers.IO) {
            val startNs = System.nanoTime()
            try {
                logger("testConnection: connecting ${credentials.host}:${credentials.port}/${credentials.folder}")
                openReadOnlyStore(credentials) { _, folder ->
                    val latencyMs = (System.nanoTime() - startNs) / 1_000_000L
                    logger("testConnection: ok (${latencyMs}ms, count=${folder.messageCount})")
                    ImapConnectionTestResult(
                        success = true,
                        latencyMs = latencyMs,
                        messageCount = folder.messageCount
                    )
                }
            } catch (t: Throwable) {
                val latencyMs = (System.nanoTime() - startNs) / 1_000_000L
                logger("testConnection: failed (${latencyMs}ms) ${t::class.java.simpleName}: ${t.message}")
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
        logger("fetchHdfcAlerts: connecting ${credentials.host}:${credentials.port}/${credentials.folder} (lastUid=$lastSyncedUid)")
        try {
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

                val searchStartNs = System.nanoTime()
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
                val searchMs = (System.nanoTime() - searchStartNs) / 1_000_000L
                logger("fetchHdfcAlerts: strategy=${strategy::class.simpleName} matched=${candidateMessages.size} (${searchMs}ms)")

                val allParsedMessages = mutableListOf<RawEmailMessage>()
                var highestUid: Long? = lastSyncedUid

                if (candidateMessages.isNotEmpty()) {
                    val metadataProfile = buildHdfcFetchProfile()
                    val chunkSize = batchSize.coerceAtLeast(1)
                    val chunks = orderCandidatesNewestFirst(candidateMessages.toList()).chunked(chunkSize)

                    for ((index, chunk) in chunks.withIndex()) {
                        currentCoroutineContext().ensureActive()
                        val batchNum = index + 1
                        val fetchStartNs = System.nanoTime()
                        logger("fetchHdfcAlerts: batch $batchNum/${chunks.size} fetching ${chunk.size} msgs")
                        folder.fetch(chunk.toTypedArray(), metadataProfile)
                        val fetchMs = (System.nanoTime() - fetchStartNs) / 1_000_000L
                        logger("fetchHdfcAlerts: batch $batchNum/${chunks.size} fetched (${fetchMs}ms)")

                        val sortedChunk = sortNewestFirst(
                            items = chunk.map { msg ->
                                val sentMs = (msg.sentDate ?: msg.receivedDate)?.time ?: 0L
                                Triple(msg, sentMs, uidFolder.getUID(msg))
                            },
                            sentEpochMs = { it.second },
                            uid = { it.third }
                        )

                        val batchMessages = mutableListOf<RawEmailMessage>()
                        for ((msg, _, uid) in sortedChunk) {
                            currentCoroutineContext().ensureActive()
                            if (highestUid == null || uid > highestUid) {
                                highestUid = uid
                            }
                            try {
                                batchMessages.add(toRawEmailMessage(msg, uid))
                            } catch (t: Throwable) {
                                if (t is CancellationException) throw t
                                if (!folder.isOpen || isConnectionFailure(t)) throw t
                                logger("fetchHdfcAlerts: skipped malformed uid=$uid (${t::class.java.simpleName}: ${t.message})")
                            }
                        }
                        if (batchMessages.isNotEmpty()) {
                            allParsedMessages.addAll(batchMessages)
                            onBatch(batchMessages)
                        }
                    }
                }

                logger("fetchHdfcAlerts: complete total=${allParsedMessages.size} highestUid=$highestUid")
                ImapFetchResult(
                    uidValidity = serverUidValidity,
                    highestUid = highestUid,
                    messages = allParsedMessages,
                    isInitialSync = strategy is ImapFetchStrategy.InitialSixMonths,
                    usedFallback30DayWindow = strategy is ImapFetchStrategy.FallbackThirtyDays
                )
            }
        } catch (t: Throwable) {
            logger("fetchHdfcAlerts: error ${t::class.java.simpleName}: ${t.message}")
            throw t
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
            put("mail.imaps.connectiontimeout", CONNECTION_TIMEOUT_MS)
            put("mail.imaps.timeout", READ_TIMEOUT_MS)
            put("mail.imaps.writetimeout", WRITE_TIMEOUT_MS)
        }

    internal fun buildHdfcFetchProfile(): FetchProfile =
        FetchProfile().apply {
            add(FetchProfile.Item.ENVELOPE)
            add(UIDFolder.FetchProfileItem.UID)
            add(IMAPFolder.FetchProfileItem.MESSAGE)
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
                out.textBody = readTextPart(part)
            }
            part.isMimeType("text/html") && out.htmlBody == null -> {
                out.htmlBody = readTextPart(part)
            }
            part.isMimeType("multipart/*") -> {
                val multipart = part.content as? Multipart ?: return
                for (i in 0 until multipart.count) {
                    extractBodyParts(multipart.getBodyPart(i), out)
                }
            }
        }
    }

    private fun readTextPart(part: Part): String? {
        val content = runCatching { part.content }.getOrNull()
        if (content is String) return content
        return part.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    private fun isConnectionFailure(error: Throwable): Boolean {
        var current: Throwable? = error
        while (current != null) {
            if (current is FolderClosedException ||
                current is StoreClosedException ||
                current is SocketTimeoutException ||
                current is IOException
            ) {
                return true
            }
            current = current.cause
        }
        return false
    }

    companion object {
        private const val PRIMARY_HDFC_SENDER = "alerts@hdfcbank.bank.in"
        private const val LEGACY_HDFC_SENDER = "alerts@hdfcbank.net"
        private const val CONNECTION_TIMEOUT_MS = "15000"
        private const val READ_TIMEOUT_MS = "30000"
        private const val WRITE_TIMEOUT_MS = "15000"
        private const val FETCH_SIZE_BYTES = "1048576"
        const val DEFAULT_BATCH_SIZE = 20
    }
}
