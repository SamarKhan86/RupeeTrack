package com.rupeetrack.app.data

import com.rupeetrack.app.data.local.BalanceSnapshotDao
import com.rupeetrack.app.data.local.BalanceSnapshotEntity
import com.rupeetrack.app.data.local.MerchantRuleDao
import com.rupeetrack.app.data.local.MerchantRuleEntity
import com.rupeetrack.app.data.local.SyncStateDao
import com.rupeetrack.app.data.local.SyncStateEntity
import com.rupeetrack.app.data.local.TransactionDao
import com.rupeetrack.app.data.local.TransactionEntity
import com.rupeetrack.app.data.prefs.InMemorySharedPreferences
import com.rupeetrack.app.data.prefs.SharedPreferencesUserPreferencesStore
import com.rupeetrack.app.domain.balance.BalanceReconciler
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.PaymentMethod
import com.rupeetrack.app.domain.model.TransactionDirection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class DemoDataSeederTest {

    private val ist = ZoneId.of("Asia/Kolkata")
    private val fixedNow = LocalDateTime.of(2026, 12, 8, 18, 0).atZone(ist).toInstant().toEpochMilli()

    @Test
    fun `seedIfEmpty populates all 6 months uncategorized rows credits tags rules and reconciled snapshot`() = runTest {
        val txDao = FakeTransactionDao()
        val ruleDao = FakeMerchantRuleDao()
        val snapshotDao = FakeBalanceSnapshotDao()
        val syncStateDao = FakeSyncStateDao()
        val userPrefs = SharedPreferencesUserPreferencesStore(InMemorySharedPreferences())

        val seeder = DemoDataSeeder(
            transactionDao = txDao,
            merchantRuleDao = ruleDao,
            balanceSnapshotDao = snapshotDao,
            syncStateDao = syncStateDao,
            userPreferencesStore = userPrefs,
            clock = { fixedNow }
        )

        val seeded = seeder.seedIfEmpty()

        assertTrue(seeded)
        assertTrue(userPrefs.getPreferences().isDemoMode)

        val txs = txDao.getAll()
        val rules = ruleDao.getAll()
        val snapshots = snapshotDao.getAll()
        val syncState = syncStateDao.get()

        assertTrue(txs.isNotEmpty())
        assertTrue(rules.isNotEmpty())
        assertTrue(snapshots.isNotEmpty())
        assertNotNull(syncState)

        // All 6 calendar months (current + 5 prior) must have non-zero debit spend
        val currentMonth = YearMonth.from(Instant.ofEpochMilli(fixedNow).atZone(ist))
        val expectedMonths = (0L..5L).map { currentMonth.minusMonths(it) }
        for (month in expectedMonths) {
            val monthDebitTotal = txs
                .filter {
                    it.direction == TransactionDirection.DEBIT &&
                        !it.isExcludedFromSpend &&
                        YearMonth.from(Instant.ofEpochMilli(it.timestampEpochMs).atZone(ist)) == month
                }
                .sumOf { it.effectiveAmountPaise }
            assertTrue("Expected non-zero spend for $month", monthDebitTotal > 0L)
        }

        // Includes uncategorized debits (for + Tag Rule), credits, debit card temp auth, and #tag notes
        assertTrue(txs.any { it.direction == TransactionDirection.DEBIT && it.category == Category.UNCATEGORIZED })
        assertTrue(txs.any { it.direction == TransactionDirection.CREDIT && it.category == Category.INCOME })
        assertTrue(txs.any { it.paymentMethod == PaymentMethod.DEBIT_CARD && it.merchantName.contains("TEMPORARYAUTH") })
        assertTrue(txs.any { !it.tagsCsv.isNullOrBlank() && !it.note.isNullOrBlank() })

        // BalanceReconciler produces a clean live balance anchored to the latest snapshot
        val liveBalance = BalanceReconciler().computeLiveBalance(snapshots, txs)
        assertNotNull(liveBalance)
        assertEquals("6885", liveBalance?.accountLast4)
        assertTrue((liveBalance?.currentBalancePaise ?: 0L) > 0L)
    }

    @Test
    fun `seedIfEmpty is idempotent when invoked twice`() = runTest {
        val txDao = FakeTransactionDao()
        val ruleDao = FakeMerchantRuleDao()
        val snapshotDao = FakeBalanceSnapshotDao()
        val syncStateDao = FakeSyncStateDao()
        val userPrefs = SharedPreferencesUserPreferencesStore(InMemorySharedPreferences())

        val seeder = DemoDataSeeder(
            transactionDao = txDao,
            merchantRuleDao = ruleDao,
            balanceSnapshotDao = snapshotDao,
            syncStateDao = syncStateDao,
            userPreferencesStore = userPrefs,
            clock = { fixedNow }
        )

        assertTrue(seeder.seedIfEmpty())
        val firstTxCount = txDao.getAll().size
        val firstRuleCount = ruleDao.getAll().size
        val firstSnapshotCount = snapshotDao.getAll().size

        assertFalse(seeder.seedIfEmpty())
        assertEquals(firstTxCount, txDao.getAll().size)
        assertEquals(firstRuleCount, ruleDao.getAll().size)
        assertEquals(firstSnapshotCount, snapshotDao.getAll().size)
    }

    @Test
    fun `clearDemoData wipes local tables and disables demo mode`() = runTest {
        val txDao = FakeTransactionDao()
        val ruleDao = FakeMerchantRuleDao()
        val snapshotDao = FakeBalanceSnapshotDao()
        val syncStateDao = FakeSyncStateDao()
        val userPrefs = SharedPreferencesUserPreferencesStore(InMemorySharedPreferences())

        val seeder = DemoDataSeeder(
            transactionDao = txDao,
            merchantRuleDao = ruleDao,
            balanceSnapshotDao = snapshotDao,
            syncStateDao = syncStateDao,
            userPreferencesStore = userPrefs,
            clock = { fixedNow }
        )
        seeder.seedIfEmpty()

        seeder.clearDemoData()

        assertFalse(userPrefs.getPreferences().isDemoMode)
        assertTrue(txDao.getAll().isEmpty())
        assertTrue(ruleDao.getAll().isEmpty())
        assertTrue(snapshotDao.getAll().isEmpty())
        assertNull(syncStateDao.get())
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
        suspend fun getAll(): List<BalanceSnapshotEntity> = rows.value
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
