package com.rupeetrack.app.domain.parser

import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.ParsedBalanceSnapshot
import com.rupeetrack.app.domain.model.ParsedEmailResult
import com.rupeetrack.app.domain.model.ParsedTransaction
import com.rupeetrack.app.domain.model.PaymentMethod
import com.rupeetrack.app.domain.model.RawEmailMessage
import com.rupeetrack.app.domain.model.SnapshotSource
import com.rupeetrack.app.domain.model.TransactionDirection
import org.jsoup.Jsoup
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

/**
 * Pure-Kotlin parser for HDFC Bank InstaAlert emails (Templates A–E).
 */
class HdfcEmailParser {

    fun parse(email: RawEmailMessage): ParsedEmailResult {
        if (!isAllowedSender(email.from)) return ParsedEmailResult.Ignored

        val normalizedBody = normalizeBody(email.textBody, email.htmlBody)
            ?: return ParsedEmailResult.Ignored

        if (isUnsuccessfulAlert(email.subject, normalizedBody)) {
            return ParsedEmailResult.Ignored
        }

        parseWeeklyBalanceUpdate(email, normalizedBody)?.let { return it }
        parseDepositAlert(email, normalizedBody)?.let { return it }
        parseUpiDebit(email, normalizedBody)?.let { return it }
        parseDebitCardDebit(email, normalizedBody)?.let { return it }

        return ParsedEmailResult.Ignored
    }

    private fun isAllowedSender(fromHeader: String): Boolean {
        val address = fromHeader.substringAfterLast('<', fromHeader)
            .substringBefore('>')
            .trim()
            .lowercase(Locale.ENGLISH)
        return address in ALLOWED_SENDERS
    }

    private fun normalizeBody(textBody: String?, htmlBody: String?): String? {
        val rawText = when {
            !textBody.isNullOrBlank() -> textBody
            !htmlBody.isNullOrBlank() -> Jsoup.parse(htmlBody).text()
            else -> return null
        }
        return rawText
            .replace('\u00A0', ' ')
            .replace(WHITESPACE_REGEX, " ")
            .trim()
            .takeIf { it.isNotEmpty() }
    }

    private fun isUnsuccessfulAlert(subject: String, body: String): Boolean {
        return subject.contains("Payment Unsuccessful", ignoreCase = true) ||
            body.contains("could not be completed", ignoreCase = true) ||
            body.contains("was declined", ignoreCase = true)
    }

    private fun parseWeeklyBalanceUpdate(
        email: RawEmailMessage,
        body: String
    ): ParsedEmailResult.SnapshotOnly? {
        val match = WEEKLY_BALANCE_REGEX.find(body) ?: return null
        val accountLast4 = match.groupValues[1]
        val amountPaise = parsePaise(match.groupValues[2])
        val asOfDate = LocalDate.parse(match.groupValues[3], DD_MMM_YY_FORMATTER)
        val asOfEpochMs = asOfDate.atTime(23, 59, 59).atZone(IST).toInstant().toEpochMilli()

        return ParsedEmailResult.SnapshotOnly(
            ParsedBalanceSnapshot(
                emailMessageId = email.messageId,
                accountLast4 = accountLast4,
                amountPaise = amountPaise,
                sourceType = SnapshotSource.WEEKLY_BALANCE,
                asOfTimestampEpochMs = asOfEpochMs,
                receivedTimestampEpochMs = email.sentEpochMs
            )
        )
    }

