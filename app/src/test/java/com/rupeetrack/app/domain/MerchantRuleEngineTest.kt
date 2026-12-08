package com.rupeetrack.app.domain

import com.rupeetrack.app.data.local.MerchantRuleDao
import com.rupeetrack.app.data.local.MerchantRuleEntity
import com.rupeetrack.app.data.local.TransactionDao
import com.rupeetrack.app.data.local.TransactionEntity
import com.rupeetrack.app.data.repository.RuleRepository
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.PaymentMethod
import com.rupeetrack.app.domain.model.TransactionDirection
import com.rupeetrack.app.domain.rules.MerchantRuleEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MerchantRuleEngineTest {

    private val engine = MerchantRuleEngine()

    private fun rule(
        id: Long,
        keywordsCsv: String,
        targetCategory: Category,
        isActive: Boolean = true,
        createdAtEpochMs: Long = id * 1000L
    ) = MerchantRuleEntity(
        id = id,
        keywordsCsv = keywordsCsv,
        targetCategory = targetCategory,
        isActive = isActive,
        createdAtEpochMs = createdAtEpochMs
    )

    private fun tx(
        id: Long,
        merchantName: String,
        vpa: String? = null,
        direction: TransactionDirection = TransactionDirection.DEBIT,
        category: Category = if (direction == TransactionDirection.CREDIT) Category.INCOME else Category.UNCATEGORIZED,
        isCategoryManuallySet: Boolean = false
    ) = TransactionEntity(
        id = id,
        emailMessageId = "<tx-$id@hdfcbank.bank.in>",
        imapUid = id,
        referenceNo = "REF$id",
        direction = direction,
        paymentMethod = PaymentMethod.UPI,
        accountLast4 = "6885",
        cardLast4 = null,
        vpa = vpa,
        merchantName = merchantName,
        originalAmountPaise = 10_000L,
        category = category,
        isCategoryManuallySet = isCategoryManuallySet,
        timestampEpochMs = id * 10_000L
    )

    @Test
    fun `parseKeywords splits by comma, trims whitespace, and ignores empty tokens`() {
        val keywords = engine.parseKeywords(" ZOMATO , , SWIGGY,  ")

        assertEquals(listOf("ZOMATO", "SWIGGY"), keywords)
    }

    @Test
    fun `matches case-insensitively against merchantName and vpa`() {
        val cafeRule = rule(id = 1L, keywordsCsv = "kiit kafe, swiggy", targetCategory = Category.FOOD)

        assertTrue(engine.matches(cafeRule, merchantName = "KIIT KAFE 9 A", vpa = "******9621@ybl"))
        assertTrue(engine.matches(cafeRule, merchantName = "BUNDL TECH", vpa = "swiggy@icici"))
        assertFalse(engine.matches(cafeRule, merchantName = "AMAZON PAY", vpa = "amazon@apl"))
    }

    @Test
    fun `resolveCategory evaluates active rules in createdAtEpochMs ASC order and first match wins`() {
        val newerRule = rule(id = 1L, keywordsCsv = "GOOGLE", targetCategory = Category.SUBSCRIPTIONS, createdAtEpochMs = 2_000L)
        val olderRule = rule(id = 2L, keywordsCsv = "GOOGLE PLAY", targetCategory = Category.GAMES, createdAtEpochMs = 1_000L)

        // Passed unsorted: olderRule (createdAt 1_000L) must win over newerRule (createdAt 2_000L)
        val category = engine.resolveCategory(
            transaction = tx(id = 1L, merchantName = "Google Play", vpa = "*********1.bd@axisbank"),
            rules = listOf(newerRule, olderRule)
        )

        assertEquals(Category.GAMES, category)
    }

    @Test
    fun `resolveCategory skips paused rules`() {
        val pausedRule = rule(id = 1L, keywordsCsv = "ZOMATO", targetCategory = Category.FOOD, isActive = false)
        val activeFallback = rule(id = 2L, keywordsCsv = "ZOMATO", targetCategory = Category.OTHERS, isActive = true)

        val category = engine.resolveCategory(
            transaction = tx(id = 1L, merchantName = "ZOMATO ORDER"),
            rules = listOf(pausedRule, activeFallback)
        )

        assertEquals(Category.OTHERS, category)
    }

    @Test
    fun `resolveCategory never overwrites manual category or CREDIT income`() {
        val foodRule = rule(id = 1L, keywordsCsv = "ZOMATO, SAROJ", targetCategory = Category.FOOD)

        val manualTx = tx(
            id = 1L,
            merchantName = "ZOMATO",
            category = Category.ENTERTAINMENT,
            isCategoryManuallySet = true
        )
        assertEquals(Category.ENTERTAINMENT, engine.resolveCategory(manualTx, listOf(foodRule)))

        val creditTx = tx(
            id = 2L,
            merchantName = "SAROJ KHAN",
            direction = TransactionDirection.CREDIT,
            category = Category.INCOME
        )
        assertEquals(Category.INCOME, engine.resolveCategory(creditTx, listOf(foodRule)))
    }

    @Test
    fun `resolveCategory returns UNCATEGORIZED when no active rule matches`() {
        val foodRule = rule(id = 1L, keywordsCsv = "ZOMATO", targetCategory = Category.FOOD)

        val category = engine.resolveCategory(
            transaction = tx(id = 1L, merchantName = "AJAY KUMAR SETHI"),
            rules = listOf(foodRule)
        )

        assertEquals(Category.UNCATEGORIZED, category)
    }

    @Test
    fun `RuleRepository createRule retroactively tags non-manual debits and respects manual and credit rows`() = runTest {
        val ruleDao = FakeMerchantRuleDao()
        val txDao = FakeTransactionDao(
            listOf(
                tx(id = 1L, merchantName = "KIIT KAFE 9 A", category = Category.UNCATEGORIZED),
                tx(id = 2L, merchantName = "KIIT KAFE 9 A", category = Category.OTHERS, isCategoryManuallySet = true),
                tx(id = 3L, merchantName = "KIIT KAFE REFUND", direction = TransactionDirection.CREDIT, category = Category.INCOME),
                tx(id = 4L, merchantName = "UBER INDIA", category = Category.UNCATEGORIZED)
            )
        )
        val repo = RuleRepository(ruleDao, txDao, engine)

        repo.createRule(keywordsCsv = "KIIT KAFE", targetCategory = Category.FOOD, createdAtEpochMs = 1_000L)

        assertEquals(Category.FOOD, txDao.getById(1L)?.category)
        assertEquals(Category.OTHERS, txDao.getById(2L)?.category)
        assertEquals(Category.INCOME, txDao.getById(3L)?.category)
        assertEquals(Category.UNCATEGORIZED, txDao.getById(4L)?.category)
    }

    @Test
    fun `RuleRepository createRule with originatingTransactionId updates originating transaction even if manual`() = runTest {
        val ruleDao = FakeMerchantRuleDao()
        val txDao = FakeTransactionDao(
            listOf(
                tx(id = 10L, merchantName = "M S TASTY RESTAURANT", category = Category.OTHERS, isCategoryManuallySet = true),
                tx(id = 11L, merchantName = "M S TASTY RESTAURANT", category = Category.UNCATEGORIZED)
            )
        )
        val repo = RuleRepository(ruleDao, txDao, engine)

        repo.createRule(
            keywordsCsv = "TASTY RESTAURANT",
            targetCategory = Category.FOOD,
            createdAtEpochMs = 1_000L,
            originatingTransactionId = 10L
        )

        assertEquals(Category.FOOD, txDao.getById(10L)?.category)
        assertEquals(Category.FOOD, txDao.getById(11L)?.category)
    }

    @Test
    fun `RuleRepository updateRule and setRuleActive re-apply rules retroactively`() = runTest {
        val ruleDao = FakeMerchantRuleDao()
        val txDao = FakeTransactionDao(
            listOf(
                tx(id = 1L, merchantName = "STEAM GAMES", category = Category.UNCATEGORIZED),
                tx(id = 2L, merchantName = "VALVE STEAM", category = Category.UNCATEGORIZED)
            )
        )
        val repo = RuleRepository(ruleDao, txDao, engine)

        val ruleId = repo.createRule(keywordsCsv = "STEAM", targetCategory = Category.ENTERTAINMENT, createdAtEpochMs = 1_000L)
        assertEquals(Category.ENTERTAINMENT, txDao.getById(1L)?.category)

        // Edit rule target category -> Games
        val existing = ruleDao.getById(ruleId)!!
        repo.updateRule(existing.copy(targetCategory = Category.GAMES))
        assertEquals(Category.GAMES, txDao.getById(1L)?.category)
        assertEquals(Category.GAMES, txDao.getById(2L)?.category)

        // Pause rule, add a new uncategorized Steam tx, then re-enable -> retroactive tagging applies
        repo.setRuleActive(ruleId, false)
        txDao.insertIgnore(tx(id = 3L, merchantName = "STEAM PURCHASE", category = Category.UNCATEGORIZED))
        assertEquals(Category.UNCATEGORIZED, txDao.getById(3L)?.category)

        repo.setRuleActive(ruleId, true)
        assertEquals(Category.GAMES, txDao.getById(3L)?.category)
    }

    @Test
    fun `customCategoryName on OTHERS rule applies retroactively and falls back to Others when blank`() = runTest {
        val ruleDao = FakeMerchantRuleDao()
        val txDao = FakeTransactionDao(
            listOf(
                tx(id = 1L, merchantName = "GOLDS GYM", category = Category.UNCATEGORIZED),
                tx(id = 2L, merchantName = "LOCAL KIRANA", category = Category.UNCATEGORIZED)
            )
        )
        val repo = RuleRepository(ruleDao, txDao, engine)

        repo.createRule(
            keywordsCsv = "GOLDS GYM",
            targetCategory = Category.OTHERS,
            customCategoryName = "  Gym  ",
            createdAtEpochMs = 1_000L
        )
        repo.createRule(
            keywordsCsv = "LOCAL KIRANA",
            targetCategory = Category.OTHERS,
            customCategoryName = "   ",
            createdAtEpochMs = 2_000L
        )

        val gymTx = txDao.getById(1L)!!
        assertEquals(Category.OTHERS, gymTx.category)
        assertEquals("Gym", gymTx.customCategoryName)
        assertEquals("Gym", gymTx.category.displayLabel(gymTx.customCategoryName))

        val blankCustomTx = txDao.getById(2L)!!
        assertEquals(Category.OTHERS, blankCustomTx.category)
        assertEquals(null, blankCustomTx.customCategoryName)
        assertEquals("Others", blankCustomTx.category.displayLabel(blankCustomTx.customCategoryName))
    }

    private class FakeMerchantRuleDao : MerchantRuleDao {
        private var nextId = 1L
        private val items = mutableListOf<MerchantRuleEntity>()
        private val flow = MutableStateFlow<List<MerchantRuleEntity>>(emptyList())

        private fun emit() {
            flow.value = items.sortedWith(compareBy<MerchantRuleEntity> { it.createdAtEpochMs }.thenBy { it.id })
        }

        override fun observeAll(): Flow<List<MerchantRuleEntity>> = flow

        override suspend fun getAll(): List<MerchantRuleEntity> = flow.value

        override suspend fun getActive(): List<MerchantRuleEntity> =
            flow.value.filter { it.isActive }

        override suspend fun getById(id: Long): MerchantRuleEntity? =
            items.find { it.id == id }

        override suspend fun upsert(rule: MerchantRuleEntity): Long {
            val assigned = if (rule.id == 0L) rule.copy(id = nextId++) else rule
            items.removeAll { it.id == assigned.id }
            items.add(assigned)
            emit()
            return assigned.id
        }

        override suspend fun update(rule: MerchantRuleEntity) {
            val idx = items.indexOfFirst { it.id == rule.id }
            if (idx >= 0) {
                items[idx] = rule
                emit()
            }
        }

        override suspend fun deleteById(id: Long) {
            items.removeAll { it.id == id }
            emit()
        }

        override suspend fun deleteAll() {
            items.clear()
            emit()
        }
    }

    private class FakeTransactionDao(initial: List<TransactionEntity>) : TransactionDao {
        private val items = initial.toMutableList()
        private val flow = MutableStateFlow(items.toList())

        private fun emit() {
            flow.value = items.sortedWith(compareByDescending<TransactionEntity> { it.timestampEpochMs }.thenByDescending { it.id })
        }

        override fun observeAll(): Flow<List<TransactionEntity>> = flow
        override fun observeRecent(limit: Int): Flow<List<TransactionEntity>> = flow.map { it.take(limit) }
        override fun observeInRange(startEpochMs: Long, endEpochMs: Long): Flow<List<TransactionEntity>> =
            flow.map { list -> list.filter { it.timestampEpochMs in startEpochMs..endEpochMs } }

        override suspend fun getAll(): List<TransactionEntity> = flow.value
        override suspend fun getById(id: Long): TransactionEntity? = items.find { it.id == id }
        override suspend fun getAfterTimestamp(afterEpochMs: Long): List<TransactionEntity> =
            items.filter { it.timestampEpochMs > afterEpochMs }

        override suspend fun getBetweenTimestamps(afterEpochMs: Long, upToEpochMs: Long): List<TransactionEntity> =
            items.filter { it.timestampEpochMs in (afterEpochMs + 1)..upToEpochMs }

        override suspend fun getNonManualDebits(): List<TransactionEntity> =
            items.filter { !it.isCategoryManuallySet && it.direction == TransactionDirection.DEBIT }

        override suspend fun findByEmailMessageId(emailMessageId: String): TransactionEntity? =
            items.find { it.emailMessageId == emailMessageId }

        override suspend fun findByReferenceNo(referenceNo: String): TransactionEntity? =
            items.find { it.referenceNo == referenceNo }

        override suspend fun findByFallbackKey(
            paymentMethod: PaymentMethod,
            originalAmountPaise: Long,
            timestampEpochMs: Long,
            merchantName: String
        ): TransactionEntity? = items.find {
            it.paymentMethod == paymentMethod &&
                it.originalAmountPaise == originalAmountPaise &&
                it.timestampEpochMs == timestampEpochMs &&
                it.merchantName == merchantName
        }

        override suspend fun insertIgnore(transaction: TransactionEntity): Long {
            if (items.any { it.emailMessageId == transaction.emailMessageId }) return -1L
            items.add(transaction)
            emit()
            return transaction.id
        }

        override suspend fun update(transaction: TransactionEntity) {
            val idx = items.indexOfFirst { it.id == transaction.id }
            if (idx >= 0) {
                items[idx] = transaction
                emit()
            }
        }

        override suspend fun updateCategory(id: Long, category: Category, customCategoryName: String?) {
            val idx = items.indexOfFirst { it.id == id }
            if (idx >= 0) {
                items[idx] = items[idx].copy(category = category, customCategoryName = customCategoryName)
                emit()
            }
        }

        override suspend fun deleteAll() {
            items.clear()
            emit()
        }
    }
}
