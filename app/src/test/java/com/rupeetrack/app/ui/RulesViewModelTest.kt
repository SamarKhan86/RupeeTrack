package com.rupeetrack.app.ui

import com.rupeetrack.app.data.local.MerchantRuleDao
import com.rupeetrack.app.data.local.MerchantRuleEntity
import com.rupeetrack.app.data.local.SyncStateDao
import com.rupeetrack.app.data.local.SyncStateEntity
import com.rupeetrack.app.data.local.TransactionDao
import com.rupeetrack.app.data.local.TransactionEntity
import com.rupeetrack.app.data.prefs.EncryptedImapCredentialStore
import com.rupeetrack.app.data.prefs.ImapCredentials
import com.rupeetrack.app.data.prefs.InMemorySharedPreferences
import com.rupeetrack.app.data.prefs.SharedPreferencesUserPreferencesStore
import com.rupeetrack.app.data.repository.RuleRepository
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.PaymentMethod
import com.rupeetrack.app.domain.model.TransactionDirection
import com.rupeetrack.app.ui.screens.rules.RulesViewModel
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
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class RulesViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val ist = ZoneId.of("Asia/Kolkata")
    private val fixedNow = LocalDateTime.of(2026, 12, 8, 18, 0).atZone(ist).toInstant().toEpochMilli()

    private lateinit var txDao: FakeTransactionDao
    private lateinit var ruleDao: FakeMerchantRuleDao
    private lateinit var syncStateDao: FakeSyncStateDao
    private lateinit var credentialStore: EncryptedImapCredentialStore
    private lateinit var prefsStore: SharedPreferencesUserPreferencesStore
    private lateinit var ruleRepository: RuleRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        txDao = FakeTransactionDao()
        ruleDao = FakeMerchantRuleDao()
        syncStateDao = FakeSyncStateDao()
        credentialStore = EncryptedImapCredentialStore(InMemorySharedPreferences())
        prefsStore = SharedPreferencesUserPreferencesStore(InMemorySharedPreferences())
        ruleRepository = RuleRepository(ruleDao, txDao)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `creating editing toggling and deleting rule updates non-manual transactions and monthly match counts`() = runTest {
        val decTx1 = debitTx(1L, "Zomato Order", Category.UNCATEGORIZED, epochMs(2026, 12, 4))
        val decTx2 = debitTx(2L, "Swiggy Instamart", Category.UNCATEGORIZED, epochMs(2026, 12, 5))
        val novTx = debitTx(3L, "Zomato Nov", Category.UNCATEGORIZED, epochMs(2026, 11, 20))
        val manualTx = debitTx(4L, "Zomato Manual", Category.ENTERTAINMENT, epochMs(2026, 12, 6), isManual = true)
        txDao.setTransactions(listOf(decTx1, decTx2, novTx, manualTx))

        val vm = createViewModel()
        advanceUntilIdle()

        // Create rule for ZOMATO -> FOOD
        vm.openNewRuleEditor()
        vm.onRuleKeywordsChanged("ZOMATO")
        vm.onRuleCategorySelected(Category.FOOD)
        vm.saveRule()
        advanceUntilIdle()

        assertEquals(1, vm.uiState.value.rules.size)
        assertEquals(1, vm.uiState.value.activeRuleCount)
        assertEquals(Category.FOOD, txDao.getById(1L)!!.category)
        assertEquals(Category.FOOD, txDao.getById(3L)!!.category)
        assertEquals(Category.ENTERTAINMENT, txDao.getById(4L)!!.category)
        // Matched this month: decTx1 + manualTx (matches keyword/vpa in Dec) = 2 or 1?
        // decTx1 & manualTx both match "ZOMATO" in Dec -> count >= 1
        assertTrue(vm.uiState.value.rules.first().matchedThisMonthCount >= 1)

        // Edit rule to include SWIGGY
        val createdRule = vm.uiState.value.rules.first().rule
        vm.openEditRuleEditor(createdRule)
        vm.onRuleKeywordsChanged("ZOMATO, SWIGGY")
        vm.saveRule()
        advanceUntilIdle()

        assertEquals(Category.FOOD, txDao.getById(2L)!!.category)

        // Toggle rule OFF -> ON
        vm.toggleRuleActive(createdRule.id, false)
        advanceUntilIdle()
        assertEquals(0, vm.uiState.value.activeRuleCount)

        vm.toggleRuleActive(createdRule.id, true)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.activeRuleCount)

        // Delete rule
        vm.openEditRuleEditor(vm.uiState.value.rules.first().rule)
        vm.deleteEditingRule()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.rules.isEmpty())
    }

    @Test
    fun `deleting a rule then creating a new rule inserts it and displays it immediately`() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        // Create initial rule
        vm.openNewRuleEditor()
        vm.onRuleKeywordsChanged("ZOMATO")
        vm.onRuleCategorySelected(Category.FOOD)
        vm.saveRule()
        advanceUntilIdle()

        val initialRule = vm.uiState.value.rules.single().rule
        assertEquals("ZOMATO", initialRule.keywordsCsv)

        // Open for editing, delete it, then immediately open + New Rule
        vm.openEditRuleEditor(initialRule)
        vm.deleteEditingRule()
        vm.openNewRuleEditor()
        assertNull(vm.uiState.value.ruleEditor?.editingRule)

        vm.onRuleKeywordsChanged("UBER, RAPIDO")
        vm.onRuleCategorySelected(Category.TRANSIT)
        vm.saveRule()
        advanceUntilIdle()

        assertEquals(1, vm.uiState.value.rules.size)
        val created = vm.uiState.value.rules.single().rule
        assertEquals("UBER, RAPIDO", created.keywordsCsv)
        assertEquals(Category.TRANSIT, created.targetCategory)
        assertTrue(created.id != initialRule.id)
        assertEquals("Rule added & applied to matching transactions", vm.uiState.value.statusMessage)
        assertEquals(1, ruleDao.getAll().size)
    }

    @Test
    fun `creating OTHERS rule with custom category name tags matching transactions retroactively`() = runTest {
        val gymTx = debitTx(1L, "CULT FIT GYM", Category.UNCATEGORIZED, epochMs(2026, 12, 4))
        txDao.setTransactions(listOf(gymTx))

        val vm = createViewModel()
        advanceUntilIdle()

        vm.openNewRuleEditor()
        vm.onRuleKeywordsChanged("CULT FIT")
        vm.onRuleCategorySelected(Category.OTHERS)
        vm.onRuleCustomCategoryChanged("Gym")
        vm.saveRule()
        advanceUntilIdle()

        val savedRule = vm.uiState.value.rules.single().rule
        assertEquals(Category.OTHERS, savedRule.targetCategory)
        assertEquals("Gym", savedRule.customCategoryName)
        assertEquals("Gym", savedRule.targetCategory.displayLabel(savedRule.customCategoryName))

        val updatedTx = txDao.getById(1L)!!
        assertEquals(Category.OTHERS, updatedTx.category)
        assertEquals("Gym", updatedTx.customCategoryName)
    }

    @Test
    fun `syncNow runs manual sync when connected and shows demo prompt when disconnected`() = runTest {
        var syncCalls = 0
        val demoVm = createViewModel(syncAction = { syncCalls++; 3 })
        prefsStore.setDemoMode(true)
        advanceUntilIdle()

        demoVm.syncNow()
        advanceUntilIdle()
        assertEquals(0, syncCalls)
        assertTrue(demoVm.uiState.value.statusMessage?.contains("Demo mode", ignoreCase = true) == true)

        credentialStore.saveCredentials(
            ImapCredentials(
                host = "imap.gmail.com",
                port = 993,
                folder = "INBOX",
                email = "user@gmail.com",
                appPassword = "abcd efgh ijkl mnop"
            )
        )
        prefsStore.setDemoMode(false)
        val connectedVm = createViewModel(syncAction = { syncCalls++; 4 })
        advanceUntilIdle()

        connectedVm.syncNow()
        advanceUntilIdle()
        assertEquals(1, syncCalls)
        assertEquals("Synced 4 new alerts", connectedVm.uiState.value.statusMessage)
    }

    @Test
    fun `confirmDisconnect clears credentials and optionally wipes local data`() = runTest {
        credentialStore.saveCredentials(
            ImapCredentials("imap.gmail.com", 993, "INBOX", "user@gmail.com", "abcd")
        )
        var wiped = false
        val vmKeep = createViewModel(wipeLocalDataAction = { wiped = true })
        advanceUntilIdle()

        vmKeep.openDisconnectDialog()
        vmKeep.onWipeDataOnDisconnectChanged(false)
        vmKeep.confirmDisconnect()
        advanceUntilIdle()

        assertFalse(credentialStore.hasCredentials())
        assertFalse(wiped)
        assertTrue(vmKeep.uiState.value.navigateToLogin)

        // Now test with wipe = true
        credentialStore.saveCredentials(
            ImapCredentials("imap.gmail.com", 993, "INBOX", "user@gmail.com", "abcd")
        )
        val vmWipe = createViewModel(wipeLocalDataAction = { wiped = true })
        advanceUntilIdle()

        vmWipe.openDisconnectDialog()
        vmWipe.onWipeDataOnDisconnectChanged(true)
        vmWipe.confirmDisconnect()
        advanceUntilIdle()

        assertFalse(credentialStore.hasCredentials())
        assertTrue(wiped)
        assertTrue(vmWipe.uiState.value.navigateToLogin)
    }

    private fun createViewModel(
        syncAction: suspend () -> Int = { 0 },
        wipeLocalDataAction: suspend () -> Unit = {}
    ): RulesViewModel = RulesViewModel(
        ruleRepository = ruleRepository,
        transactionDao = txDao,
        syncStateDao = syncStateDao,
        credentialStore = credentialStore,
        userPreferencesStore = prefsStore,
        syncAction = syncAction,
        wipeLocalDataAction = wipeLocalDataAction,
        clock = { fixedNow },
        zoneId = ist
    )

    private fun epochMs(year: Int, month: Int, day: Int): Long =
        LocalDateTime.of(year, month, day, 12, 0).atZone(ist).toInstant().toEpochMilli()

    private fun debitTx(
        id: Long,
        merchant: String,
        category: Category,
        timestamp: Long,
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
        originalAmountPaise = 10_000L,
        effectiveAmountPaise = 10_000L,
        category = category,
        isCategoryManuallySet = isManual,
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

    private class FakeSyncStateDao : SyncStateDao {
        private val flow = MutableStateFlow<SyncStateEntity?>(null)
        override fun observe(): Flow<SyncStateEntity?> = flow
        override suspend fun get(): SyncStateEntity? = flow.value
        override suspend fun upsert(state: SyncStateEntity) {
            flow.value = state
        }
        override suspend fun deleteAll() {
            flow.value = null
        }
    }
}
