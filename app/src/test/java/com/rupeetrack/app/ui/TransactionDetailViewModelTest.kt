package com.rupeetrack.app.ui

import com.rupeetrack.app.data.local.MerchantRuleDao
import com.rupeetrack.app.data.local.MerchantRuleEntity
import com.rupeetrack.app.data.local.TransactionDao
import com.rupeetrack.app.data.local.TransactionEntity
import com.rupeetrack.app.data.repository.RuleRepository
import com.rupeetrack.app.domain.filter.TagExtractor
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.PaymentMethod
import com.rupeetrack.app.domain.model.TransactionDirection
import com.rupeetrack.app.ui.components.TransactionDetailViewModel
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

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionDetailViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var txDao: FakeTransactionDao
    private lateinit var ruleDao: FakeMerchantRuleDao
    private lateinit var ruleRepository: RuleRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        txDao = FakeTransactionDao()
        ruleDao = FakeMerchantRuleDao()
        ruleRepository = RuleRepository(ruleDao, txDao)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `TagExtractor extracts lowercase unique tags and parses rupee inputs`() {
        assertEquals(listOf("hostel", "goa_trip"), TagExtractor.extractTags("i ate pizza #Hostel #goa_trip #hostel"))
        assertEquals("hostel,goa_trip", TagExtractor.extractTagsCsv("i ate pizza #Hostel #goa_trip #hostel"))
        assertNull(TagExtractor.extractTagsCsv("no tags here"))

        assertEquals(42_000L, TagExtractor.parseRupeesToPaise("420"))
        assertEquals(48_876L, TagExtractor.parseRupeesToPaise("488.76"))
        assertEquals(125_050L, TagExtractor.parseRupeesToPaise("1,250.50"))
        assertNull(TagExtractor.parseRupeesToPaise("0"))
        assertNull(TagExtractor.parseRupeesToPaise("-5"))
        assertNull(TagExtractor.parseRupeesToPaise("abc"))
    }

    @Test
    fun `editing amount category exclusion and note persists with originalAmountPaise preserved`() = runTest {
        val originalTx = debitTx(
            id = 1L,
            merchant = "Zomato",
            amountPaise = 48_876L,
            category = Category.UNCATEGORIZED
        )
        txDao.setTransactions(listOf(originalTx))

        val vm = TransactionDetailViewModel(txDao, ruleRepository)
        vm.openDetail(originalTx)
        advanceUntilIdle()

        assertEquals("488.76", vm.detailState.value?.amountInput)

        vm.onAmountInputChanged("250.00")
        vm.onCategorySelected(Category.FOOD)
        vm.onExcludeToggled(true)
        vm.onNoteChanged("shared dinner #Hostel #pizza")
        vm.saveDetail()
        advanceUntilIdle()

        val saved = txDao.getById(1L)!!
        assertEquals(48_876L, saved.originalAmountPaise)
        assertEquals(25_000L, saved.effectiveAmountPaise)
        assertTrue(saved.isAmountEdited)
        assertEquals(Category.FOOD, saved.category)
        assertTrue(saved.isCategoryManuallySet)
        assertTrue(saved.isExcludedFromSpend)
        assertEquals("shared dinner #Hostel #pizza", saved.note)
        assertEquals("hostel,pizza", saved.tagsCsv)
        assertNull(vm.detailState.value)

        // Re-open and reset amount to original
        vm.openDetail(saved)
        advanceUntilIdle()
        vm.resetAmountToOriginal()
        vm.saveDetail()
        advanceUntilIdle()

        val afterReset = txDao.getById(1L)!!
        assertEquals(48_876L, afterReset.effectiveAmountPaise)
        assertFalse(afterReset.isAmountEdited)
    }

    @Test
    fun `invalid amount input shows error without saving`() = runTest {
        val tx = debitTx(1L, "Zomato", 10_000L, Category.FOOD)
        txDao.setTransactions(listOf(tx))

        val vm = TransactionDetailViewModel(txDao, ruleRepository)
        vm.openDetail(tx)
        vm.onAmountInputChanged("0")
        vm.saveDetail()
        advanceUntilIdle()

        assertNotNull(vm.detailState.value?.amountError)
        assertEquals(10_000L, txDao.getById(1L)!!.effectiveAmountPaise)
    }

    @Test
    fun `quick tag rule creates active rule tags originating tx and retroactively tags matching non-manual debits`() = runTest {
        val originating = debitTx(1L, "KIIT KAFE 9 A", 6_100L, Category.UNCATEGORIZED)
        val matchingOther = debitTx(2L, "KIIT KAFE CANTEEN", 8_500L, Category.UNCATEGORIZED)
        val manualOther = debitTx(3L, "KIIT KAFE 9 A", 12_000L, Category.ENTERTAINMENT, isManual = true)
        txDao.setTransactions(listOf(originating, matchingOther, manualOther))

        val vm = TransactionDetailViewModel(txDao, ruleRepository)
        vm.openQuickTagRule(originating)
        advanceUntilIdle()

        assertEquals("KIIT KAFE 9 A", vm.quickTagState.value?.keywordInput)

        vm.onQuickTagKeywordChanged("KIIT KAFE")
        vm.onQuickTagCategorySelected(Category.FOOD)
        vm.saveQuickTagRule()
        advanceUntilIdle()

        assertNull(vm.quickTagState.value)
        assertEquals(1, ruleDao.getAll().size)
        assertEquals("KIIT KAFE", ruleDao.getAll().first().keywordsCsv)
        assertEquals(Category.FOOD, ruleDao.getAll().first().targetCategory)

        assertEquals(Category.FOOD, txDao.getById(1L)!!.category)
        assertEquals(Category.FOOD, txDao.getById(2L)!!.category)
        // Manual category on tx 3 must be protected
        assertEquals(Category.ENTERTAINMENT, txDao.getById(3L)!!.category)
    }

    @Test
    fun `selecting OTHERS with custom category name persists on transaction detail and quick tag rule`() = runTest {
        val tx = debitTx(1L, "HOSTEL MESS", 15_000L, Category.UNCATEGORIZED)
        txDao.setTransactions(listOf(tx))

        val vm = TransactionDetailViewModel(txDao, ruleRepository)
        vm.openDetail(tx)
        vm.onCategorySelected(Category.OTHERS)
        vm.onCustomCategoryChanged("Hostel")
        vm.saveDetail()
        advanceUntilIdle()

        val saved = txDao.getById(1L)!!
        assertEquals(Category.OTHERS, saved.category)
        assertEquals("Hostel", saved.customCategoryName)
        assertEquals("Hostel", saved.category.displayLabel(saved.customCategoryName))

        // Quick Tag Rule with blank custom name -> defaults to "Others"
        val tx2 = debitTx(2L, "MISC STORE", 5_000L, Category.UNCATEGORIZED)
        txDao.setTransactions(listOf(saved, tx2))
        vm.openQuickTagRule(tx2)
        vm.onQuickTagCategorySelected(Category.OTHERS)
        vm.onQuickTagCustomCategoryChanged("   ")
        vm.saveQuickTagRule()
        advanceUntilIdle()

        val saved2 = txDao.getById(2L)!!
        assertEquals(Category.OTHERS, saved2.category)
        assertNull(saved2.customCategoryName)
        assertEquals("Others", saved2.category.displayLabel(saved2.customCategoryName))
    }

    private fun debitTx(
        id: Long,
        merchant: String,
        amountPaise: Long,
        category: Category,
        isManual: Boolean = false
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
        isCategoryManuallySet = isManual,
        timestampEpochMs = 1_700_000_000_000L + id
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
        override suspend fun getById(id: Long): TransactionEntity? = flow.value.firstOrNull { it.id == id }
        override suspend fun getAfterTimestamp(afterEpochMs: Long): List<TransactionEntity> = emptyList()
        override suspend fun getBetweenTimestamps(afterEpochMs: Long, upToEpochMs: Long): List<TransactionEntity> = emptyList()
        override suspend fun getNonManualDebits(): List<TransactionEntity> =
            flow.value.filter { !it.isCategoryManuallySet && it.direction == TransactionDirection.DEBIT }
        override suspend fun findByEmailMessageId(emailMessageId: String): TransactionEntity? = null
        override suspend fun findByReferenceNo(referenceNo: String): TransactionEntity? = null
        override suspend fun findByFallbackKey(
            paymentMethod: PaymentMethod,
            originalAmountPaise: Long,
            timestampEpochMs: Long,
            merchantName: String
        ): TransactionEntity? = null
        override suspend fun insertIgnore(transaction: TransactionEntity): Long = -1L
        override suspend fun update(transaction: TransactionEntity) {
            flow.value = flow.value.map { if (it.id == transaction.id) transaction else it }
        }
        override suspend fun updateCategory(id: Long, category: Category, customCategoryName: String?) {
            flow.value = flow.value.map {
                if (it.id == id) it.copy(category = category, customCategoryName = customCategoryName) else it
            }
        }
        override suspend fun deleteAll() {
            flow.value = emptyList()
        }
    }

    private class FakeMerchantRuleDao : MerchantRuleDao {
        private val flow = MutableStateFlow<List<MerchantRuleEntity>>(emptyList())
        private var nextId = 1L

        override fun observeAll(): Flow<List<MerchantRuleEntity>> = flow
        override suspend fun getAll(): List<MerchantRuleEntity> = flow.value
        override suspend fun getActive(): List<MerchantRuleEntity> = flow.value.filter { it.isActive }
        override suspend fun getById(id: Long): MerchantRuleEntity? = flow.value.firstOrNull { it.id == id }
        override suspend fun upsert(rule: MerchantRuleEntity): Long {
            val assigned = if (rule.id == 0L) rule.copy(id = nextId++) else rule
            flow.value = (flow.value.filterNot { it.id == assigned.id } + assigned)
                .sortedWith(compareBy<MerchantRuleEntity> { it.createdAtEpochMs }.thenBy { it.id })
            return assigned.id
        }
        override suspend fun update(rule: MerchantRuleEntity) {
            flow.value = flow.value.map { if (it.id == rule.id) rule else it }
        }
        override suspend fun deleteById(id: Long) {
            flow.value = flow.value.filterNot { it.id == id }
        }
        override suspend fun deleteAll() {
            flow.value = emptyList()
        }
    }
}
