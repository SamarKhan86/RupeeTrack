package com.rupeetrack.app.ui.screens.rules

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.rupeetrack.app.AppContainer
import com.rupeetrack.app.data.local.MerchantRuleEntity
import com.rupeetrack.app.data.local.SyncStateDao
import com.rupeetrack.app.data.local.SyncStateEntity
import com.rupeetrack.app.data.local.TransactionDao
import com.rupeetrack.app.data.local.TransactionEntity
import com.rupeetrack.app.data.prefs.ImapCredentialStore
import com.rupeetrack.app.data.prefs.ImapCredentials
import com.rupeetrack.app.data.prefs.UserPreferences
import com.rupeetrack.app.data.prefs.UserPreferencesStore
import com.rupeetrack.app.data.repository.RuleRepository
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.TransactionDirection
import com.rupeetrack.app.domain.rules.MerchantRuleEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

data class RuleItemUi(
    val rule: MerchantRuleEntity,
    val matchedThisMonthCount: Int
)

data class RuleEditorUiState(
    val editingRule: MerchantRuleEntity? = null,
    val keywordsInput: String = "",
    val selectedCategory: Category = Category.FOOD,
    val customCategoryInput: String = "",
    val errorMessage: String? = null,
    val isSaving: Boolean = false
)

data class RulesUiState(
    val isConnected: Boolean = false,
    val isDemoMode: Boolean = false,
    val connectedEmail: String? = null,
    val senderAddress: String = "alerts@hdfcbank.bank.in",
    val lastParsedAlertEpochMs: Long? = null,
    val alertsParsedThisMonth: Int = 0,
    val isSyncing: Boolean = false,
    val statusMessage: String? = null,
    val activeRuleCount: Int = 0,
    val rules: List<RuleItemUi> = emptyList(),
    val ruleEditor: RuleEditorUiState? = null,
    val isDisconnectDialogOpen: Boolean = false,
    val wipeDataOnDisconnect: Boolean = false,
    val navigateToLogin: Boolean = false
)

private data class RulesLocalState(
    val isSyncing: Boolean = false,
    val statusMessage: String? = null,
    val ruleEditor: RuleEditorUiState? = null,
    val isDisconnectDialogOpen: Boolean = false,
    val wipeDataOnDisconnect: Boolean = false,
    val navigateToLogin: Boolean = false
)

private data class RulesExternalData(
    val rules: List<MerchantRuleEntity>,
    val transactions: List<TransactionEntity>,
    val syncState: SyncStateEntity?,
    val credentials: ImapCredentials?,
    val preferences: UserPreferences
)

