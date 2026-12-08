package com.rupeetrack.app.ui.theme

import kotlin.math.abs

/**
 * Pure-Kotlin Indian Rupee (`₹`) and percentage formatter using 3-2-2 digit grouping.
 */
object CurrencyFormatter {

    fun formatInr(
        amountPaise: Long,
        showPaise: Boolean = false,
        signed: Boolean = false,
        isCredit: Boolean = false
    ): String {
        val isNegative = amountPaise < 0L
        val absPaise = if (amountPaise == Long.MIN_VALUE) Long.MAX_VALUE else abs(amountPaise)
        val rupees = absPaise / 100L
        val paise = (absPaise % 100L).toInt()

        val prefix = when {
            isNegative -> "-"
            signed && isCredit -> "+"
            signed -> "-"
            else -> ""
        }

        val groupedRupees = formatIndianGrouping(rupees)
        return if (showPaise) {
            val paiseSuffix = paise.toString().padStart(2, '0')
            "${prefix}₹$groupedRupees.$paiseSuffix"
        } else {
            "${prefix}₹$groupedRupees"
        }
    }

    fun formatPercent(percent: Int): String = "$percent%"

    private fun formatIndianGrouping(value: Long): String {
        val digits = value.toString()
        if (digits.length <= 3) return digits

        val lastThree = digits.substring(digits.length - 3)
        val remaining = digits.substring(0, digits.length - 3)
        val sb = StringBuilder()
        var idx = remaining.length
        while (idx > 0) {
            val start = (idx - 2).coerceAtLeast(0)
            if (sb.isNotEmpty()) {
                sb.insert(0, ',')
            }
            sb.insert(0, remaining.substring(start, idx))
            idx = start
        }
        return "$sb,$lastThree"
    }
}
