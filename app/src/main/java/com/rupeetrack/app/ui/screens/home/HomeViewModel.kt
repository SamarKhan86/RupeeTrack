package com.rupeetrack.app.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.rupeetrack.app.AppContainer
import com.rupeetrack.app.data.local.BalanceSnapshotDao
import com.rupeetrack.app.data.local.BalanceSnapshotEntity
import com.rupeetrack.app.data.local.TransactionDao
import com.rupeetrack.app.data.local.TransactionEntity
import com.rupeetrack.app.data.prefs.UserPreferences
import com.rupeetrack.app.data.prefs.UserPreferencesStore
import com.rupeetrack.app.domain.balance.BalanceReconciler
import com.rupeetrack.app.domain.model.TransactionDirection
import com.rupeetrack.app.ui.components.CategorySpendSlice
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
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

data class HomeUiState(
    val currentMonthTitle: String = "",
    val previousMonthShortName: String = "",
    val currentMonthSpentPaise: Long = 0L,
    val previousMonthDeltaPercent: Int? = null,
    val budgetCapPaise: Long = UserPreferences.DEFAULT_MONTHLY_BUDGET_PAISE,
    val remainingBudgetPaise: Long = UserPreferences.DEFAULT_MONTHLY_BUDGET_PAISE,
    val isOverBudget: Boolean = false,
    val dailyAveragePaise: Long = 0L,
    val monthlyAlertCount: Int = 0,
    val topCategories: List<CategorySpendSlice> = emptyList(),
    val allCategorySlices: List<CategorySpendSlice> = emptyList(),
    val recentTransactions: List<TransactionEntity> = emptyList(),
    val currentBalancePaise: Long? = null,
    val accountLast4: String = "6885",
    val balanceLastUpdatedEpochMs: Long? = null,
    val isBudgetSheetOpen: Boolean = false,
    val budgetInputRupees: String = "",
    val budgetInputError: String? = null,
    val isRefreshingBalance: Boolean = false,
    val refreshMessage: String? = null,
    val isDemoMode: Boolean = false,
    val hasImapCredentials: Boolean = false
)

private data class HomeLocalState(
    val isBudgetSheetOpen: Boolean = false,
    val budgetInputRupees: String = "",
    val budgetInputError: String? = null,
    val isRefreshingBalance: Boolean = false,
    val refreshMessage: String? = null
)