class RulesViewModel(
    private val ruleRepository: RuleRepository,
    private val transactionDao: TransactionDao,
    private val syncStateDao: SyncStateDao,
    private val credentialStore: ImapCredentialStore,
    private val userPreferencesStore: UserPreferencesStore,
    private val syncAction: suspend () -> Int,
    private val wipeLocalDataAction: suspend () -> Unit,
    private val cancelActiveSyncAction: () -> Unit = {},
    private val ruleEngine: MerchantRuleEngine = MerchantRuleEngine(),
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val zoneId: ZoneId = ZoneId.of("Asia/Kolkata")
) : ViewModel() {

    private val localState = MutableStateFlow(RulesLocalState())

    private val externalFlow = combine(
        ruleRepository.observeRules(),
        transactionDao.observeAll(),
        syncStateDao.observe(),
        credentialStore.credentialsFlow,
        userPreferencesStore.preferencesFlow
    ) { rules, transactions, syncState, credentials, preferences ->
        RulesExternalData(
            rules = rules,
            transactions = transactions,
            syncState = syncState,
            credentials = credentials,
            preferences = preferences
        )
    }

    val uiState: StateFlow<RulesUiState> = combine(
        externalFlow,
        localState
    ) { external, local ->
        buildUiState(external, local)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = RulesUiState()
    )

    fun syncNow() {
        val current = uiState.value
        if (localState.value.isSyncing) return
        if (!current.isConnected) {
            localState.update {
                it.copy(statusMessage = "Demo mode active — disconnect to connect your IMAP mailbox")
            }
            return
        }

        localState.update { it.copy(isSyncing = true, statusMessage = null) }
        viewModelScope.launch {
            try {
                val count = syncAction()
                localState.update {
                    it.copy(
                        isSyncing = false,
                        statusMessage = "Synced $count new alerts"
                    )
                }
            } catch (t: Throwable) {
                localState.update {
                    it.copy(
                        isSyncing = false,
                        statusMessage = t.message ?: "IMAP sync failed"
                    )
                }
            }
        }
    }

    fun clearStatusMessage() {
        localState.update { it.copy(statusMessage = null) }
    }

    fun openNewRuleEditor() {
        localState.update {
            it.copy(
                ruleEditor = RuleEditorUiState(
                    editingRule = null,
                    keywordsInput = "",
                    selectedCategory = Category.FOOD,
                    customCategoryInput = "",
                    errorMessage = null,
                    isSaving = false
                )
            )
        }
    }

    fun openEditRuleEditor(rule: MerchantRuleEntity) {
        localState.update {
            it.copy(
                ruleEditor = RuleEditorUiState(
                    editingRule = rule,
                    keywordsInput = rule.keywordsCsv,
                    selectedCategory = rule.targetCategory,
                    customCategoryInput = rule.customCategoryName.orEmpty()
                )
            )
        }
    }

    fun dismissRuleEditor() {
        localState.update { it.copy(ruleEditor = null) }
    }

    fun onRuleKeywordsChanged(keywords: String) {
        localState.update { state ->
            state.copy(
                ruleEditor = state.ruleEditor?.copy(keywordsInput = keywords, errorMessage = null)
            )
        }
    }

    fun onRuleCategorySelected(category: Category) {
        localState.update { state ->
            state.copy(
                ruleEditor = state.ruleEditor?.copy(
                    selectedCategory = category,
                    customCategoryInput = if (category == Category.OTHERS) state.ruleEditor.customCategoryInput else ""
                )
            )
        }
    }

    fun onRuleCustomCategoryChanged(customName: String) {
        localState.update { state ->
            state.copy(
                ruleEditor = state.ruleEditor?.copy(customCategoryInput = customName)
            )
        }
    }

    fun saveRule() {
        val editor = localState.value.ruleEditor ?: return
        if (editor.isSaving) return

        val keywords = editor.keywordsInput.trim()
        if (ruleEngine.parseKeywords(keywords).isEmpty()) {
            localState.update { state ->
                state.copy(
                    ruleEditor = editor.copy(errorMessage = "Enter at least one keyword (comma-separated)")
                )
            }
            return
        }

        localState.update { state ->
            state.copy(ruleEditor = editor.copy(isSaving = true, errorMessage = null))
        }

        viewModelScope.launch {
            val editingRule = editor.editingRule
            val stillExists = editingRule != null && uiState.value.rules.any { it.rule.id == editingRule.id }
            val normalizedCustom = Category.normalizeCustomName(
                editor.selectedCategory,
                editor.customCategoryInput
            )
            if (editingRule == null || !stillExists) {
                ruleRepository.createRule(
                    keywordsCsv = keywords,
                    targetCategory = editor.selectedCategory,
                    customCategoryName = normalizedCustom,
                    createdAtEpochMs = clock()
                )
                localState.update {
                    it.copy(
                        ruleEditor = null,
                        statusMessage = "Rule added & applied to matching transactions"
                    )
                }
            } else {
                ruleRepository.updateRule(
                    editingRule.copy(
                        keywordsCsv = keywords,
                        targetCategory = editor.selectedCategory,
                        customCategoryName = normalizedCustom
                    )
                )
                localState.update {
                    it.copy(
                        ruleEditor = null,
                        statusMessage = "Rule updated"
                    )
                }
            }
        }
    }

    fun deleteEditingRule() {
        val editing = localState.value.ruleEditor?.editingRule ?: return
        localState.update { it.copy(ruleEditor = null) }
        viewModelScope.launch {
            ruleRepository.deleteRule(editing.id)
            localState.update {
                it.copy(statusMessage = "Rule deleted")
            }
        }
    }

    fun toggleRuleActive(ruleId: Long, isActive: Boolean) {
        viewModelScope.launch {
            ruleRepository.setRuleActive(ruleId, isActive)
        }
    }

    fun openDisconnectDialog() {
        localState.update {
            it.copy(isDisconnectDialogOpen = true, wipeDataOnDisconnect = false)
        }
    }

    fun dismissDisconnectDialog() {
        localState.update { it.copy(isDisconnectDialogOpen = false) }
    }

    fun onWipeDataOnDisconnectChanged(wipe: Boolean) {
        localState.update { it.copy(wipeDataOnDisconnect = wipe) }
    }

    fun confirmDisconnect() {
        val shouldWipe = localState.value.wipeDataOnDisconnect
        localState.update { it.copy(isDisconnectDialogOpen = false) }
        viewModelScope.launch {
            cancelActiveSyncAction()
            credentialStore.clearCredentials()
            userPreferencesStore.setDemoMode(false)
            if (shouldWipe) {
                wipeLocalDataAction()
            }
            localState.update { it.copy(navigateToLogin = true) }
        }
    }

    fun consumeNavigation() {
        localState.update { it.copy(navigateToLogin = false) }
    }

    private fun buildUiState(
        external: RulesExternalData,
        local: RulesLocalState
    ): RulesUiState {
        val currentMonth = YearMonth.from(Instant.ofEpochMilli(clock()).atZone(zoneId))
        val thisMonthTxs = external.transactions.filter {
            YearMonth.from(Instant.ofEpochMilli(it.timestampEpochMs).atZone(zoneId)) == currentMonth
        }
        val thisMonthDebits = thisMonthTxs.filter { it.direction == TransactionDirection.DEBIT }

        val ruleItems = external.rules.map { rule ->
            val matchedCount = thisMonthDebits.count { tx ->
                val haystack = "${tx.merchantName} ${tx.vpa.orEmpty()}"
                ruleEngine.parseKeywords(rule.keywordsCsv).any { kw ->
                    haystack.contains(kw, ignoreCase = true)
                }
            }
            RuleItemUi(rule = rule, matchedThisMonthCount = matchedCount)
        }

        val lastParsed = external.syncState?.lastParsedAlertTimestampEpochMs
            ?: external.transactions.maxOfOrNull { it.timestampEpochMs }

        return RulesUiState(
            isConnected = external.credentials != null,
            isDemoMode = external.preferences.isDemoMode,
            connectedEmail = external.credentials?.email,
            lastParsedAlertEpochMs = lastParsed,
            alertsParsedThisMonth = thisMonthTxs.size,
            isSyncing = local.isSyncing,
            statusMessage = local.statusMessage,
            activeRuleCount = external.rules.count { it.isActive },
            rules = ruleItems,
            ruleEditor = local.ruleEditor,
            isDisconnectDialogOpen = local.isDisconnectDialogOpen,
            wipeDataOnDisconnect = local.wipeDataOnDisconnect,
            navigateToLogin = local.navigateToLogin
        )
    }

    companion object {
        fun factory(appContainer: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return RulesViewModel(
                        ruleRepository = appContainer.ruleRepository,
                        transactionDao = appContainer.database.transactionDao(),
                        syncStateDao = appContainer.database.syncStateDao(),
                        credentialStore = appContainer.credentialStore,
                        userPreferencesStore = appContainer.userPreferencesStore,
                        syncAction = { appContainer.syncCoordinator.syncNow().newTransactionsCount },
                        wipeLocalDataAction = {
                            appContainer.database.transactionDao().deleteAll()
                            appContainer.database.merchantRuleDao().deleteAll()
                            appContainer.database.balanceSnapshotDao().deleteAll()
                            appContainer.database.syncStateDao().deleteAll()
                        },
                        cancelActiveSyncAction = { appContainer.syncCoordinator.cancelActiveSync() }
                    ) as T
                }
            }
    }
}
