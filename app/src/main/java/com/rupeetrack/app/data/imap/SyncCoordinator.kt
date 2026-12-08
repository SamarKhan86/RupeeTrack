package com.rupeetrack.app.data.imap

import com.rupeetrack.app.data.local.BalanceSnapshotDao
import com.rupeetrack.app.data.local.BalanceSnapshotEntity
import com.rupeetrack.app.data.local.MerchantRuleDao
import com.rupeetrack.app.data.local.SyncStateDao
import com.rupeetrack.app.data.local.SyncStateEntity
import com.rupeetrack.app.data.local.TransactionDao
import com.rupeetrack.app.data.local.TransactionEntity
import com.rupeetrack.app.data.prefs.ImapCredentialStore
import com.rupeetrack.app.domain.balance.BalanceReconciler
import com.rupeetrack.app.domain.model.ParsedBalanceSnapshot
import com.rupeetrack.app.domain.model.ParsedEmailResult
import com.rupeetrack.app.domain.model.ParsedTransaction
import com.rupeetrack.app.domain.parser.HdfcEmailParser
import com.rupeetrack.app.domain.rules.MerchantRuleEngine

data class SyncResult(
    val fetchedMessageCount: Int,
    val newTransactionsCount: Int,
    val newSnapshotsCount: Int,
    val duplicateSkippedCount: Int,
    val ignoredCount: Int,
    val lastSyncedUid: Long?,
    val uidValidity: Long,
    val syncedAtEpochMs: Long
)

/**
 * Coordinates manual read-only IMAP syncs with idempotent deduplication,
 * deterministic merchant rule tagging, live balance reconciliation, and
 * strict preservation of all user edits.
 */