    private fun parseDepositAlert(
        email: RawEmailMessage,
        body: String
    ): ParsedEmailResult? {
        val looksLikeDeposit = email.subject.contains("New Deposit Alert", ignoreCase = true) ||
            body.contains("Amount received:", ignoreCase = true)
        if (!looksLikeDeposit) return null

        val amountMatch = DEPOSIT_AMOUNT_REGEX.find(body) ?: return null
        val accountMatch = DEPOSIT_ACCOUNT_REGEX.find(body) ?: return null
        val dateMatch = DEPOSIT_DATE_REGEX.find(body) ?: return null
        val refMatch = DEPOSIT_REFERENCE_REGEX.find(body)

        val amountPaise = parsePaise(amountMatch.groupValues[1])
        val accountLast4 = accountMatch.groupValues[1]
        val parsedDate = LocalDate.parse(dateMatch.groupValues[1], DD_MMM_YYYY_FORMATTER)
        val timestampEpochMs = resolveTimestampWithEmailTime(parsedDate, email.sentEpochMs)

        val rawRefDetails = refMatch?.groupValues?.get(1)?.trim().orEmpty()
        val (merchantName, referenceNo, paymentMethod) = extractDepositDetails(rawRefDetails)

        val transaction = ParsedTransaction(
            emailMessageId = email.messageId,
            imapUid = email.imapUid,
            referenceNo = referenceNo,
            direction = TransactionDirection.CREDIT,
            paymentMethod = paymentMethod,
            accountLast4 = accountLast4,
            cardLast4 = null,
            vpa = null,
            merchantName = merchantName,
            originalAmountPaise = amountPaise,
            category = Category.INCOME,
            timestampEpochMs = timestampEpochMs
        )

        val availableBalanceMatch = DEPOSIT_AVAILABLE_BALANCE_REGEX.find(body)
            ?: return ParsedEmailResult.TransactionOnly(transaction)

        val snapshot = ParsedBalanceSnapshot(
            emailMessageId = email.messageId,
            accountLast4 = accountLast4,
            amountPaise = parsePaise(availableBalanceMatch.groupValues[1]),
            sourceType = SnapshotSource.DEPOSIT_ALERT,
            asOfTimestampEpochMs = timestampEpochMs,
            receivedTimestampEpochMs = email.sentEpochMs
        )
        return ParsedEmailResult.TransactionAndSnapshot(transaction, snapshot)
    }

    private fun extractDepositDetails(rawRefDetails: String): Triple<String, String?, PaymentMethod> {
        if (rawRefDetails.isEmpty()) {
            return Triple("Bank Deposit", null, PaymentMethod.BANK_TRANSFER)
        }
        val paymentMethod = if (rawRefDetails.contains("UPI", ignoreCase = true)) {
            PaymentMethod.UPI
        } else {
            PaymentMethod.BANK_TRANSFER
        }
        val parts = rawRefDetails.split('-').map { it.trim() }.filter { it.isNotEmpty() }
        val isStructuredTransfer = parts.size >= 4 && (
            parts[0].contains("NEFT", ignoreCase = true) ||
                parts[0].contains("IMPS", ignoreCase = true) ||
                parts[0].contains("RTGS", ignoreCase = true)
            )
        return if (isStructuredTransfer) {
            Triple(parts[2], parts.last(), paymentMethod)
        } else {
            Triple(rawRefDetails, rawRefDetails, paymentMethod)
        }
    }

    private fun parseUpiDebit(
        email: RawEmailMessage,
        body: String
    ): ParsedEmailResult.TransactionOnly? {
        val match = UPI_BODY_REGEX.find(body) ?: return null
        val amountPaise = parsePaise(match.groupValues[1])
        val accountLast4 = match.groupValues[2]
        val vpa = match.groupValues[3]
        val merchantName = match.groupValues[4].trim()
        val parsedDate = LocalDate.parse(match.groupValues[5], DD_MM_YY_FORMATTER)
        val referenceNo = UPI_REF_REGEX.find(body)?.groupValues?.get(1)
        val timestampEpochMs = resolveTimestampWithEmailTime(parsedDate, email.sentEpochMs)

        return ParsedEmailResult.TransactionOnly(
            ParsedTransaction(
                emailMessageId = email.messageId,
                imapUid = email.imapUid,
                referenceNo = referenceNo,
                direction = TransactionDirection.DEBIT,
                paymentMethod = PaymentMethod.UPI,
                accountLast4 = accountLast4,
                cardLast4 = null,
                vpa = vpa,
                merchantName = merchantName,
                originalAmountPaise = amountPaise,
                category = Category.UNCATEGORIZED,
                timestampEpochMs = timestampEpochMs
            )
        )
    }

    private fun parseDebitCardDebit(
        email: RawEmailMessage,
        body: String
    ): ParsedEmailResult.TransactionOnly? {
        val match = CARD_DEBIT_REGEX.find(body) ?: return null
        val amountPaise = parsePaise(match.groupValues[1])
        val cardLast4 = match.groupValues[2]
        val merchantName = match.groupValues[3].trim()
        val dateTimeStr = "${match.groupValues[4].trim()} ${match.groupValues[5].trim()}"
        val timestampEpochMs = LocalDateTime.parse(dateTimeStr, CARD_DATE_TIME_FORMATTER)
            .atZone(IST)
            .toInstant()
            .toEpochMilli()

        return ParsedEmailResult.TransactionOnly(
            ParsedTransaction(
                emailMessageId = email.messageId,
                imapUid = email.imapUid,
                referenceNo = null,
                direction = TransactionDirection.DEBIT,
                paymentMethod = PaymentMethod.DEBIT_CARD,
                accountLast4 = "",
                cardLast4 = cardLast4,
                vpa = null,
                merchantName = merchantName,
                originalAmountPaise = amountPaise,
                category = Category.UNCATEGORIZED,
                timestampEpochMs = timestampEpochMs
            )
        )
    }