class HomeViewModel(
    private val transactionDao: TransactionDao,
    private val balanceSnapshotDao: BalanceSnapshotDao,
    private val userPreferencesStore: UserPreferencesStore,
    private val hasImapCredentials: Boolean,
    private val syncAction: suspend () -> Int,
    private val balanceReconciler: BalanceReconciler = BalanceReconciler(),
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val zoneId: ZoneId = ZoneId.of("Asia/Kolkata")
) : ViewModel() {

    private val localState = MutableStateFlow(HomeLocalState())

    val uiState: StateFlow<HomeUiState> = combine(
        transactionDao.observeAll(),
        balanceSnapshotDao.observeAll(),
        userPreferencesStore.preferencesFlow,
        localState
    ) { transactions, snapshots, preferences, local ->
        buildUiState(transactions, snapshots, preferences, local)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = HomeUiState(hasImapCredentials = hasImapCredentials)
    )

    fun openBudgetSheet() {
        val currentRupees = (userPreferencesStore.getPreferences().monthlyBudgetPaise / 100L).toString()
        localState.update {
            it.copy(
                isBudgetSheetOpen = true,
                budgetInputRupees = currentRupees,
                budgetInputError = null
            )
        }
    }

    fun dismissBudgetSheet() {
        localState.update {
            it.copy(isBudgetSheetOpen = false, budgetInputError = null)
        }
    }

    fun onBudgetInputChanged(input: String) {
        val digitsOnly = input.filter { it.isDigit() }
        localState.update {
            it.copy(budgetInputRupees = digitsOnly, budgetInputError = null)
        }
    }

    fun selectBudgetPreset(rupees: Long) {
        localState.update {
            it.copy(budgetInputRupees = rupees.toString(), budgetInputError = null)
        }
    }

    fun saveBudgetCap() {
        val raw = localState.value.budgetInputRupees.trim()
        val rupees = raw.toLongOrNull()
        if (rupees == null || rupees <= 0L) {
            localState.update {
                it.copy(budgetInputError = "Enter a valid budget amount greater than ₹0")
            }
            return
        }
        val paise = rupees * 100L
        userPreferencesStore.setMonthlyBudgetPaise(paise)
        localState.update {
            it.copy(isBudgetSheetOpen = false, budgetInputError = null)
        }
    }

    fun refreshBalance() {
        if (localState.value.isRefreshingBalance) return
        if (!hasImapCredentials) {
            localState.update {
                it.copy(refreshMessage = "Demo mode active — connect IMAP in Rules to sync live alerts")
            }
            return
        }

        localState.update { it.copy(isRefreshingBalance = true, refreshMessage = null) }
        viewModelScope.launch {
            try {
                val newCount = syncAction()
                localState.update {
                    it.copy(
                        isRefreshingBalance = false,
                        refreshMessage = "Synced $newCount new alerts"
                    )
                }
            } catch (t: Throwable) {
                localState.update {
                    it.copy(
                        isRefreshingBalance = false,
                        refreshMessage = t.message ?: "Refresh failed"
                    )
                }
            }
        }
    }

    fun clearRefreshMessage() {
        localState.update { it.copy(refreshMessage = null) }
    }

    private fun buildUiState(
        transactions: List<TransactionEntity>,
        snapshots: List<BalanceSnapshotEntity>,
        preferences: UserPreferences,
        local: HomeLocalState
    ): HomeUiState {
        val nowZoned = Instant.ofEpochMilli(clock()).atZone(zoneId)
        val currentMonth = YearMonth.from(nowZoned)
        val previousMonth = currentMonth.minusMonths(1)
        val elapsedDays = nowZoned.dayOfMonth.coerceAtLeast(1)

        val currentMonthTransactions = transactions.filter {
            YearMonth.from(Instant.ofEpochMilli(it.timestampEpochMs).atZone(zoneId)) == currentMonth
        }
        val previousMonthTransactions = transactions.filter {
            YearMonth.from(Instant.ofEpochMilli(it.timestampEpochMs).atZone(zoneId)) == previousMonth
        }

        val currentSpendTxs = currentMonthTransactions.filter {
            it.direction == TransactionDirection.DEBIT && !it.isExcludedFromSpend
        }
        val previousSpendTxs = previousMonthTransactions.filter {
            it.direction == TransactionDirection.DEBIT && !it.isExcludedFromSpend
        }

        val currentSpentPaise = currentSpendTxs.sumOf { it.effectiveAmountPaise }
        val previousSpentPaise = previousSpendTxs.sumOf { it.effectiveAmountPaise }

        val deltaPercent = if (previousSpentPaise > 0L) {
            (((currentSpentPaise - previousSpentPaise).toDouble() / previousSpentPaise.toDouble()) * 100.0).roundToInt()
        } else {
            null
        }

        val allSlices = currentSpendTxs
            .groupBy { it.category to it.category.displayLabel(it.customCategoryName) }
            .map { (key, list) ->
                val (category, label) = key
                val amount = list.sumOf { it.effectiveAmountPaise }
                val share = if (currentSpentPaise > 0L) {
                    ((amount.toDouble() / currentSpentPaise.toDouble()) * 100.0).roundToInt()
                } else {
                    0
                }
                CategorySpendSlice(
                    category = category,
                    amountPaise = amount,
                    sharePercent = share,
                    label = label
                )
            }
            .sortedByDescending { it.amountPaise }

        val budgetCap = preferences.monthlyBudgetPaise
        val remaining = budgetCap - currentSpentPaise
        val isOver = currentSpentPaise > budgetCap
        val dailyAvg = currentSpentPaise / elapsedDays

        val liveBalance = balanceReconciler.computeLiveBalance(snapshots, transactions)

        val monthTitle = "${currentMonth.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${currentMonth.year}"
        val prevMonthName = previousMonth.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

        return HomeUiState(
            currentMonthTitle = monthTitle,
            previousMonthShortName = prevMonthName,
            currentMonthSpentPaise = currentSpentPaise,
            previousMonthDeltaPercent = deltaPercent,
            budgetCapPaise = budgetCap,
            remainingBudgetPaise = remaining,
            isOverBudget = isOver,
            dailyAveragePaise = dailyAvg,
            monthlyAlertCount = currentMonthTransactions.size,
            topCategories = allSlices.take(4),
            allCategorySlices = allSlices,
            recentTransactions = transactions.take(3),
            currentBalancePaise = liveBalance?.currentBalancePaise,
            accountLast4 = liveBalance?.accountLast4 ?: "6885",
            balanceLastUpdatedEpochMs = liveBalance?.lastUpdatedEpochMs,
            isBudgetSheetOpen = local.isBudgetSheetOpen,
            budgetInputRupees = local.budgetInputRupees,
            budgetInputError = local.budgetInputError,
            isRefreshingBalance = local.isRefreshingBalance,
            refreshMessage = local.refreshMessage,
            isDemoMode = preferences.isDemoMode,
            hasImapCredentials = hasImapCredentials
        )
    }

    companion object {
        fun factory(appContainer: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return HomeViewModel(
                        transactionDao = appContainer.database.transactionDao(),
                        balanceSnapshotDao = appContainer.database.balanceSnapshotDao(),
                        userPreferencesStore = appContainer.userPreferencesStore,
                        hasImapCredentials = appContainer.credentialStore.hasCredentials(),
                        syncAction = { appContainer.syncCoordinator.syncNow().newTransactionsCount }
                    ) as T
                }
            }
    }
}
