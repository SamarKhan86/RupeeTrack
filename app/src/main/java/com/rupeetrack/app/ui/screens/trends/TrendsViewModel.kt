package com.rupeetrack.app.ui.screens.trends

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.rupeetrack.app.AppContainer
import com.rupeetrack.app.data.local.TransactionDao
import com.rupeetrack.app.data.local.TransactionEntity
import com.rupeetrack.app.data.prefs.UserPreferences
import com.rupeetrack.app.data.prefs.UserPreferencesStore
import com.rupeetrack.app.domain.model.PaymentMethod
import com.rupeetrack.app.domain.model.TransactionDirection
import com.rupeetrack.app.ui.components.CategorySpendSlice
import com.rupeetrack.app.ui.components.MonthlyBarItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

data class TrendsUiState(
    val monthlyBars: List<MonthlyBarItem> = emptyList(),
    val selectedMonth: YearMonth = YearMonth.now(),
    val selectedMonthTitle: String = "",
    val priorMonthShortName: String = "",
    val selectedMonthTotalSpentPaise: Long = 0L,
    val priorMonthDeltaPercent: Int? = null,
    val categoryBreakdown: List<CategorySpendSlice> = emptyList(),
    val budgetCapPaise: Long = UserPreferences.DEFAULT_MONTHLY_BUDGET_PAISE,
    val remainingBudgetPaise: Long = UserPreferences.DEFAULT_MONTHLY_BUDGET_PAISE,
    val isOverBudget: Boolean = false,
    val budgetProgress: Float = 0f,
    val dailyAveragePaise: Long = 0L,
    val topSpendSlice: CategorySpendSlice? = null,
    val upiSharePercent: Int = 0
)

class TrendsViewModel(
    private val transactionDao: TransactionDao,
    private val userPreferencesStore: UserPreferencesStore,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val zoneId: ZoneId = ZoneId.of("Asia/Kolkata")
) : ViewModel() {

    private val currentMonth: YearMonth
        get() = YearMonth.from(Instant.ofEpochMilli(clock()).atZone(zoneId))

    private val selectedMonthFlow = MutableStateFlow(currentMonth)

    val uiState: StateFlow<TrendsUiState> = combine(
        transactionDao.observeAll(),
        userPreferencesStore.preferencesFlow,
        selectedMonthFlow
    ) { transactions, preferences, selectedMonth ->
        buildUiState(transactions, preferences, selectedMonth)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = TrendsUiState(selectedMonth = currentMonth)
    )

    fun selectMonth(month: YearMonth) {
        selectedMonthFlow.value = month
    }

    private fun buildUiState(
        transactions: List<TransactionEntity>,
        preferences: UserPreferences,
        selectedMonth: YearMonth
    ): TrendsUiState {
        val nowZoned = Instant.ofEpochMilli(clock()).atZone(zoneId)
        val nowMonth = YearMonth.from(nowZoned)

        val spendTxsByMonth = transactions
            .filter { it.direction == TransactionDirection.DEBIT && !it.isExcludedFromSpend }
            .groupBy { YearMonth.from(Instant.ofEpochMilli(it.timestampEpochMs).atZone(zoneId)) }

        val bars = (5 downTo 0).map { offset ->
            val month = nowMonth.minusMonths(offset.toLong())
            val monthTotal = spendTxsByMonth[month].orEmpty().sumOf { it.effectiveAmountPaise }
            MonthlyBarItem(
                month = month,
                totalSpentPaise = monthTotal,
                isSelected = month == selectedMonth
            )
        }

        val selectedSpendTxs = spendTxsByMonth[selectedMonth].orEmpty()
        val selectedTotal = selectedSpendTxs.sumOf { it.effectiveAmountPaise }

        val priorMonth = selectedMonth.minusMonths(1)
        val priorTotal = spendTxsByMonth[priorMonth].orEmpty().sumOf { it.effectiveAmountPaise }
        val deltaPercent = if (priorTotal > 0L) {
            (((selectedTotal - priorTotal).toDouble() / priorTotal.toDouble()) * 100.0).roundToInt()
        } else {
            null
        }

        val breakdown = selectedSpendTxs
            .groupBy { it.category to it.category.displayLabel(it.customCategoryName) }
            .map { (key, list) ->
                val (category, label) = key
                val amount = list.sumOf { it.effectiveAmountPaise }
                val share = if (selectedTotal > 0L) {
                    ((amount.toDouble() / selectedTotal.toDouble()) * 100.0).roundToInt()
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
        val remaining = budgetCap - selectedTotal
        val isOver = selectedTotal > budgetCap
        val progress = if (budgetCap > 0L) {
            (selectedTotal.toFloat() / budgetCap.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        val daysInPeriod = if (selectedMonth == nowMonth) {
            nowZoned.dayOfMonth.coerceAtLeast(1)
        } else {
            selectedMonth.lengthOfMonth().coerceAtLeast(1)
        }
        val dailyAvg = selectedTotal / daysInPeriod

        val upiTotal = selectedSpendTxs
            .filter { it.paymentMethod == PaymentMethod.UPI }
            .sumOf { it.effectiveAmountPaise }
        val upiShare = if (selectedTotal > 0L) {
            ((upiTotal.toDouble() / selectedTotal.toDouble()) * 100.0).roundToInt()
        } else {
            0
        }

        val selectedTitle = "${selectedMonth.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${selectedMonth.year}"
        val priorShort = priorMonth.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)

        return TrendsUiState(
            monthlyBars = bars,
            selectedMonth = selectedMonth,
            selectedMonthTitle = selectedTitle,
            priorMonthShortName = priorShort,
            selectedMonthTotalSpentPaise = selectedTotal,
            priorMonthDeltaPercent = deltaPercent,
            categoryBreakdown = breakdown,
            budgetCapPaise = budgetCap,
            remainingBudgetPaise = remaining,
            isOverBudget = isOver,
            budgetProgress = progress,
            dailyAveragePaise = dailyAvg,
            topSpendSlice = breakdown.firstOrNull(),
            upiSharePercent = upiShare
        )
    }

    companion object {
        fun factory(appContainer: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return TrendsViewModel(
                        transactionDao = appContainer.database.transactionDao(),
                        userPreferencesStore = appContainer.userPreferencesStore
                    ) as T
                }
            }
    }
}
