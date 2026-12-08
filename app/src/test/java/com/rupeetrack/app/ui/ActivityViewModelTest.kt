package com.rupeetrack.app.ui

import com.rupeetrack.app.data.local.TransactionDao
import com.rupeetrack.app.data.local.TransactionEntity
import com.rupeetrack.app.domain.filter.ActivityQuickFilter
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.PaymentMethod
import com.rupeetrack.app.domain.model.TransactionDirection
import com.rupeetrack.app.ui.screens.activity.ActivityViewModel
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
class ActivityViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val ist = ZoneId.of("Asia/Kolkata")
    private val fixedNow = LocalDateTime.of(2026, 12, 8, 18, 0).atZone(ist).toInstant().toEpochMilli()

    private lateinit var txDao: FakeTransactionDao

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        txDao = FakeTransactionDao()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `tapping tag sets hash tag query and activates summary banner`() = runTest {
        txDao.setTransactions(
            listOf(
                debitTx(1L, "Zomato", Category.FOOD, 42_000L, "goa", epochMs(2026, 12, 8)),
                debitTx(2L, "Uber", Category.TRANSIT, 25_000L, null, epochMs(2026, 12, 7))
            )
        )

        val vm = ActivityViewModel(txDao, clock = { fixedNow }, zoneId = ist)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.showSummaryBanner)

        vm.onTagClicked("goa")
        advanceUntilIdle()

        assertEquals("#goa", vm.uiState.value.criteria.query)
        assertTrue(vm.uiState.value.showSummaryBanner)
        assertEquals(1, vm.uiState.value.matchCount)
        assertEquals(42_000L, vm.uiState.value.filteredSpendPaise)
    }

    @Test
    fun `selecting month from Trends filters immediately and clearAllFilters resets state`() = runTest {
        txDao.setTransactions(
            listOf(
                debitTx(1L, "Zomato", Category.FOOD, 42_000L, null, epochMs(2026, 12, 8)),
                debitTx(2L, "KIIT Kafe", Category.UNCATEGORIZED, 6_100L, null, epochMs(2026, 11, 20))
            )
        )

        val vm = ActivityViewModel(txDao, clock = { fixedNow }, zoneId = ist)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.uncategorizedCount)

        vm.selectMonth(YearMonth.of(2026, 11))
        advanceUntilIdle()

        assertEquals(YearMonth.of(2026, 11), vm.uiState.value.criteria.month)
        assertTrue(vm.uiState.value.showSummaryBanner)
        assertEquals(1, vm.uiState.value.matchCount)
        assertEquals(6_100L, vm.uiState.value.filteredSpendPaise)

        vm.clearAllFilters()
        advanceUntilIdle()

        assertNull(vm.uiState.value.criteria.month)
        assertEquals("", vm.uiState.value.criteria.query)
        assertEquals(ActivityQuickFilter.ALL, vm.uiState.value.criteria.quickFilter)
        assertNull(vm.uiState.value.criteria.category)
        assertFalse(vm.uiState.value.showSummaryBanner)
        assertEquals(2, vm.uiState.value.matchCount)
    }

    private fun epochMs(year: Int, month: Int, day: Int): Long =
        LocalDateTime.of(year, month, day, 12, 0).atZone(ist).toInstant().toEpochMilli()

    private fun debitTx(
        id: Long,
        merchant: String,
        category: Category,
        amountPaise: Long,
        tagsCsv: String?,
        timestamp: Long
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
        originalAmountPaise = amountPaise,
        effectiveAmountPaise = amountPaise,
        category = category,
        tagsCsv = tagsCsv,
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
