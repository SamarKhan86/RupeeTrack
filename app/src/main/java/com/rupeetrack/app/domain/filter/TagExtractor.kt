package com.rupeetrack.app.domain.filter

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

/**
 * Pure-Kotlin helpers for extracting `#tag` tokens from transaction notes
 * and parsing/formatting `₹` amounts for editing.
 */
object TagExtractor {

    private val tagRegex = Regex("#([A-Za-z0-9_]+)")

    fun extractTags(note: String?): List<String> {
        if (note.isNullOrBlank()) return emptyList()
        return tagRegex.findAll(note)
            .map { it.groupValues[1].lowercase(Locale.ROOT) }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
    }

    fun extractTagsCsv(note: String?): String? {
        val tags = extractTags(note)
        return if (tags.isEmpty()) null else tags.joinToString(",")
    }

    fun parseRupeesToPaise(input: String): Long? {
        val cleaned = input.trim().replace(",", "").replace("₹", "")
        if (cleaned.isEmpty()) return null
        val decimal = cleaned.toBigDecimalOrNull() ?: return null
        if (decimal <= BigDecimal.ZERO) return null
        return try {
            decimal.multiply(BigDecimal(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        } catch (_: ArithmeticException) {
            null
        }
    }

    fun formatPaiseForInput(paise: Long): String {
        val rupees = paise / 100L
        val rem = (paise % 100L).toInt()
        return if (rem == 0) {
            rupees.toString()
        } else {
            "$rupees.${rem.toString().padStart(2, '0')}"
        }
    }
}