class SyncCoordinator(
    private val imapClient: ImapClient,
    private val credentialStore: ImapCredentialStore,
    private val transactionDao: TransactionDao,
    private val merchantRuleDao: MerchantRuleDao,
    private val balanceSnapshotDao: BalanceSnapshotDao,
    private val syncStateDao: SyncStateDao,
    private val parser: HdfcEmailParser = HdfcEmailParser(),
    private val ruleEngine: MerchantRuleEngine = MerchantRuleEngine(),
    private val balanceReconciler: BalanceReconciler = BalanceReconciler(),
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    suspend fun syncNow(): SyncResult {
        val credentials = credentialStore.getCredentials()
            ?: throw IllegalStateException("IMAP credentials are not configured")

        val existingState = syncStateDao.get()
        val now = clock()
        val fetchResult = imapClient.fetchHdfcAlerts(
            credentials = credentials,
            storedUidValidity = existingState?.uidValidity,
            lastSyncedUid = existingState?.lastSyncedUid,
            nowEpochMs = now
        )

        val activeRules = merchantRuleDao.getActive()
        var newTransactionsCount = 0
        var newSnapshotsCount = 0
        var duplicateSkippedCount = 0
        var ignoredCount = 0
        var latestParsedAlertTimestamp = existingState?.lastParsedAlertTimestampEpochMs

        for (rawEmail in fetchResult.messages) {
            when (val parsed = parser.parse(rawEmail)) {
                is ParsedEmailResult.Ignored -> {
                    ignoredCount++
                }
                is ParsedEmailResult.TransactionOnly -> {
                    val inserted = insertTransactionIfNew(parsed.transaction, activeRules)
                    if (inserted) {
                        newTransactionsCount++
                        latestParsedAlertTimestamp = maxTimestamp(
                            latestParsedAlertTimestamp,
                            parsed.transaction.timestampEpochMs
                        )
                    } else {
                        duplicateSkippedCount++
                    }
                }
                is ParsedEmailResult.SnapshotOnly -> {
                    val inserted = insertSnapshotIfNew(parsed.snapshot)
                    if (inserted) {
                        newSnapshotsCount++
                        latestParsedAlertTimestamp = maxTimestamp(
                            latestParsedAlertTimestamp,
                            parsed.snapshot.receivedTimestampEpochMs
                        )
                    } else {
                        duplicateSkippedCount++
                    }
                }
                is ParsedEmailResult.TransactionAndSnapshot -> {
                    val txInserted = insertTransactionIfNew(parsed.transaction, activeRules)
                    val snapInserted = insertSnapshotIfNew(parsed.snapshot)
                    if (txInserted) newTransactionsCount++
                    if (snapInserted) newSnapshotsCount++
                    if (!txInserted && !snapInserted) {
                        duplicateSkippedCount++
                    } else {
                        latestParsedAlertTimestamp = maxTimestamp(
                            latestParsedAlertTimestamp,
                            parsed.transaction.timestampEpochMs
                        )
                    }
                }
            }
        }

        val updatedUid = fetchResult.highestUid ?: existingState?.lastSyncedUid
        syncStateDao.upsert(
            SyncStateEntity(
                id = SyncStateEntity.SINGLETON_ID,
                uidValidity = fetchResult.uidValidity,
                lastSyncedUid = updatedUid,
                lastSyncTimestampEpochMs = now,
                lastParsedAlertTimestampEpochMs = latestParsedAlertTimestamp
            )
        )

        return SyncResult(
            fetchedMessageCount = fetchResult.messages.size,
            newTransactionsCount = newTransactionsCount,
            newSnapshotsCount = newSnapshotsCount,
            duplicateSkippedCount = duplicateSkippedCount,
            ignoredCount = ignoredCount,
            lastSyncedUid = updatedUid,
            uidValidity = fetchResult.uidValidity,
            syncedAtEpochMs = now
        )
    }

    private suspend fun insertTransactionIfNew(
        parsed: ParsedTransaction,
        activeRules: List<com.rupeetrack.app.data.local.MerchantRuleEntity>
    ): Boolean {
        if (isDuplicateTransaction(parsed)) {
            return false
        }

        val resolvedCategory = ruleEngine.resolveCategory(
            merchantName = parsed.merchantName,
            vpa = parsed.vpa,
            direction = parsed.direction,
            currentCategory = parsed.category,
            isCategoryManuallySet = false,
            rules = activeRules
        )

        val entity = TransactionEntity.fromParsed(parsed).copy(category = resolvedCategory)
        val rowId = transactionDao.insertIgnore(entity)
        return rowId != -1L
    }

    private suspend fun isDuplicateTransaction(parsed: ParsedTransaction): Boolean {
        if (transactionDao.findByEmailMessageId(parsed.emailMessageId) != null) {
            return true
        }
        val ref = parsed.referenceNo?.trim()?.takeIf { it.isNotEmpty() }
        if (ref != null && transactionDao.findByReferenceNo(ref) != null) {
            return true
        }
        return transactionDao.findByFallbackKey(
            paymentMethod = parsed.paymentMethod,
            originalAmountPaise = parsed.originalAmountPaise,
            timestampEpochMs = parsed.timestampEpochMs,
            merchantName = parsed.merchantName
        ) != null
    }

    private suspend fun insertSnapshotIfNew(parsed: ParsedBalanceSnapshot): Boolean {
        if (balanceSnapshotDao.findByEmailMessageId(parsed.emailMessageId) != null) {
            return false
        }

        val previousSnapshot = balanceSnapshotDao.getLatestBefore(parsed.asOfTimestampEpochMs)
        val interveningTransactions = if (previousSnapshot != null) {
            transactionDao.getBetweenTimestamps(
                afterEpochMs = previousSnapshot.asOfTimestampEpochMs,
                upToEpochMs = parsed.asOfTimestampEpochMs
            )
        } else {
            emptyList()
        }

        val baseEntity = BalanceSnapshotEntity.fromParsed(parsed)
        val reconciled = balanceReconciler.reconcileNewSnapshot(
            previousSnapshot = previousSnapshot,
            newSnapshot = baseEntity,
            transactions = interveningTransactions
        )
        return balanceSnapshotDao.insertIgnore(reconciled) != -1L
    }

    private fun maxTimestamp(current: Long?, candidate: Long): Long =
        if (current == null || candidate > current) candidate else current
}
