package com.rupeetrack.app.ui

import com.rupeetrack.app.data.local.BalanceSnapshotDao
import com.rupeetrack.app.data.local.BalanceSnapshotEntity
import com.rupeetrack.app.data.local.TransactionDao
import com.rupeetrack.app.data.local.TransactionEntity
import com.rupeetrack.app.data.prefs.InMemorySharedPreferences
import com.rupeetrack.app.data.prefs.SharedPreferencesUserPreferencesStore
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.PaymentMethod
import com.rupeetrack.app.domain.model.SnapshotSource
import com.rupeetrack.app.domain.model.TransactionDirection
import com.rupeetrack.app.ui.screens.home.HomeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val ist = ZoneId.of("Asia/Kolkata")
    private val fixedNow = LocalDateTime.of(2026, 12, 8, 18, 0).atZone(ist).toInstant().toEpochMilli()

    private lateinit var txDao: FakeTransactionDao
    private lateinit var snapshotDao: FakeBalanceSnapshotDao
    private lateinit var prefsStore: SharedPreferencesUserPreferencesStore

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        txDao = FakeTransactionDao()
        snapshotDao = FakeBalanceSnapshotDao()
        prefsStore = SharedPreferencesUserPreferencesStore(InMemorySharedPreferences())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `monthly spend top 4 categories and daily avg exclude credits and excluded transactions and use effectiveAmountPaise`() = runTest {
        val dec1 = epochMs(2026, 12, 1, 10, 0)
        val dec2 = epochMs(2026, 12, 2, 12, 0)
        val dec3 = epochMs(2026, 12, 3, 14, 0)
        val dec4 = epochMs(2026, 12, 4, 16, 0)
        val dec5 = epochMs(2026, 12, 5, 18, 0)
        val dec6 = epochMs(2026, 12, 6, 20, 0)
        val dec7 = epochMs(2026, 12, 7, 21, 0)
        val nov10 = epochMs(2026, 11, 10, 12, 0)

        txDao.setTransactions(
            listOf(
                debitTx(1L, "Zomato", Category.FOOD, 40_000L, dec1, effectivePaise = 25_000L, isAmountEdited = true),
                debitTx(2L, "Blinkit", Category.GROCERIES, 20_000L, dec2),
                debitTx(3L, "Uber", Category.TRANSIT, 15_000L, dec3),
                debitTx(4L, "Amazon", Category.SHOPPING, 10_000L, dec4),
                debitTx(5L, "Airtel", Category.BILLS, 5_000L, dec5),
                debitTx(6L, "Discord Auth", Category.ENTERTAINMENT, 9_213L, dec6, isExcluded = true),
                creditTx(7L, "Saroj Khan", 1_000_000L, dec7),
                debitTx(8L, "Nov Spend", Category.FOOD, 100_000L, nov10)
            )
        )

        val vm = createViewModel()
        advanceUntilIdle()

        val state = vm.uiState.value
        // 25,000 + 20,000 + 15,000 + 10,000 + 5,000 = 75,000 paise
        assertEquals(75_000L, state.currentMonthSpentPaise)
        // Elapsed days in Dec 2026 on Dec 8 = 8 -> 75,000 / 8 = 9,375 paise
        assertEquals(9_375L, state.dailyAveragePaise)
        // Top 4 categories only
        assertEquals(4, state.topCategories.size)
        assertEquals(Category.FOOD, state.topCategories[0].category)
        assertEquals(25_000L, state.topCategories[0].amountPaise)
        assertEquals(Category.GROCERIES, state.topCategories[1].category)
        assertEquals(Category.TRANSIT, state.topCategories[2].category)
        assertEquals(Category.SHOPPING, state.topCategories[3].category)
        // -25% vs Nov (75,000 vs 100,000)
        assertEquals(-25, state.previousMonthDeltaPercent)
        // 7 tracked transactions in Dec (excluding Nov)
        assertEquals(7, state.monthlyAlertCount)
        // Latest 3 transactions in descending order
        assertEquals(3, state.recentTransactions.size)
        assertEquals(7L, state.recentTransactions[0].id)
        assertEquals(6L, state.recentTransactions[1].id)
        assertEquals(5L, state.recentTransactions[2].id)
    }

    @Test
    fun `previousMonthDeltaPercent is null when previous month has zero spend`() = runTest {
        txDao.setTransactions(
            listOf(debitTx(1L, "Zomato", Category.FOOD, 20_000L, epochMs(2026, 12, 2, 12, 0)))
        )

        val vm = createViewModel()
        advanceUntilIdle()

        assertNull(vm.uiState.value.previousMonthDeltaPercent)
    }

    @Test
    fun `editing budget cap persists to preferences and updates remaining and overspend immediately`() = runTest {
        txDao.setTransactions(
            listOf(debitTx(1L, "Rent", Category.BILLS, 2_800_000L, epochMs(2026, 12, 2, 10, 0)))
        )

        val vm = createViewModel()
        advanceUntilIdle()

        // Default budget is 2,500,000 paise (₹25,000) -> over by 300,000 paise
        assertEquals(2_500_000L, vm.uiState.value.budgetCapPaise)
        assertTrue(vm.uiState.value.isOverBudget)
        assertEquals(-300_000L, vm.uiState.value.remainingBudgetPaise)

        vm.openBudgetSheet()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isBudgetSheetOpen)
        assertEquals("25000", vm.uiState.value.budgetInputRupees)

        vm.onBudgetInputChanged("0")
        vm.saveBudgetCap()
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.budgetInputError)
        assertTrue(vm.uiState.value.isBudgetSheetOpen)
        assertEquals(2_500_000L, prefsStore.getPreferences().monthlyBudgetPaise)

        vm.onBudgetInputChanged("35000")
        vm.saveBudgetCap()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isBudgetSheetOpen)
        assertNull(vm.uiState.value.budgetInputError)
        assertEquals(3_500_000L, prefsStore.getPreferences().monthlyBudgetPaise)
        assertEquals(3_500_000L, vm.uiState.value.budgetCapPaise)
        assertFalse(vm.uiState.value.isOverBudget)
        assertEquals(700_000L, vm.uiState.value.remainingBudgetPaise)
    }

    @Test
    fun `current balance uses BalanceReconciler with originalAmountPaise and refreshBalance triggers sync`() = runTest {
        val anchorTime = epochMs(2026, 12, 2, 23, 59)
        snapshotDao.setSnapshots(
            listOf(
                BalanceSnapshotEntity(
                    id = 1L,
                    emailMessageId = "<weekly@hdfcbank.bank.in>",
                    accountLast4 = "6885",
                    amountPaise = 1_000_000L,
                    sourceType = SnapshotSource.WEEKLY_BALANCE,
                    asOfTimestampEpochMs = anchorTime,
                    receivedTimestampEpochMs = anchorTime + 60_000L
                )
            )
        )
        txDao.setTransactions(
            listOf(
                // Excluded from spend, edited effective amount, but real bank balance uses original 100,000
                debitTx(
                    id = 1L,
                    merchant = "Discord",
                    category = Category.GAMES,
                    originalPaise = 100_000L,
                    timestamp = epochMs(2026, 12, 4, 12, 0),
                    effectivePaise = 50_000L,
                    isAmountEdited = true,
                    isExcluded = true
                ),
                creditTx(2L, "Refund", 25_000L, epochMs(2026, 12, 5, 12, 0))
            )
        )

        var syncCalls = 0
        val vm = createViewModel(
            hasImapCredentials = true,
            syncAction = {
                syncCalls++
                2
            }
        )
        advanceUntilIdle()

        // 1,000,000 - 100,000 + 25,000 = 925,000
        assertEquals(925_000L, vm.uiState.value.currentBalancePaise)
        assertEquals("6885", vm.uiState.value.accountLast4)

        vm.refreshBalance()
        advanceUntilIdle()

        assertEquals(1, syncCalls)
        assertFalse(vm.uiState.value.isRefreshingBalance)
        assertEquals("Synced 2 new alerts", vm.uiState.value.refreshMessage)
    }

    private fun createViewModel(
        hasImapCredentials: Boolean = false,
        syncAction: suspend () -> Int = { 0 }
    ): HomeViewModel = HomeViewModel(
        transactionDao = txDao,
        balanceSnapshotDao = snapshotDao,
        userPreferencesStore = prefsStore,
        hasImapCredentials = hasImapCredentials,
        syncAction = syncAction,
        clock = { fixedNow },
        zoneId = ist
    )

    private fun epochMs(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(ist).toInstant().toEpochMilli()

    private fun debitTx(
        id: Long,
        merchant: String,
        category: Category,
        originalPaise: Long,
        timestamp: Long,
        effectivePaise: Long = originalPaise,
        isAmountEdited: Boolean = false,
        isExcluded: Boolean = false
    ): TransactionEntity = TransactionEntity(
        id = id,
        emailMessageId = "<tx-$id@hdfcbank.bank.in>",
        imapUid = id,
        referenceNo = "REF$id",
        direction = TransactionDirection.DEBIT,
        paymentMethod = PaymentMethod.UPI,
        accountLast4 = "6885",
        cardLast4 = null,
        vpa = "merchant@ybl",
        merchantName = merchant,
        originalAmountPaise = originalPaise,
        effectiveAmountPaise = effectivePaise,
        isAmountEdited = isAmountEdited,
        category = category,
        isCategoryManuallySet = false,
        isExcludedFromSpend = isExcluded,
        timestampEpochMs = timestamp
    )

    private fun creditTx(
        id: Long,
        sender: String,
        amountPaise: Long,
        timestamp: Long
    ): TransactionEntity = TransactionEntity(
        id = id,
        emailMessageId = "<tx-$id@hdfcbank.bank.in>",
        imapUid = id,
        referenceNo = "CR$id",
        direction = TransactionDirection.CREDIT,
        paymentMethod = PaymentMethod.BANK_TRANSFER,
        accountLast4 = "6885",
        cardLast4 = null,
        vpa = null,
        merchantName = sender,
        originalAmountPaise = amountPaise,
        effectiveAmountPaise = amountPaise,
        category = Category.INCOME,
        timestampEpochMs = timestamp
    )

    private class FakeTransactionDao : TransactionDao {
        private val flow = MutableStateFlow<List<TransactionEntity>>(emptyList())

        fun setTransactions(items: List<TransactionEntity>) {
            flow.value = items.sortedWith(compareByDescending<TransactionEntity> { it.timestampEpochMs }.thenByDescending { it.id })
        }

        override fun observeAll(): Flow<List<TransactionEntity>> = flow
        override fun observeRecent(limit: Int): Flow<List<TransactionEntity>> = flow.map { it.take(limit) }
        override fun observeInRange(startEpochMs: Long, endEpochMs: Long): Flow<List<TransactionEntity>> =
            flow.map { list -> list.filter { it.timestampEpochMs in startEpochMs..endEpochMs } }
        override suspend fun getAll(): List<TransactionEntity> = flow.value
        override suspend fun getById(id: Long): TransactionEntity? = flow.value.firstOrNull { it.id == id }
        override suspend fun getAfterTimestamp(afterEpochMs: Long): List<TransactionEntity> =
            flow.value.filter { it.timestampEpochMs > afterEpochMs }.sortedBy { it.timestampEpochMs }
        override suspend fun getBetweenTimestamps(afterEpochMs: Long, upToEpochMs: Long): List<TransactionEntity> =
            flow.value.filter { it.timestampEpochMs > afterEpochMs && it.timestampEpochMs <= upToEpochMs }
                .sortedBy { it.timestampEpochMs }
        override suspend fun getNonManualDebits(): List<TransactionEntity> =
            flow.value.filter { !it.isCategoryManuallySet && it.direction == TransactionDirection.DEBIT }
        override suspend fun findByEmailMessageId(emailMessageId: String): TransactionEntity? =
            flow.value.firstOrNull { it.emailMessageId == emailMessageId }
        override suspend fun findByReferenceNo(referenceNo: String): TransactionEntity? =
            flow.value.firstOrNull { it.referenceNo == referenceNo }
        override suspend fun findByFallbackKey(
            paymentMethod: PaymentMethod,
            originalAmountPaise: Long,
            timestampEpochMs: Long,
            merchantName: String
        ): TransactionEntity? = null
        override suspend fun insertIgnore(transaction: TransactionEntity): Long = -1L
        override suspend fun update(transaction: TransactionEntity) {}
        override suspend fun updateCategory(id: Long, category: Category, customCategoryName: String?) {}
        override suspend fun deleteAll() {
            flow.value = emptyList()
        }
    }

    private class FakeBalanceSnapshotDao : BalanceSnapshotDao {
        private val flow = MutableStateFlow<List<BalanceSnapshotEntity>>(emptyList())

        fun setSnapshots(items: List<BalanceSnapshotEntity>) {
            flow.value = items.sortedWith(
                compareByDescending<BalanceSnapshotEntity> { it.asOfTimestampEpochMs }.thenByDescending { it.id }
            )
        }

        override fun observeLatest(): Flow<BalanceSnapshotEntity?> = flow.map { it.firstOrNull() }
        override fun observeAll(): Flow<List<BalanceSnapshotEntity>> = flow
        override suspend fun getLatest(): BalanceSnapshotEntity? = flow.value.firstOrNull()
        override suspend fun getLatestBefore(asOfEpochMs: Long): BalanceSnapshotEntity? =
            flow.value.firstOrNull { it.asOfTimestampEpochMs < asOfEpochMs }
        override suspend fun findByEmailMessageId(emailMessageId: String): BalanceSnapshotEntity? =
            flow.value.firstOrNull { it.emailMessageId == emailMessageId }
        override suspend fun insertIgnore(snapshot: BalanceSnapshotEntity): Long = -1L
        override suspend fun deleteAll() {
            flow.value = emptyList()
        }
    }
}
