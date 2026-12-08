package com.rupeetrack.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.PaymentMethod
import com.rupeetrack.app.domain.model.TransactionDirection
import com.rupeetrack.app.ui.theme.RupeeTrackTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class CategoryColors(
    val accent: Color,
    val container: Color,
    val onContainer: Color
)

@Composable
fun categoryColors(category: Category): CategoryColors {
    val colors = RupeeTrackTheme.colors
    return when (category) {
        Category.FOOD -> CategoryColors(
            accent = colors.warning,
            container = colors.warningContainer,
            onContainer = colors.onWarningContainer
        )
        Category.GROCERIES -> CategoryColors(
            accent = colors.positive,
            container = colors.positiveContainer,
            onContainer = colors.onPositiveContainer
        )
        Category.TRANSIT -> CategoryColors(
            accent = colors.info,
            container = colors.infoContainer,
            onContainer = colors.onInfoContainer
        )
        Category.SHOPPING -> CategoryColors(
            accent = colors.primary,
            container = colors.primaryContainer,
            onContainer = colors.onPrimaryContainer
        )
        Category.BILLS, Category.ENTERTAINMENT -> CategoryColors(
            accent = colors.negative,
            container = colors.negativeContainer,
            onContainer = colors.onNegativeContainer
        )
        Category.FUEL -> CategoryColors(
            accent = colors.warning,
            container = colors.warningContainer,
            onContainer = colors.onWarningContainer
        )
        Category.GAMES -> CategoryColors(
            accent = colors.primary,
            container = colors.primaryContainer,
            onContainer = colors.onPrimaryContainer
        )
        Category.HEALTH -> CategoryColors(
            accent = colors.positive,
            container = colors.positiveContainer,
            onContainer = colors.onPositiveContainer
        )
        Category.SUBSCRIPTIONS -> CategoryColors(
            accent = colors.info,
            container = colors.infoContainer,
            onContainer = colors.onInfoContainer
        )
        Category.EDUCATION, Category.TRANSFERS -> CategoryColors(
            accent = colors.primary,
            container = colors.primaryContainer,
            onContainer = colors.onPrimaryContainer
        )
        Category.INCOME -> CategoryColors(
            accent = colors.positive,
            container = colors.positiveContainer,
            onContainer = colors.onPositiveContainer
        )
        Category.OTHERS, Category.UNCATEGORIZED -> CategoryColors(
            accent = colors.onSurfaceMuted,
            container = colors.surfaceElevated,
            onContainer = colors.onSurfaceElevated
        )
    }
}

fun merchantInitials(merchantName: String): String {
    val words = merchantName
        .trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
    return when {
        words.isEmpty() -> "TX"
        words.size == 1 -> words[0].take(2).uppercase(Locale.ROOT)
        else -> "${words[0].first()}${words[1].first()}".uppercase(Locale.ROOT)
    }
}

fun paymentMethodLabel(
    paymentMethod: PaymentMethod,
    direction: TransactionDirection
): String = when {
    direction == TransactionDirection.CREDIT && paymentMethod == PaymentMethod.BANK_TRANSFER -> "NEFT Credit"
    direction == TransactionDirection.CREDIT && paymentMethod == PaymentMethod.UPI -> "UPI Credit"
    paymentMethod == PaymentMethod.UPI -> "UPI"
    paymentMethod == PaymentMethod.DEBIT_CARD -> "Debit Card"
    paymentMethod == PaymentMethod.BANK_TRANSFER -> "Bank Transfer"
    else -> "Payment"
}

private val istZone: ZoneId = ZoneId.of("Asia/Kolkata")
private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val dateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM, h:mm a", Locale.ENGLISH)

fun formatTimeIst(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs).atZone(istZone).format(timeFormatter)

fun formatDateTimeIst(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs).atZone(istZone).format(dateTimeFormatter)
