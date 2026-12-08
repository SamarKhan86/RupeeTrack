package com.rupeetrack.app.domain.filter

import com.rupeetrack.app.data.local.TransactionEntity
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.PaymentMethod
import com.rupeetrack.app.domain.model.TransactionDirection
import com.rupeetrack.app.ui.theme.CurrencyFormatter
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class ActivityQuickFilter {
    ALL,
    UNCATEGORIZED,
    UPI,
    CARD,
    CREDITS
}

data class ActivityFilterCriteria(
    val query: String = "",
    val month: YearMonth? = null,
    val quickFilter: ActivityQuickFilter = ActivityQuickFilter.ALL,
    val category: Category? = null
) {
    val hasActiveFilter: Boolean
        get() = query.isNotBlank() ||
            month != null ||
            quickFilter != ActivityQuickFilter.ALL ||
            category != null
}

data class FilteredActivityResult(
    val transactions: List<TransactionEntity>,
    val filteredSpendPaise: Long,
    val hasActiveFilter: Boolean
)

data class TransactionDateGroup(
    val date: LocalDate,
    val header: String,
    val dailySpendPaise: Long,
    val transactions: List<TransactionEntity>
)

object TransactionFilter {

    private val dateHeaderFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)

    fun apply(
        transactions: List<TransactionEntity>,
        criteria: ActivityFilterCriteria,
        zoneId: ZoneId = ZoneId.of("Asia/Kolkata")
    ): FilteredActivityResult {
        val normalizedQuery = criteria.query.trim().lowercase(Locale.ROOT)
        val tagQuery = normalizedQuery.removePrefix("#")

        val matched = transactions.filter { tx ->
            val matchesMonth = criteria.month == null ||
                YearMonth.from(Instant.ofEpochMilli(tx.timestampEpochMs).atZone(zoneId)) == criteria.month

            val matchesQuick = when (criteria.quickFilter) {
                ActivityQuickFilter.ALL -> true
                ActivityQuickFilter.UNCATEGORIZED ->
                    tx.direction == TransactionDirection.DEBIT && tx.category == Category.UNCATEGORIZED
                ActivityQuickFilter.UPI -> tx.paymentMethod == PaymentMethod.UPI
                ActivityQuickFilter.CARD -> tx.paymentMethod == PaymentMethod.DEBIT_CARD
                ActivityQuickFilter.CREDITS -> tx.direction == TransactionDirection.CREDIT
            }

            val matchesCategory = criteria.category == null || tx.category == criteria.category

            val matchesQuery = if (normalizedQuery.isEmpty()) {
                true
            } else {
                matchesSearchQuery(tx, normalizedQuery, tagQuery)
            }

            matchesMonth && matchesQuick && matchesCategory && matchesQuery
        }

        val spendTotal = matched
            .filter { it.direction == TransactionDirection.DEBIT && !it.isExcludedFromSpend }
            .sumOf { it.effectiveAmountPaise }

        return FilteredActivityResult(
            transactions = matched,
            filteredSpendPaise = spendTotal,
            hasActiveFilter = criteria.hasActiveFilter
        )
    }

    fun groupByDate(
        transactions: List<TransactionEntity>,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.of("Asia/Kolkata")
    ): List<TransactionDateGroup> {
        if (transactions.isEmpty()) return emptyList()

        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val yesterday = today.minusDays(1)

        return transactions
            .groupBy { Instant.ofEpochMilli(it.timestampEpochMs).atZone(zoneId).toLocalDate() }
            .entries
            .sortedByDescending { it.key }
            .map { (date, items) ->
                val header = when (date) {
                    today -> "Today"
                    yesterday -> "Yesterday"
                    else -> date.format(dateHeaderFormatter)
                }
                val dailySpend = items
                    .filter { it.direction == TransactionDirection.DEBIT && !it.isExcludedFromSpend }
                    .sumOf { it.effectiveAmountPaise }

                TransactionDateGroup(
                    date = date,
                    header = header,
                    dailySpendPaise = dailySpend,
                    transactions = items
                )
            }
    }

    fun parseTags(tagsCsv: String?): List<String> =
        tagsCsv.orEmpty()
            .split(",")
            .map { it.trim().removePrefix("#").lowercase(Locale.ROOT) }
            .filter { it.isNotBlank() }
            .distinct()

    private fun matchesSearchQuery(
        tx: TransactionEntity,
        normalizedQuery: String,
        tagQuery: String
    ): Boolean {
        if (tx.merchantName.lowercase(Locale.ROOT).contains(normalizedQuery)) return true
        if (tx.vpa?.lowercase(Locale.ROOT)?.contains(normalizedQuery) == true) return true
        if (tx.referenceNo?.lowercase(Locale.ROOT)?.contains(normalizedQuery) == true) return true
        if (tx.note?.lowercase(Locale.ROOT)?.contains(normalizedQuery) == true) return true
        if (tx.customCategoryName?.lowercase(Locale.ROOT)?.contains(normalizedQuery) == true) return true

        val tags = parseTags(tx.tagsCsv)
        if (tagQuery.isNotEmpty() && tags.any { it.contains(tagQuery) }) return true

        val formattedInr = CurrencyFormatter.formatInr(tx.effectiveAmountPaise).lowercase(Locale.ROOT)
        val formattedWithPaise = CurrencyFormatter.formatInr(tx.effectiveAmountPaise, showPaise = true).lowercase(Locale.ROOT)
        val rawRupees = (tx.effectiveAmountPaise / 100L).toString()
        if (formattedInr.contains(normalizedQuery) ||
            formattedWithPaise.contains(normalizedQuery) ||
            rawRupees.contains(normalizedQuery)
        ) {
            return true
        }

        return false
    }
}