    private fun resolveTimestampWithEmailTime(date: LocalDate, sentEpochMs: Long): Long {
        val sentZoned = Instant.ofEpochMilli(sentEpochMs).atZone(IST)
        return if (sentZoned.toLocalDate() == date) {
            sentEpochMs
        } else {
            date.atTime(sentZoned.toLocalTime()).atZone(IST).toInstant().toEpochMilli()
        }
    }

    private fun parsePaise(amountStr: String): Long {
        val cleaned = amountStr.replace(",", "").trim()
        val parts = cleaned.split('.')
        val rupees = parts[0].toLong()
        val paise = if (parts.size > 1) parts[1].padEnd(2, '0').take(2).toLong() else 0L
        return rupees * 100L + paise
    }

    private companion object {
        val IST: ZoneId = ZoneId.of("Asia/Kolkata")
        val ALLOWED_SENDERS = setOf("alerts@hdfcbank.bank.in", "alerts@hdfcbank.net")
        val WHITESPACE_REGEX = Regex("""\s+""")

        val UPI_BODY_REGEX = Regex(
            """Rs\.?\s*([\d,]+\.\d{2})\s+is\s+debited\s+from\s+your\s+account\s+ending\s+(\d{4})\s+towards\s+VPA\s+([^\s]+)\s+\(([^)]+)\)\s+on\s+(\d{2}-\d{2}-\d{2})""",
            RegexOption.IGNORE_CASE
        )
        val UPI_REF_REGEX = Regex(
            """UPI\s+transaction\s+reference\s+no\.?:\s*(\d+)""",
            RegexOption.IGNORE_CASE
        )

        val CARD_DEBIT_REGEX = Regex(
            """Rs\.?\s*([\d,]+\.\d{2})\s+is\s+debited\s+from\s+your\s+HDFC\s+Bank\s+Debit\s+Card\s+ending\s+(\d{4})\s+at\s+(.+?)\s+on\s+(\d{1,2}\s+[A-Za-z]{3},\s*\d{4})\s+at\s+(\d{2}:\d{2}:\d{2})""",
            RegexOption.IGNORE_CASE
        )

        val DEPOSIT_AMOUNT_REGEX = Regex(
            """Amount\s+received:\s*(?:INR|Rs\.?)\s*([\d,]+\.\d{2})""",
            RegexOption.IGNORE_CASE
        )
        val DEPOSIT_ACCOUNT_REGEX = Regex(
            """Account:\s*XX(\d{4})""",
            RegexOption.IGNORE_CASE
        )
        val DEPOSIT_DATE_REGEX = Regex(
            """Date:\s*(\d{2}-[A-Za-z]{3}-\d{4})""",
            RegexOption.IGNORE_CASE
        )
        val DEPOSIT_REFERENCE_REGEX = Regex(
            """Reference\s+Details:\s*(.+?)(?=\s*Available\s+Balance:)""",
            RegexOption.IGNORE_CASE
        )
        val DEPOSIT_AVAILABLE_BALANCE_REGEX = Regex(
            """Available\s+Balance:\s*(?:INR|Rs\.?)\s*([\d,]+\.\d{2})""",
            RegexOption.IGNORE_CASE
        )

        val WEEKLY_BALANCE_REGEX = Regex(
            """Available\s+balance\s+in\s+your\s+account\s+ending\s+XX(\d{4})\s+is\s+(?:Rs\.?\s*)?(?:INR\s*)?([\d,]+\.\d{2})\s+as\s+on\s+(\d{2}-[A-Za-z]{3}-\d{2})""",
            RegexOption.IGNORE_CASE
        )

        val DD_MM_YY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MM-yy", Locale.ENGLISH)
        val DD_MMM_YY_FORMATTER: DateTimeFormatter = DateTimeFormatterBuilder()
            .parseCaseInsensitive()
            .appendPattern("dd-MMM-yy")
            .toFormatter(Locale.ENGLISH)
        val DD_MMM_YYYY_FORMATTER: DateTimeFormatter = DateTimeFormatterBuilder()
            .parseCaseInsensitive()
            .appendPattern("dd-MMM-yyyy")
            .toFormatter(Locale.ENGLISH)
        val CARD_DATE_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatterBuilder()
            .parseCaseInsensitive()
            .appendPattern("d MMM, yyyy HH:mm:ss")
            .toFormatter(Locale.ENGLISH)
    }
}
