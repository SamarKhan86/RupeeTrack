package com.rupeetrack.app.data.imap

import com.rupeetrack.app.data.local.BalanceSnapshotDao
import com.rupeetrack.app.data.local.BalanceSnapshotEntity
import com.rupeetrack.app.data.local.MerchantRuleDao
import com.rupeetrack.app.data.local.MerchantRuleEntity
import com.rupeetrack.app.data.local.SyncStateDao
import com.rupeetrack.app.data.local.SyncStateEntity
import com.rupeetrack.app.data.local.TransactionDao
import com.rupeetrack.app.data.local.TransactionEntity
import com.rupeetrack.app.data.prefs.ImapCredentialStore
import com.rupeetrack.app.domain.balance.BalanceReconciler
import com.rupeetrack.app.domain.model.ParsedBalanceSnapshot
import com.rupeetrack.app.domain.model.ParsedEmailResult
import com.rupeetrack.app.domain.model.ParsedTransaction
import com.rupeetrack.app.domain.model.RawEmailMessage
import com.rupeetrack.app.domain.parser.HdfcEmailParser
import com.rupeetrack.app.domain.rules.MerchantRuleEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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

    private val syncMutex = Mutex()
    @Volatile
    private var activeBackgroundJob: Job? = null

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastSyncError = MutableStateFlow<String?>(null)
    val lastSyncError: StateFlow<String?> = _lastSyncError.asStateFlow()

    fun clearLastSyncError() {
        _lastSyncError.value = null
    }

    fun cancelActiveSync() {
        activeBackgroundJob?.cancel()
        activeBackgroundJob = null
    }

    suspend fun syncNow(onFirstBatchReady: (() -> Unit)? = null): SyncResult = syncMutex.withLock {
        val credentials = credentialStore.getCredentials()
            ?: throw IllegalStateException("IMAP credentials are not configured")

        _lastSyncError.value = null
        _isSyncing.value = true
        try {
            val existingState = syncStateDao.get()
            val now = clock()
            val activeRules = merchantRuleDao.getActive()

            var newTransactionsCount = 0
            var newSnapshotsCount = 0
            var duplicateSkippedCount = 0
            var ignoredCount = 0
            var latestParsedAlertTimestamp = existingState?.lastParsedAlertTimestampEpochMs
            var streamedAnyBatch = false
            var firstBatchNotified = false

            fun notifyFirstBatchIfNeeded() {
                if (!firstBatchNotified) {
                    firstBatchNotified = true
                    onFirstBatchReady?.invoke()
                }
            }

            suspend fun processBatch(batch: List<RawEmailMessage>) {
                currentCoroutineContext().ensureActive()
                if (!credentialStore.hasCredentials()) {
                    throw CancellationException("IMAP disconnected during sync")
                }
                for (rawEmail in batch) {
                    val parsed = try {
                        parser.parse(rawEmail)
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        ignoredCount++
                        continue
                    }
                    when (parsed) {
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
                notifyFirstBatchIfNeeded()
            }

            val fetchResult = imapClient.fetchHdfcAlerts(
                credentials = credentials,
                storedUidValidity = existingState?.uidValidity,
                lastSyncedUid = existingState?.lastSyncedUid,
                nowEpochMs = now,
                batchSize = JakartaImapClient.DEFAULT_BATCH_SIZE,
                onBatch = { batch ->
                    streamedAnyBatch = true
                    processBatch(batch)
                }
            )

            // Fallback for test doubles that return messages without invoking onBatch.
            if (!streamedAnyBatch && fetchResult.messages.isNotEmpty()) {
                for (chunk in fetchResult.messages.chunked(JakartaImapClient.DEFAULT_BATCH_SIZE)) {
                    processBatch(chunk)
                }
            }

            notifyFirstBatchIfNeeded()

            // Only advance lastSyncedUid after the entire sync completes so an interrupted
            // backfill safely resumes and relies on idempotent deduplication.
            currentCoroutineContext().ensureActive()
            if (!credentialStore.hasCredentials()) {
                throw CancellationException("IMAP disconnected during sync")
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

            return@withLock SyncResult(
                fetchedMessageCount = fetchResult.messages.size,
                newTransactionsCount = newTransactionsCount,
                newSnapshotsCount = newSnapshotsCount,
                duplicateSkippedCount = duplicateSkippedCount,
                ignoredCount = ignoredCount,
                lastSyncedUid = updatedUid,
                uidValidity = fetchResult.uidValidity,
                syncedAtEpochMs = now
            )
        } finally {
            _isSyncing.value = false
        }
    }

    /**
     * Starts an initial sync in [backgroundScope] and suspends only until the first batch
     * (up to 50 newest alerts) is persisted to Room, allowing navigation to Home while the
     * remaining 6-month backfill continues in the background.
     */
    suspend fun startInitialSyncAndContinueInBackground(backgroundScope: CoroutineScope) {
        val firstBatchDone = CompletableDeferred<Unit>()
        val job = backgroundScope.launch {
            try {
                syncNow(onFirstBatchReady = {
                    firstBatchDone.complete(Unit)
                })
                firstBatchDone.complete(Unit)
            } catch (t: Throwable) {
                if (!firstBatchDone.isCompleted) {
                    firstBatchDone.completeExceptionally(t)
                } else if (t !is CancellationException) {
                    _lastSyncError.value = formatRetryableSyncError(t)
                }
            }
        }
        activeBackgroundJob = job
        job.invokeOnCompletion {
            if (activeBackgroundJob === job) {
                activeBackgroundJob = null
            }
        }
        firstBatchDone.await()
    }

    private suspend fun insertTransactionIfNew(
        parsed: ParsedTransaction,
        activeRules: List<MerchantRuleEntity>
    ): Boolean {
        if (isDuplicateTransaction(parsed)) {
            return false
        }

        val resolved = ruleEngine.resolveCategoryWithCustom(
            merchantName = parsed.merchantName,
            vpa = parsed.vpa,
            direction = parsed.direction,
            currentCategory = parsed.category,
            currentCustomCategoryName = null,
            isCategoryManuallySet = false,
            rules = activeRules
        )

        val entity = TransactionEntity.fromParsed(parsed).copy(
            category = resolved.category,
            customCategoryName = resolved.customCategoryName
        )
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

    private fun formatRetryableSyncError(error: Throwable): String {
        val detail = error.message?.takeIf { it.isNotBlank() } ?: error::class.java.simpleName
        return "Sync interrupted: $detail. Tap Sync to retry."
    }

    private fun maxTimestamp(current: Long?, candidate: Long): Long =
        if (current == null || candidate > current) candidate else current
}
