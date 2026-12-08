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
import com.rupeetrack.app.data.prefs.ImapCredentials
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.PaymentMethod
import com.rupeetrack.app.domain.model.RawEmailMessage
import com.rupeetrack.app.domain.model.TransactionDirection
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class SyncCoordinatorTest {

    private val ist = ZoneId.of("Asia/Kolkata")

    private fun istEpochMs(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0): Long =
        LocalDateTime.of(year, month, day, hour, minute, 0).atZone(ist).toInstant().toEpochMilli()

    @Test
    fun `computeFetchStrategy selects 6-month initial window when lastSyncedUid is null`() {
        val now = istEpochMs(2026, 12, 8, 15, 0)
        val strategy = computeFetchStrategy(
            storedUidValidity = null,
            lastSyncedUid = null,
            serverUidValidity = 42L,
            nowEpochMs = now
        )

        assertTrue(strategy is ImapFetchStrategy.InitialSixMonths)
        val expectedSince = LocalDate.of(2026, 6, 8).atStartOfDay(ist).toInstant().toEpochMilli()
        assertEquals(expectedSince, (strategy as ImapFetchStrategy.InitialSixMonths).sinceDateEpochMs)
    }

    @Test
    fun `computeFetchStrategy selects incremental UID fetch when uidValidity matches`() {
        val now = istEpochMs(2026, 12, 8, 15, 0)
        val strategy = computeFetchStrategy(
            storedUidValidity = 42L,
            lastSyncedUid = 100L,
            serverUidValidity = 42L,
            nowEpochMs = now
        )

        assertEquals(ImapFetchStrategy.IncrementalByUid(minUid = 101L), strategy)
    }

    @Test
    fun `computeFetchStrategy falls back to 30 days when uidValidity changes`() {
        val now = istEpochMs(2026, 12, 8, 15, 0)
        val strategy = computeFetchStrategy(
            storedUidValidity = 42L,
            lastSyncedUid = 100L,
            serverUidValidity = 99L,
            nowEpochMs = now
        )

        assertTrue(strategy is ImapFetchStrategy.FallbackThirtyDays)
        val expectedSince = LocalDate.of(2026, 11, 8).atStartOfDay(ist).toInstant().toEpochMilli()
        assertEquals(expectedSince, (strategy as ImapFetchStrategy.FallbackThirtyDays).sinceDateEpochMs)
    }

    @Test
    fun `syncNow parses templates applies rules reconciles snapshots and persists sync state`() = runTest {
        val txDao = FakeTransactionDao()
        val ruleDao = FakeMerchantRuleDao()
        val snapshotDao = FakeBalanceSnapshotDao()
        val syncStateDao = FakeSyncStateDao()

        ruleDao.upsert(
            MerchantRuleEntity(
                keywordsCsv = "ZOMATO, SWIGGY",
                targetCategory = Category.FOOD,
                isActive = true,
                createdAtEpochMs = 1_000L
            )
        )

        val depositTime = istEpochMs(2026, 12, 1, 22, 3)
        val upiTime = istEpochMs(2026, 12, 2, 14, 15)
        val cardTime = istEpochMs(2026, 12, 3, 9, 0)
        val weeklyTime = istEpochMs(2026, 12, 7, 23, 59)

        val messages = listOf(
            RawEmailMessage(
                messageId = "<deposit-1@hdfcbank.bank.in>",
                imapUid = 10L,
                from = "alerts@hdfcbank.bank.in",
                subject = "New Deposit Alert: Check your A/c balance now!",
                sentEpochMs = depositTime,
                textBody = "Amount received: INR 10,000.00 Account: XX6885 Date: 01-DEC-2026 " +
                    "Reference Details: NEFT Cr-CNRB0000500-SAROJ KHAN-MD SAMAR KHAN-CNRBH00179597291 " +
                    "Available Balance: INR 10,206.02"
            ),
            RawEmailMessage(
                messageId = "<upi-1@hdfcbank.bank.in>",
                imapUid = 11L,
                from = "alerts@hdfcbank.bank.in",
                subject = "You have done a UPI txn. Check details!",
                sentEpochMs = upiTime,
                textBody = "Rs. 450.00 is debited from your account ending 6885 towards VPA zomato@hdfcbank (ZOMATO) on 02-12-26. UPI transaction reference no: 967763533356."
            ),
            RawEmailMessage(
                messageId = "<card-1@hdfcbank.bank.in>",
                imapUid = 12L,
                from = "alerts@hdfcbank.net",
                subject = "Rs.92.13 debited via Debit Card **4794",
                sentEpochMs = cardTime,
                textBody = "Rs.92.13 is debited from your HDFC Bank Debit Card ending 4794 at DISCORD* TEMPORARYAUTH on 03 Dec, 2026 at 09:00:00"
            ),
            RawEmailMessage(
                messageId = "<weekly-1@hdfcbank.bank.in>",
                imapUid = 13L,
                from = "alerts@hdfcbank.bank.in",
                subject = "Account update for your HDFC Bank A/c",
                sentEpochMs = weeklyTime,
                textBody = "Available balance in your account ending XX6885 is Rs. 9,500.00 as on 07-DEC-26"
            ),
            RawEmailMessage(
                messageId = "<unsuccessful-1@hdfcbank.bank.in>",
                imapUid = 14L,
                from = "alerts@hdfcbank.bank.in",
                subject = "Payment Unsuccessful",
                sentEpochMs = weeklyTime,
                textBody = "Your transaction could not be completed."
            )
        )

        val now = istEpochMs(2026, 12, 8, 10, 0)
        val coordinator = SyncCoordinator(
            imapClient = FakeImapClient(
                ImapFetchResult(
                    uidValidity = 777L,
                    highestUid = 14L,
                    messages = messages,
                    isInitialSync = true,
                    usedFallback30DayWindow = false
                )
            ),
            credentialStore = FakeImapCredentialStore(
                ImapCredentials(
                    host = "imap.gmail.com",
                    email = "me@gmail.com",
                    appPassword = "app-password"
                )
            ),
            transactionDao = txDao,
            merchantRuleDao = ruleDao,
            balanceSnapshotDao = snapshotDao,
            syncStateDao = syncStateDao,
            clock = { now }
        )

        val result = coordinator.syncNow()

        assertEquals(5, result.fetchedMessageCount)
        assertEquals(3, result.newTransactionsCount)
        assertEquals(2, result.newSnapshotsCount)
        assertEquals(0, result.duplicateSkippedCount)
        assertEquals(1, result.ignoredCount)
        assertEquals(14L, result.lastSyncedUid)
        assertEquals(777L, result.uidValidity)

        val savedTxs = txDao.getAll()
        assertEquals(3, savedTxs.size)
        val upiTx = savedTxs.first { it.emailMessageId == "<upi-1@hdfcbank.bank.in>" }
        assertEquals(Category.FOOD, upiTx.category)
        val depositTx = savedTxs.first { it.emailMessageId == "<deposit-1@hdfcbank.bank.in>" }
        assertEquals(Category.INCOME, depositTx.category)
        val cardTx = savedTxs.first { it.emailMessageId == "<card-1@hdfcbank.bank.in>" }
        assertEquals(Category.UNCATEGORIZED, cardTx.category)

        val weeklySnapshot = snapshotDao.findByEmailMessageId("<weekly-1@hdfcbank.bank.in>")
        assertNotNull(weeklySnapshot)
        // Previous snapshot (1020602) - UPI (45000) - Card (9213) = 966389; weekly says 950000 -> drift = -16389
        assertEquals(-16_389L, weeklySnapshot?.reconciledDriftPaise)

        val syncState = syncStateDao.get()
        assertEquals(777L, syncState?.uidValidity)
        assertEquals(14L, syncState?.lastSyncedUid)
        assertEquals(now, syncState?.lastSyncTimestampEpochMs)
        assertEquals(weeklyTime, syncState?.lastParsedAlertTimestampEpochMs)
    }

    @Test
    fun `syncNow updates lastSyncTimestamp even when zero new messages are fetched`() = runTest {
        val syncStateDao = FakeSyncStateDao()
        syncStateDao.upsert(
            SyncStateEntity(
                uidValidity = 100L,
                lastSyncedUid = 50L,
                lastSyncTimestampEpochMs = 1_000L,
                lastParsedAlertTimestampEpochMs = 900L
            )
        )
        val now = 20_000L
        val coordinator = SyncCoordinator(
            imapClient = FakeImapClient(
                ImapFetchResult(
                    uidValidity = 100L,
                    highestUid = 50L,
                    messages = emptyList(),
                    isInitialSync = false,
                    usedFallback30DayWindow = false
                )
            ),
            credentialStore = FakeImapCredentialStore(
                ImapCredentials(host = "imap.gmail.com", email = "me@gmail.com", appPassword = "pass")
            ),
            transactionDao = FakeTransactionDao(),
            merchantRuleDao = FakeMerchantRuleDao(),
            balanceSnapshotDao = FakeBalanceSnapshotDao(),
            syncStateDao = syncStateDao,
            clock = { now }
        )

        val result = coordinator.syncNow()

        assertEquals(0, result.fetchedMessageCount)
        assertEquals(0, result.newTransactionsCount)
        val state = syncStateDao.get()
        assertEquals(now, state?.lastSyncTimestampEpochMs)
        assertEquals(50L, state?.lastSyncedUid)
        assertEquals(900L, state?.lastParsedAlertTimestampEpochMs)
    }

    @Test
    fun `re-syncing existing emailMessageId or referenceNo never overwrites user edits`() = runTest {
        val txDao = FakeTransactionDao()
        val sentTime = istEpochMs(2026, 12, 4, 18, 30)

        // Pre-existing user-edited transaction (e.g., split bill + manual category + excluded + note/tag)
        txDao.insertIgnore(
            TransactionEntity(
                emailMessageId = "<upi-existing@hdfcbank.bank.in>",
                imapUid = 20L,
                referenceNo = "967763533399",
                direction = TransactionDirection.DEBIT,
                paymentMethod = PaymentMethod.UPI,
                accountLast4 = "6885",
                cardLast4 = null,
                vpa = "zomato@hdfcbank",
                merchantName = "ZOMATO",
                originalAmountPaise = 50_000L,
                effectiveAmountPaise = 25_000L,
                isAmountEdited = true,
                category = Category.ENTERTAINMENT,
                isCategoryManuallySet = true,
                isExcludedFromSpend = true,
                note = "split with friends #hostel",
                tagsCsv = "hostel",
                timestampEpochMs = sentTime
            )
        )

        val duplicateByMessageId = RawEmailMessage(
            messageId = "<upi-existing@hdfcbank.bank.in>",
            imapUid = 20L,
            from = "alerts@hdfcbank.bank.in",
            subject = "You have done a UPI txn. Check details!",
            sentEpochMs = sentTime,
            textBody = "Rs. 500.00 is debited from your account ending 6885 towards VPA zomato@hdfcbank (ZOMATO) on 04-12-26. UPI transaction reference no: 967763533399."
        )
        val duplicateByReferenceNo = duplicateByMessageId.copy(
            messageId = "<upi-different-msgid@hdfcbank.bank.in>",
            imapUid = 21L
        )

        val coordinator = SyncCoordinator(
            imapClient = FakeImapClient(
                ImapFetchResult(
                    uidValidity = 100L,
                    highestUid = 21L,
                    messages = listOf(duplicateByMessageId, duplicateByReferenceNo),
                    isInitialSync = false,
                    usedFallback30DayWindow = false
                )
            ),
            credentialStore = FakeImapCredentialStore(
                ImapCredentials(host = "imap.gmail.com", email = "me@gmail.com", appPassword = "pass")
            ),
            transactionDao = txDao,
            merchantRuleDao = FakeMerchantRuleDao(),
            balanceSnapshotDao = FakeBalanceSnapshotDao(),
            syncStateDao = FakeSyncStateDao(),
            clock = { sentTime + 10_000L }
        )

        val result = coordinator.syncNow()

        assertEquals(0, result.newTransactionsCount)
        assertEquals(2, result.duplicateSkippedCount)
        assertEquals(1, txDao.getAll().size)

        val preserved = txDao.getAll().single()
        assertEquals(50_000L, preserved.originalAmountPaise)
        assertEquals(25_000L, preserved.effectiveAmountPaise)
        assertTrue(preserved.isAmountEdited)
        assertEquals(Category.ENTERTAINMENT, preserved.category)
        assertTrue(preserved.isCategoryManuallySet)
        assertTrue(preserved.isExcludedFromSpend)
        assertEquals("split with friends #hostel", preserved.note)
        assertEquals("hostel", preserved.tagsCsv)
    }

    @Test
    fun `interrupted backfill preserves first batch and keeps lastSyncedUid unadvanced until full completion`() = runTest {
        val txDao = FakeTransactionDao()
        val ruleDao = FakeMerchantRuleDao()
        val snapshotDao = FakeBalanceSnapshotDao()
        val syncStateDao = FakeSyncStateDao()

        val msgBatch1 = RawEmailMessage(
            messageId = "<upi-b1@hdfcbank.bank.in>",
            imapUid = 20L,
            from = "alerts@hdfcbank.bank.in",
            subject = "You have done a UPI txn. Check details!",
            sentEpochMs = istEpochMs(2026, 12, 8, 12, 0),
            textBody = "Rs. 120.00 is debited from your account ending 6885 towards VPA a@ybl (SWIGGY) on 08-12-26. UPI transaction reference no: 111111111111."
        )
        val msgBatch2 = RawEmailMessage(
            messageId = "<upi-b2@hdfcbank.bank.in>",
            imapUid = 10L,
            from = "alerts@hdfcbank.bank.in",
            subject = "You have done a UPI txn. Check details!",
            sentEpochMs = istEpochMs(2026, 12, 1, 12, 0),
            textBody = "Rs. 240.00 is debited from your account ending 6885 towards VPA b@ybl (ZOMATO) on 01-12-26. UPI transaction reference no: 222222222222."
        )

        var shouldFailSecondBatch = true
        val streamingClient = object : ImapClient {
            override suspend fun testConnection(credentials: ImapCredentials) =
                ImapConnectionTestResult(true, 10L, 2)

            override suspend fun fetchHdfcAlerts(
                credentials: ImapCredentials,
                storedUidValidity: Long?,
                lastSyncedUid: Long?,
                nowEpochMs: Long,
                batchSize: Int,
                onBatch: suspend (List<RawEmailMessage>) -> Unit
            ): ImapFetchResult {
                onBatch(listOf(msgBatch1))
                if (shouldFailSecondBatch) {
                    throw IllegalStateException("Network dropped on batch 2")
                }
                onBatch(listOf(msgBatch2))
                return ImapFetchResult(
                    uidValidity = 900L,
                    highestUid = 20L,
                    messages = listOf(msgBatch1, msgBatch2),
                    isInitialSync = true,
                    usedFallback30DayWindow = false
                )
            }
        }

        val coordinator = SyncCoordinator(
            imapClient = streamingClient,
            credentialStore = FakeImapCredentialStore(
                ImapCredentials("imap.gmail.com", 993, "INBOX", "user@gmail.com", "pass")
            ),
            transactionDao = txDao,
            merchantRuleDao = ruleDao,
            balanceSnapshotDao = snapshotDao,
            syncStateDao = syncStateDao,
            clock = { istEpochMs(2026, 12, 8, 13, 0) }
        )

        // First attempt fails on batch 2
        var failed = false
        try {
            coordinator.syncNow()
        } catch (_: IllegalStateException) {
            failed = true
        }
        assertTrue(failed)
        assertFalse(coordinator.isSyncing.value)
        // Batch 1 is already persisted in Room, and lastSyncedUid is NOT advanced
        assertEquals(1, txDao.getAll().size)
        assertNull(syncStateDao.get())

        // Retry succeeds: batch 1 deduplicated, batch 2 inserted, lastSyncedUid advanced
        shouldFailSecondBatch = false
        val retryResult = coordinator.syncNow()
        assertEquals(1, retryResult.newTransactionsCount)
        assertEquals(1, retryResult.duplicateSkippedCount)
        assertEquals(2, txDao.getAll().size)
        assertEquals(20L, syncStateDao.get()?.lastSyncedUid)
        assertFalse(coordinator.isSyncing.value)
    }

    @Test
    fun `startInitialSyncAndContinueInBackground returns after first batch while backfill keeps isSyncing true`() = runTest {
        val txDao = FakeTransactionDao()
        val ruleDao = FakeMerchantRuleDao()
        val snapshotDao = FakeBalanceSnapshotDao()
        val syncStateDao = FakeSyncStateDao()

        val msgBatch1 = RawEmailMessage(
            messageId = "<upi-stream-1@hdfcbank.bank.in>",
            imapUid = 50L,
            from = "alerts@hdfcbank.bank.in",
            subject = "You have done a UPI txn. Check details!",
            sentEpochMs = istEpochMs(2026, 12, 8, 12, 0),
            textBody = "Rs. 150.00 is debited from your account ending 6885 towards VPA a@ybl (BLINKIT) on 08-12-26. UPI transaction reference no: 333333333333."
        )
        val msgBatch2 = RawEmailMessage(
            messageId = "<upi-stream-2@hdfcbank.bank.in>",
            imapUid = 40L,
            from = "alerts@hdfcbank.bank.in",
            subject = "You have done a UPI txn. Check details!",
            sentEpochMs = istEpochMs(2026, 11, 15, 12, 0),
            textBody = "Rs. 300.00 is debited from your account ending 6885 towards VPA b@ybl (UBER) on 15-11-26. UPI transaction reference no: 444444444444."
        )

        val allowBatch2 = CompletableDeferred<Unit>()
        val streamingClient = object : ImapClient {
            override suspend fun testConnection(credentials: ImapCredentials) =
                ImapConnectionTestResult(true, 10L, 2)

            override suspend fun fetchHdfcAlerts(
                credentials: ImapCredentials,
                storedUidValidity: Long?,
                lastSyncedUid: Long?,
                nowEpochMs: Long,
                batchSize: Int,
                onBatch: suspend (List<RawEmailMessage>) -> Unit
            ): ImapFetchResult {
                onBatch(listOf(msgBatch1))
                allowBatch2.await()
                onBatch(listOf(msgBatch2))
                return ImapFetchResult(
                    uidValidity = 901L,
                    highestUid = 50L,
                    messages = listOf(msgBatch1, msgBatch2),
                    isInitialSync = true,
                    usedFallback30DayWindow = false
                )
            }
        }

        val coordinator = SyncCoordinator(
            imapClient = streamingClient,
            credentialStore = FakeImapCredentialStore(
                ImapCredentials("imap.gmail.com", 993, "INBOX", "user@gmail.com", "pass")
            ),
            transactionDao = txDao,
            merchantRuleDao = ruleDao,
            balanceSnapshotDao = snapshotDao,
            syncStateDao = syncStateDao,
            clock = { istEpochMs(2026, 12, 8, 13, 0) }
        )

        coordinator.startInitialSyncAndContinueInBackground(this)

        // Returned immediately after batch 1 while batch 2 is still pending
        assertEquals(1, txDao.getAll().size)
        assertTrue(coordinator.isSyncing.value)
        assertNull(syncStateDao.get())

        // Release batch 2 and let background job finish
        allowBatch2.complete(Unit)
        testScheduler.advanceUntilIdle()

        assertEquals(2, txDao.getAll().size)
        assertFalse(coordinator.isSyncing.value)
        assertEquals(50L, syncStateDao.get()?.lastSyncedUid)
    }

    @Test
    fun `cancelActiveSync cancels background backfill without advancing lastSyncedUid and resets isSyncing`() = runTest {
        val txDao = FakeTransactionDao()
        val syncStateDao = FakeSyncStateDao()

        val msgBatch1 = RawEmailMessage(
            messageId = "<upi-cancel-1@hdfcbank.bank.in>",
            imapUid = 50L,
            from = "alerts@hdfcbank.bank.in",
            subject = "You have done a UPI txn. Check details!",
            sentEpochMs = istEpochMs(2026, 12, 8, 12, 0),
            textBody = "Rs. 150.00 is debited from your account ending 6885 towards VPA a@ybl (BLINKIT) on 08-12-26. UPI transaction reference no: 555555555551."
        )
        val msgBatch2 = RawEmailMessage(
            messageId = "<upi-cancel-2@hdfcbank.bank.in>",
            imapUid = 40L,
            from = "alerts@hdfcbank.bank.in",
            subject = "You have done a UPI txn. Check details!",
            sentEpochMs = istEpochMs(2026, 11, 15, 12, 0),
            textBody = "Rs. 300.00 is debited from your account ending 6885 towards VPA b@ybl (UBER) on 15-11-26. UPI transaction reference no: 555555555552."
        )

        val allowBatch2 = CompletableDeferred<Unit>()
        val streamingClient = object : ImapClient {
            override suspend fun testConnection(credentials: ImapCredentials) =
                ImapConnectionTestResult(true, 10L, 2)

            override suspend fun fetchHdfcAlerts(
                credentials: ImapCredentials,
                storedUidValidity: Long?,
                lastSyncedUid: Long?,
                nowEpochMs: Long,
                batchSize: Int,
                onBatch: suspend (List<RawEmailMessage>) -> Unit
            ): ImapFetchResult {
                onBatch(listOf(msgBatch1))
                allowBatch2.await()
                onBatch(listOf(msgBatch2))
                return ImapFetchResult(
                    uidValidity = 901L,
                    highestUid = 50L,
                    messages = listOf(msgBatch1, msgBatch2),
                    isInitialSync = true,
                    usedFallback30DayWindow = false
                )
            }
        }

        val coordinator = SyncCoordinator(
            imapClient = streamingClient,
            credentialStore = FakeImapCredentialStore(
                ImapCredentials("imap.gmail.com", 993, "INBOX", "user@gmail.com", "pass")
            ),
            transactionDao = txDao,
            merchantRuleDao = FakeMerchantRuleDao(),
            balanceSnapshotDao = FakeBalanceSnapshotDao(),
            syncStateDao = syncStateDao,
            clock = { istEpochMs(2026, 12, 8, 13, 0) }
        )

        coordinator.startInitialSyncAndContinueInBackground(this)
        assertTrue(coordinator.isSyncing.value)

        coordinator.cancelActiveSync()
        testScheduler.advanceUntilIdle()

        assertFalse(coordinator.isSyncing.value)
        assertNull(syncStateDao.get())
        assertEquals(1, txDao.getAll().size)
    }

    @Test
    fun `clearing credentials mid-sync aborts before writing SyncStateEntity`() = runTest {
        val txDao = FakeTransactionDao()
        val syncStateDao = FakeSyncStateDao()
        val credStore = FakeImapCredentialStore(
            ImapCredentials("imap.gmail.com", 993, "INBOX", "user@gmail.com", "pass")
        )

        val msg = RawEmailMessage(
            messageId = "<upi-disconnect-1@hdfcbank.bank.in>",
            imapUid = 60L,
            from = "alerts@hdfcbank.bank.in",
            subject = "You have done a UPI txn. Check details!",
            sentEpochMs = istEpochMs(2026, 12, 8, 12, 0),
            textBody = "Rs. 150.00 is debited from your account ending 6885 towards VPA a@ybl (BLINKIT) on 08-12-26. UPI transaction reference no: 666666666661."
        )

        val disconnectingClient = object : ImapClient {
            override suspend fun testConnection(credentials: ImapCredentials) =
                ImapConnectionTestResult(true, 10L, 1)

            override suspend fun fetchHdfcAlerts(
                credentials: ImapCredentials,
                storedUidValidity: Long?,
                lastSyncedUid: Long?,
                nowEpochMs: Long,
                batchSize: Int,
                onBatch: suspend (List<RawEmailMessage>) -> Unit
            ): ImapFetchResult {
                credStore.clearCredentials()
                onBatch(listOf(msg))
                return ImapFetchResult(
                    uidValidity = 902L,
                    highestUid = 60L,
                    messages = listOf(msg),
                    isInitialSync = true,
                    usedFallback30DayWindow = false
                )
            }
        }

        val coordinator = SyncCoordinator(
            imapClient = disconnectingClient,
            credentialStore = credStore,
            transactionDao = txDao,
            merchantRuleDao = FakeMerchantRuleDao(),
            balanceSnapshotDao = FakeBalanceSnapshotDao(),
            syncStateDao = syncStateDao,
            clock = { istEpochMs(2026, 12, 8, 13, 0) }
        )

        var cancelled = false
        try {
            coordinator.syncNow()
        } catch (_: kotlinx.coroutines.CancellationException) {
            cancelled = true
        }

        assertTrue(cancelled)
        assertFalse(coordinator.isSyncing.value)
        assertNull(syncStateDao.get())
        assertEquals(0, txDao.getAll().size)
    }

    @Test
    fun `mid-backfill SocketTimeoutException resets isSyncing to false keeps lastSyncedUid null and surfaces retryable error`() = runTest {
        val txDao = FakeTransactionDao()
        val syncStateDao = FakeSyncStateDao()

        val decMsg = RawEmailMessage(
            messageId = "<upi-dec-1@hdfcbank.bank.in>",
            imapUid = 100L,
            from = "alerts@hdfcbank.bank.in",
            subject = "You have done a UPI txn. Check details!",
            sentEpochMs = istEpochMs(2026, 12, 8, 12, 0),
            textBody = "Rs. 150.00 is debited from your account ending 6885 towards VPA a@ybl (BLINKIT) on 08-12-26. UPI transaction reference no: 777777777771."
        )

        val timeoutClient = object : ImapClient {
            override suspend fun testConnection(credentials: ImapCredentials) =
                ImapConnectionTestResult(true, 10L, 1)

            override suspend fun fetchHdfcAlerts(
                credentials: ImapCredentials,
                storedUidValidity: Long?,
                lastSyncedUid: Long?,
                nowEpochMs: Long,
                batchSize: Int,
                onBatch: suspend (List<RawEmailMessage>) -> Unit
            ): ImapFetchResult {
                onBatch(listOf(decMsg))
                throw java.net.SocketTimeoutException("Read timed out")
            }
        }

        val coordinator = SyncCoordinator(
            imapClient = timeoutClient,
            credentialStore = FakeImapCredentialStore(
                ImapCredentials("imap.gmail.com", 993, "INBOX", "user@gmail.com", "pass")
            ),
            transactionDao = txDao,
            merchantRuleDao = FakeMerchantRuleDao(),
            balanceSnapshotDao = FakeBalanceSnapshotDao(),
            syncStateDao = syncStateDao,
            clock = { istEpochMs(2026, 12, 8, 13, 0) }
        )

        coordinator.startInitialSyncAndContinueInBackground(this)
        testScheduler.advanceUntilIdle()

        assertFalse(coordinator.isSyncing.value)
        assertNull(syncStateDao.get())
        assertEquals(1, txDao.getAll().size)
        val error = coordinator.lastSyncError.value
        assertNotNull(error)
        assertTrue(error!!.contains("Read timed out"))
        assertTrue(error.contains("retry", ignoreCase = true))

        coordinator.clearLastSyncError()
        assertNull(coordinator.lastSyncError.value)
    }

    private class FakeImapClient(
        private val fetchResult: ImapFetchResult
    ) : ImapClient {
        override suspend fun testConnection(credentials: ImapCredentials): ImapConnectionTestResult =
            ImapConnectionTestResult(success = true, latencyMs = 42L, messageCount = 10)

        override suspend fun fetchHdfcAlerts(
            credentials: ImapCredentials,
            storedUidValidity: Long?,
            lastSyncedUid: Long?,
            nowEpochMs: Long,
            batchSize: Int,
            onBatch: suspend (List<RawEmailMessage>) -> Unit
        ): ImapFetchResult = fetchResult
    }

    private class FakeImapCredentialStore(
        initial: ImapCredentials?
    ) : ImapCredentialStore {
        private val state = MutableStateFlow(initial)
        override val credentialsFlow: StateFlow<ImapCredentials?> = state.asStateFlow()
        override fun getCredentials(): ImapCredentials? = state.value
        override fun hasCredentials(): Boolean = state.value != null
        override fun saveCredentials(credentials: ImapCredentials) {
            state.value = credentials
        }
        override fun clearCredentials() {
            state.value = null
        }
    }

    private class FakeTransactionDao : TransactionDao {
        private val rows = MutableStateFlow<List<TransactionEntity>>(emptyList())
        private var nextId = 1L

        override fun observeAll(): Flow<List<TransactionEntity>> = rows
        override fun observeRecent(limit: Int): Flow<List<TransactionEntity>> = rows.map { it.take(limit) }
        override fun observeInRange(startEpochMs: Long, endEpochMs: Long): Flow<List<TransactionEntity>> =
            rows.map { list -> list.filter { it.timestampEpochMs in startEpochMs..endEpochMs } }

        override suspend fun getAll(): List<TransactionEntity> = rows.value
        override suspend fun getById(id: Long): TransactionEntity? = rows.value.firstOrNull { it.id == id }
        override suspend fun getAfterTimestamp(afterEpochMs: Long): List<TransactionEntity> =
            rows.value.filter { it.timestampEpochMs > afterEpochMs }.sortedBy { it.timestampEpochMs }

        override suspend fun getBetweenTimestamps(afterEpochMs: Long, upToEpochMs: Long): List<TransactionEntity> =
            rows.value.filter { it.timestampEpochMs > afterEpochMs && it.timestampEpochMs <= upToEpochMs }
                .sortedBy { it.timestampEpochMs }

        override suspend fun getNonManualDebits(): List<TransactionEntity> =
            rows.value.filter { !it.isCategoryManuallySet && it.direction == TransactionDirection.DEBIT }

        override suspend fun findByEmailMessageId(emailMessageId: String): TransactionEntity? =
            rows.value.firstOrNull { it.emailMessageId == emailMessageId }

        override suspend fun findByReferenceNo(referenceNo: String): TransactionEntity? =
            rows.value.firstOrNull { it.referenceNo == referenceNo }

        override suspend fun findByFallbackKey(
            paymentMethod: PaymentMethod,
            originalAmountPaise: Long,
            timestampEpochMs: Long,
            merchantName: String
        ): TransactionEntity? = rows.value.firstOrNull {
            it.paymentMethod == paymentMethod &&
                it.originalAmountPaise == originalAmountPaise &&
                it.timestampEpochMs == timestampEpochMs &&
                it.merchantName == merchantName
        }

        override suspend fun insertIgnore(transaction: TransactionEntity): Long {
            if (rows.value.any { it.emailMessageId == transaction.emailMessageId }) return -1L
            val id = if (transaction.id == 0L) nextId++ else transaction.id
            rows.value = rows.value + transaction.copy(id = id)
            return id
        }

        override suspend fun update(transaction: TransactionEntity) {
            rows.value = rows.value.map { if (it.id == transaction.id) transaction else it }
        }

        override suspend fun updateCategory(id: Long, category: Category, customCategoryName: String?) {
            rows.value = rows.value.map {
                if (it.id == id) it.copy(category = category, customCategoryName = customCategoryName) else it
            }
        }

        override suspend fun deleteAll() {
            rows.value = emptyList()
        }
    }

    private class FakeMerchantRuleDao : MerchantRuleDao {
        private val rows = MutableStateFlow<List<MerchantRuleEntity>>(emptyList())
        private var nextId = 1L

        override fun observeAll(): Flow<List<MerchantRuleEntity>> = rows
        override suspend fun getAll(): List<MerchantRuleEntity> = rows.value
        override suspend fun getActive(): List<MerchantRuleEntity> =
            rows.value.filter { it.isActive }.sortedWith(compareBy<MerchantRuleEntity> { it.createdAtEpochMs }.thenBy { it.id })

        override suspend fun getById(id: Long): MerchantRuleEntity? = rows.value.firstOrNull { it.id == id }
        override suspend fun upsert(rule: MerchantRuleEntity): Long {
            val id = if (rule.id == 0L) nextId++ else rule.id
            val updated = rule.copy(id = id)
            rows.value = rows.value.filterNot { it.id == id } + updated
            return id
        }

        override suspend fun update(rule: MerchantRuleEntity) {
            rows.value = rows.value.map { if (it.id == rule.id) rule else it }
        }

        override suspend fun deleteById(id: Long) {
            rows.value = rows.value.filterNot { it.id == id }
        }

        override suspend fun deleteAll() {
            rows.value = emptyList()
        }
    }

    private class FakeBalanceSnapshotDao : BalanceSnapshotDao {
        private val rows = MutableStateFlow<List<BalanceSnapshotEntity>>(emptyList())
        private var nextId = 1L

        override fun observeLatest(): Flow<BalanceSnapshotEntity?> =
            rows.map { list -> list.maxWithOrNull(compareBy<BalanceSnapshotEntity> { it.asOfTimestampEpochMs }.thenBy { it.id }) }

        override fun observeAll(): Flow<List<BalanceSnapshotEntity>> = rows
        override suspend fun getLatest(): BalanceSnapshotEntity? =
            rows.value.maxWithOrNull(compareBy<BalanceSnapshotEntity> { it.asOfTimestampEpochMs }.thenBy { it.id })

        override suspend fun getLatestBefore(asOfEpochMs: Long): BalanceSnapshotEntity? =
            rows.value.filter { it.asOfTimestampEpochMs < asOfEpochMs }
                .maxWithOrNull(compareBy<BalanceSnapshotEntity> { it.asOfTimestampEpochMs }.thenBy { it.id })

        override suspend fun findByEmailMessageId(emailMessageId: String): BalanceSnapshotEntity? =
            rows.value.firstOrNull { it.emailMessageId == emailMessageId }

        override suspend fun insertIgnore(snapshot: BalanceSnapshotEntity): Long {
            if (rows.value.any { it.emailMessageId == snapshot.emailMessageId }) return -1L
            val id = if (snapshot.id == 0L) nextId++ else snapshot.id
            rows.value = rows.value + snapshot.copy(id = id)
            return id
        }

        override suspend fun deleteAll() {
            rows.value = emptyList()
        }
    }

    private class FakeSyncStateDao : SyncStateDao {
        private val state = MutableStateFlow<SyncStateEntity?>(null)
        override fun observe(): Flow<SyncStateEntity?> = state
        override suspend fun get(): SyncStateEntity? = state.value
        override suspend fun upsert(state: SyncStateEntity) {
            this.state.value = state
        }
        override suspend fun deleteAll() {
            state.value = null
        }
    }
}
