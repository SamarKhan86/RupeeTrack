package com.rupeetrack.app.ui

import com.rupeetrack.app.data.local.TransactionDao
import com.rupeetrack.app.data.local.TransactionEntity
import com.rupeetrack.app.data.prefs.InMemorySharedPreferences
import com.rupeetrack.app.data.prefs.SharedPreferencesUserPreferencesStore
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.PaymentMethod
import com.rupeetrack.app.domain.model.TransactionDirection
import com.rupeetrack.app.ui.screens.trends.TrendsViewModel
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class TrendsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val ist = ZoneId.of("Asia/Kolkata")
    private val fixedNow = LocalDateTime.of(2026, 12, 8, 18, 0).atZone(ist).toInstant().toEpochMilli()

    private lateinit var txDao: FakeTransactionDao
    private lateinit var prefsStore: SharedPreferencesUserPreferencesStore

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        txDao = FakeTransactionDao()
        prefsStore = SharedPreferencesUserPreferencesStore(InMemorySharedPreferences())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `builds 6 month bars excluding credits and excluded transactions and uses effectiveAmountPaise`() = runTest {
        txDao.setTransactions(
            listOf(
                tx(1L, Category.FOOD, PaymentMethod.UPI, 10_000L, epochMs(2026, 7, 10)),
                tx(2L, Category.TRANSIT, PaymentMethod.UPI, 20_000L, epochMs(2026, 8, 12)),
                tx(3L, Category.SHOPPING, PaymentMethod.DEBIT_CARD, 30_000L, epochMs(2026, 9, 15)),
                tx(4L, Category.GROCERIES, PaymentMethod.UPI, 40_000L, epochMs(2026, 10, 18)),
                tx(5L, Category.FOOD, PaymentMethod.UPI, 100_000L, epochMs(2026, 11, 5), effectivePaise = 80_000L, isAmountEdited = true),
                tx(6L, Category.BILLS, PaymentMethod.DEBIT_CARD, 20_000L, epochMs(2026, 11, 10)),
                tx(7L, Category.GAMES, PaymentMethod.DEBIT_CARD, 9_213L, epochMs(2026, 11, 12), isExcluded = true),
                creditTx(8L, 500_000L, epochMs(2026, 11, 15)),
                tx(9L, Category.FOOD, PaymentMethod.UPI, 50_000L, epochMs(2026, 12, 4))
            )
        )

        val vm = createViewModel()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(6, state.monthlyBars.size)
        assertEquals(YearMonth.of(2026, 7), state.monthlyBars[0].month)
        assertEquals(10_000L, state.monthlyBars[0].totalSpentPaise)
        assertEquals(YearMonth.of(2026, 11), state.monthlyBars[4].month)
        assertEquals(100_000L, state.monthlyBars[4].totalSpentPaise)
        assertEquals(YearMonth.of(2026, 12), state.monthlyBars[5].month)
        assertEquals(50_000L, state.monthlyBars[5].totalSpentPaise)
        assertEquals(YearMonth.of(2026, 12), state.selectedMonth)
    }

    @Test
    fun `selecting a past month updates breakdown budget progress daily avg top spend and upi share`() = runTest {
        prefsStore.setMonthlyBudgetPaise(250_000L) // ₹2,500
        txDao.setTransactions(
            listOf(
                tx(1L, Category.FOOD, PaymentMethod.UPI, 100_000L, epochMs(2026, 10, 10)),
                tx(2L, Category.FOOD, PaymentMethod.UPI, 150_000L, epochMs(2026, 11, 5)),
                tx(3L, Category.SHOPPING, PaymentMethod.DEBIT_CARD, 50_000L, epochMs(2026, 11, 20)),
                tx(4L, Category.TRANSIT, PaymentMethod.UPI, 25_000L, epochMs(2026, 12, 2))
            )
        )

        val vm = createViewModel()
        advanceUntilIdle()

        vm.selectMonth(YearMonth.of(2026, 11))
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(YearMonth.of(2026, 11), state.selectedMonth)
        // 150,000 + 50,000 = 200,000
        assertEquals(200_000L, state.selectedMonthTotalSpentPaise)
        // +100% vs Oct (200,000 vs 100,000)
        assertEquals(100, state.priorMonthDeltaPercent)
        // Budget 250,000 - 200,000 = 50,000 left
        assertEquals(50_000L, state.remainingBudgetPaise)
        assertFalse(state.isOverBudget)
        assertEquals(0.8f, state.budgetProgress, 0.001f)
        // Nov has 30 days: 200,000 / 30 = 6,666
        assertEquals(6_666L, state.dailyAveragePaise)
        // Top spend: FOOD (150,000)
        assertEquals(Category.FOOD, state.topSpendSlice?.category)
        assertEquals(150_000L, state.topSpendSlice?.amountPaise)
        // UPI share: 150,000 / 200,000 = 75%
        assertEquals(75, state.upiSharePercent)
        assertEquals(2, state.categoryBreakdown.size)
        assertTrue(state.monthlyBars.first { it.month == YearMonth.of(2026, 11) }.isSelected)
    }

    @Test
    fun `empty month handles zero totals gracefully`() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.selectMonth(YearMonth.of(2026, 8))
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(0L, state.selectedMonthTotalSpentPaise)
        assertNull(state.priorMonthDeltaPercent)
        assertTrue(state.categoryBreakdown.isEmpty())
        assertNull(state.topSpendSlice)
        assertEquals(0, state.upiSharePercent)
        assertEquals(0L, state.dailyAveragePaise)
    }

    private fun createViewModel(): TrendsViewModel = TrendsViewModel(
        transactionDao = txDao,
        userPreferencesStore = prefsStore,
        clock = { fixedNow },
        zoneId = ist
    )

    private fun epochMs(year: Int, month: Int, day: Int): Long =
        LocalDateTime.of(year, month, day, 12, 0).atZone(ist).toInstant().toEpochMilli()

    private fun tx(
        id: Long,
        category: Category,
        method: PaymentMethod,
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
        paymentMethod = method,
        accountLast4 = "6885",
        cardLast4 = if (method == PaymentMethod.DEBIT_CARD) "4794" else null,
        vpa = if (method == PaymentMethod.UPI) "merchant@ybl" else null,
        merchantName = "Merchant $id",
        originalAmountPaise = originalPaise,
        effectiveAmountPaise = effectivePaise,
        isAmountEdited = isAmountEdited,
        category = category,
        isExcludedFromSpend = isExcluded,
        timestampEpochMs = timestamp
    )

    private fun creditTx(id: Long, amountPaise: Long, timestamp: Long): TransactionEntity = TransactionEntity(
        id = id,
        emailMessageId = "<tx-$id@hdfcbank.bank.in>",
        imapUid = id,
        referenceNo = "CR$id",
        direction = TransactionDirection.CREDIT,
        paymentMethod = PaymentMethod.BANK_TRANSFER,
        accountLast4 = "6885",
        cardLast4 = null,
        vpa = null,
        merchantName = "Sender $id",
        originalAmountPaise = amountPaise,
        effectiveAmountPaise = amountPaise,
        category = Category.INCOME,
        timestampEpochMs = timestamp
    )

    private class FakeTransactionDao : TransactionDao {
        private val flow = MutableStateFlow<List<TransactionEntity>>(emptyList())

        fun setTransactions(items: List<TransactionEntity>) {
            flow.value = items
        }

        override fun observeAll(): Flow<List<TransactionEntity>> = flow
        override fun observeRecent(limit: Int): Flow<List<TransactionEntity>> = flow.map { it.take(limit) }
        override fun observeInRange(startEpochMs: Long, endEpochMs: Long): Flow<List<TransactionEntity>> = flow
        override suspend fun getAll(): List<TransactionEntity> = flow.value
        override suspend fun getById(id: Long): TransactionEntity? = null
        override suspend fun getAfterTimestamp(afterEpochMs: Long): List<TransactionEntity> = emptyList()
        override suspend fun getBetweenTimestamps(afterEpochMs: Long, upToEpochMs: Long): List<TransactionEntity> = emptyList()
        override suspend fun getNonManualDebits(): List<TransactionEntity> = emptyList()
        override suspend fun findByEmailMessageId(emailMessageId: String): TransactionEntity? = null
        override suspend fun findByReferenceNo(referenceNo: String): TransactionEntity? = null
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
}
