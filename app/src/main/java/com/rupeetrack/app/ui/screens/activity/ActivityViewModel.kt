package com.rupeetrack.app.ui.screens.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.rupeetrack.app.AppContainer
import com.rupeetrack.app.data.local.TransactionDao
import com.rupeetrack.app.data.local.TransactionEntity
import com.rupeetrack.app.domain.filter.ActivityFilterCriteria
import com.rupeetrack.app.domain.filter.ActivityQuickFilter
import com.rupeetrack.app.domain.filter.TransactionDateGroup
import com.rupeetrack.app.domain.filter.TransactionFilter
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.TransactionDirection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale

data class ActivityUiState(
    val criteria: ActivityFilterCriteria = ActivityFilterCriteria(),
    val availableMonths: List<YearMonth> = emptyList(),
    val uncategorizedCount: Int = 0,
    val groups: List<TransactionDateGroup> = emptyList(),
    val filteredSpendPaise: Long = 0L,
    val matchCount: Int = 0,
    val showSummaryBanner: Boolean = false
)

class ActivityViewModel(
    transactionDao: TransactionDao,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val zoneId: ZoneId = ZoneId.of("Asia/Kolkata")
) : ViewModel() {

    private val criteriaFlow = MutableStateFlow(ActivityFilterCriteria())

    val uiState: StateFlow<ActivityUiState> = combine(
        transactionDao.observeAll(),
        criteriaFlow
    ) { transactions, criteria ->
        buildUiState(transactions, criteria)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = ActivityUiState()
    )

    fun onQueryChanged(query: String) {
        criteriaFlow.update { it.copy(query = query) }
    }

    fun onTagClicked(tag: String) {
        val clean = tag.trim().removePrefix("#").lowercase(Locale.ROOT)
        if (clean.isNotEmpty()) {
            criteriaFlow.update { it.copy(query = "#$clean") }
        }
    }

    fun selectMonth(month: YearMonth?) {
        criteriaFlow.update { it.copy(month = month) }
    }

    fun selectQuickFilter(quickFilter: ActivityQuickFilter) {
        criteriaFlow.update {
            if (quickFilter == ActivityQuickFilter.ALL) {
                it.copy(quickFilter = ActivityQuickFilter.ALL, category = null)
            } else {
                it.copy(quickFilter = quickFilter, category = null)
            }
        }
    }

    fun selectCategory(category: Category?) {
        criteriaFlow.update { current ->
            val next = if (current.category == category) null else category
            current.copy(
                category = next,
                quickFilter = ActivityQuickFilter.ALL
            )
        }
    }

    fun clearAllFilters() {
        criteriaFlow.value = ActivityFilterCriteria()
    }

    private fun buildUiState(
        transactions: List<TransactionEntity>,
        criteria: ActivityFilterCriteria
    ): ActivityUiState {
        val filtered = TransactionFilter.apply(
            transactions = transactions,
            criteria = criteria,
            zoneId = zoneId
        )
        val groups = TransactionFilter.groupByDate(
            transactions = filtered.transactions,
            nowEpochMs = clock(),
            zoneId = zoneId
        )
        val availableMonths = transactions
            .map { YearMonth.from(Instant.ofEpochMilli(it.timestampEpochMs).atZone(zoneId)) }
            .distinct()
            .sortedDescending()
        val uncategorizedCount = transactions.count {
            it.direction == TransactionDirection.DEBIT && it.category == Category.UNCATEGORIZED
        }

        return ActivityUiState(
            criteria = criteria,
            availableMonths = availableMonths,
            uncategorizedCount = uncategorizedCount,
            groups = groups,
            filteredSpendPaise = filtered.filteredSpendPaise,
            matchCount = filtered.transactions.size,
            showSummaryBanner = filtered.hasActiveFilter
        )
    }

    companion object {
        fun factory(appContainer: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ActivityViewModel(
                        transactionDao = appContainer.database.transactionDao()
                    ) as T
                }
            }
    }
}
