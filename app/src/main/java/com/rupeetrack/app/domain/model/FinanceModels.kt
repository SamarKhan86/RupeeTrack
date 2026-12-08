package com.rupeetrack.app.domain.model

enum class TransactionDirection {
    DEBIT,
    CREDIT
}

enum class PaymentMethod {
    UPI,
    DEBIT_CARD,
    BANK_TRANSFER
}

enum class Category(
    val displayName: String,
    val isCreditOnly: Boolean = false
) {
    FOOD("Food"),
    GROCERIES("Groceries"),
    SHOPPING("Shopping"),
    TRANSIT("Transit"),
    FUEL("Fuel"),
    BILLS("Bills"),
    ENTERTAINMENT("Entertainment"),
    GAMES("Games"),
    HEALTH("Health"),
    SUBSCRIPTIONS("Subscriptions"),
    EDUCATION("Education"),
    TRANSFERS("Transfers"),
    OTHERS("Others"),
    UNCATEGORIZED("Uncategorized"),
    INCOME("Income", isCreditOnly = true);

    fun displayLabel(customCategoryName: String?): String =
        if (this == OTHERS) {
            customCategoryName?.trim()?.takeIf { it.isNotEmpty() } ?: displayName
        } else {
            displayName
        }

    companion object {
        fun normalizeCustomName(category: Category, rawName: String?): String? =
            if (category == OTHERS) {
                rawName?.trim()?.takeIf { it.isNotEmpty() }
            } else {
                null
            }
    }
}

enum class SnapshotSource {
    DEPOSIT_ALERT,
    WEEKLY_BALANCE
}

data class RawEmailMessage(
    val messageId: String,
    val imapUid: Long? = null,
    val from: String,
    val subject: String,
    val sentEpochMs: Long,
    val textBody: String? = null,
    val htmlBody: String? = null
)

data class ParsedTransaction(
    val emailMessageId: String,
    val imapUid: Long?,
    val referenceNo: String?,
    val direction: TransactionDirection,
    val paymentMethod: PaymentMethod,
    val accountLast4: String,
    val cardLast4: String?,
    val vpa: String?,
    val merchantName: String,
    val originalAmountPaise: Long,
    val category: Category,
    val timestampEpochMs: Long
)

data class ParsedBalanceSnapshot(
    val emailMessageId: String,
    val accountLast4: String,
    val amountPaise: Long,
    val sourceType: SnapshotSource,
    val asOfTimestampEpochMs: Long,
    val receivedTimestampEpochMs: Long
)

sealed class ParsedEmailResult {
    data class TransactionOnly(val transaction: ParsedTransaction) : ParsedEmailResult()
    data class SnapshotOnly(val snapshot: ParsedBalanceSnapshot) : ParsedEmailResult()
    data class TransactionAndSnapshot(
        val transaction: ParsedTransaction,
        val snapshot: ParsedBalanceSnapshot
    ) : ParsedEmailResult()

    data object Ignored : ParsedEmailResult()
}
