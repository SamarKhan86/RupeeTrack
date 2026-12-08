package com.rupeetrack.app.domain

import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.ParsedEmailResult
import com.rupeetrack.app.domain.model.PaymentMethod
import com.rupeetrack.app.domain.model.RawEmailMessage
import com.rupeetrack.app.domain.model.SnapshotSource
import com.rupeetrack.app.domain.model.TransactionDirection
import com.rupeetrack.app.domain.parser.HdfcEmailParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

class HdfcEmailParserTest {

    private val parser = HdfcEmailParser()

    private fun istEpochMs(isoDateTime: String): Long =
        ZonedDateTime.parse(isoDateTime).toInstant().toEpochMilli()

    @Test
    fun `parses upi_debit fixture as UPI debit with exact paise, VPA, merchant, ref, and Date-header time`() {
        val sentMs = istEpochMs("2026-12-01T22:48:00+05:30")
        val email = RawEmailMessage(
            messageId = "<upi-debit-1@hdfcbank.bank.in>",
            imapUid = 101L,
            from = "HDFC Bank InstaAlerts <alerts@hdfcbank.bank.in>",
            subject = "You have done a UPI txn. Check details!",
            sentEpochMs = sentMs,
            textBody = """
                Dear Customer,

                Greetings from HDFC Bank!

                Rs.488.76 is debited from your account ending 6885 towards VPA
                *********1.bd@axisbank (Google Play) on 01-12-26.

                UPI transaction reference no.: 967763533356.

                If you did not authorize this transaction, please report it immediately at:
                a. When in India (Toll free): 1800 258 6161
                b. When abroad: 9122 61606160
                c. Or SMS 'BLOCK UPI' to 7308080808.

                We're here to support you in every step of the way.

                Warm regards,
                HDFC Bank
            """.trimIndent()
        )

        val result = parser.parse(email)
        assertTrue(result is ParsedEmailResult.TransactionOnly)
        val tx = (result as ParsedEmailResult.TransactionOnly).transaction

        assertEquals("<upi-debit-1@hdfcbank.bank.in>", tx.emailMessageId)
        assertEquals(101L, tx.imapUid)
        assertEquals(TransactionDirection.DEBIT, tx.direction)
        assertEquals(PaymentMethod.UPI, tx.paymentMethod)
        assertEquals(48876L, tx.originalAmountPaise)
        assertEquals("6885", tx.accountLast4)
        assertNull(tx.cardLast4)
        assertEquals("*********1.bd@axisbank", tx.vpa)
        assertEquals("Google Play", tx.merchantName)
        assertEquals("967763533356", tx.referenceNo)
        assertEquals(Category.UNCATEGORIZED, tx.category)
        assertEquals(sentMs, tx.timestampEpochMs)
    }

    @Test
    fun `parses upi_debit_example2 fixture`() {
        val sentMs = istEpochMs("2026-12-08T13:56:00+05:30")
        val email = RawEmailMessage(
            messageId = "<upi-debit-2@hdfcbank.bank.in>",
            imapUid = 102L,
            from = "HDFC Bank InstaAlerts <alerts@hdfcbank.bank.in>",
            subject = "You have done a UPI txn. Check details!",
            sentEpochMs = sentMs,
            textBody = """
                Dear Customer,
                Greetings from HDFC Bank!
                Rs.55.00 is debited from your account ending 6885 towards VPA
                ******9621@ybl (KIIT KAFE 9 A) on 08-12-26.
                UPI transaction reference no.: 634279779388.
                Warm regards,
                HDFC Bank
            """.trimIndent()
        )

        val result = parser.parse(email)
        assertTrue(result is ParsedEmailResult.TransactionOnly)
        val tx = (result as ParsedEmailResult.TransactionOnly).transaction

        assertEquals(5500L, tx.originalAmountPaise)
        assertEquals("6885", tx.accountLast4)
        assertEquals("******9621@ybl", tx.vpa)
        assertEquals("KIIT KAFE 9 A", tx.merchantName)
        assertEquals("634279779388", tx.referenceNo)
        assertEquals(sentMs, tx.timestampEpochMs)
    }

    @Test
    fun `parses upi_debit_example3 message 1 individually`() {
        val sentMs = istEpochMs("2026-12-04T14:38:00+05:30")
        val email = RawEmailMessage(
            messageId = "<upi-debit-3a@hdfcbank.bank.in>",
            imapUid = 103L,
            from = "HDFC Bank InstaAlerts <alerts@hdfcbank.bank.in>",
            subject = "You have done a UPI txn. Check details!",
            sentEpochMs = sentMs,
            textBody = """
                Dear Customer,
                Greetings from HDFC Bank!
                Rs.61.00 is debited from your account ending 6885 towards VPA
                *********************7910@unitype (AJAY KUMAR SETHI) on 04-12-26.
                UPI transaction reference no.: 670447793883.
                Warm regards,
                HDFC Bank
            """.trimIndent()
        )

        val result = parser.parse(email)
        assertTrue(result is ParsedEmailResult.TransactionOnly)
        val tx = (result as ParsedEmailResult.TransactionOnly).transaction

        assertEquals(6100L, tx.originalAmountPaise)
        assertEquals("6885", tx.accountLast4)
        assertEquals("*********************7910@unitype", tx.vpa)
        assertEquals("AJAY KUMAR SETHI", tx.merchantName)
        assertEquals("670447793883", tx.referenceNo)
        assertEquals(sentMs, tx.timestampEpochMs)
    }

    @Test
    fun `parses upi_debit_example3 message 2 individually`() {
        val sentMs = istEpochMs("2026-12-04T14:56:00+05:30")
        val email = RawEmailMessage(
            messageId = "<upi-debit-3b@hdfcbank.bank.in>",
            imapUid = 104L,
            from = "HDFC Bank InstaAlerts <alerts@hdfcbank.bank.in>",
            subject = "You have done a UPI txn. Check details!",
            sentEpochMs = sentMs,
            textBody = """
                Dear Customer,
                Greetings from HDFC Bank!
                Rs.140.00 is debited from your account ending 6885 towards VPA
                *********************2378@fbpe (M S TASTY RESTAURANT) on 04-12-26.
                UPI transaction reference no.: 633810101553.
                Warm regards,
                HDFC Bank
            """.trimIndent()
        )

        val result = parser.parse(email)
        assertTrue(result is ParsedEmailResult.TransactionOnly)
        val tx = (result as ParsedEmailResult.TransactionOnly).transaction

        assertEquals(14000L, tx.originalAmountPaise)
        assertEquals("6885", tx.accountLast4)
        assertEquals("*********************2378@fbpe", tx.vpa)
        assertEquals("M S TASTY RESTAURANT", tx.merchantName)
        assertEquals("633810101553", tx.referenceNo)
        assertEquals(sentMs, tx.timestampEpochMs)
    }

    @Test
    fun `parses card_debit fixture with exact body timestamp in IST`() {
        val emailHeaderMs = istEpochMs("2026-11-25T00:58:00+05:30")
        val expectedBodyMs = istEpochMs("2026-11-25T00:32:53+05:30")
        val email = RawEmailMessage(
            messageId = "<card-debit-1@hdfcbank.bank.in>",
            imapUid = 105L,
            from = "HDFC Bank InstaAlerts <alerts@hdfcbank.bank.in>",
            subject = "Rs.92.13 debited via Debit Card **4794",
            sentEpochMs = emailHeaderMs,
            textBody = """
                Dear Customer,
                Greetings from HDFC Bank!
                Rs.92.13 is debited from your HDFC Bank Debit Card ending 4794 at
                DISCORD* TEMPORARYAUTH on 25 Nov, 2026 at 00:32:53.
                For more details on this transaction, please log in to NetBanking -> Accounts.
                Warm regards,
                HDFC Bank
            """.trimIndent()
        )

        val result = parser.parse(email)
        assertTrue(result is ParsedEmailResult.TransactionOnly)
        val tx = (result as ParsedEmailResult.TransactionOnly).transaction

        assertEquals(TransactionDirection.DEBIT, tx.direction)
        assertEquals(PaymentMethod.DEBIT_CARD, tx.paymentMethod)
        assertEquals(9213L, tx.originalAmountPaise)
        assertEquals("4794", tx.cardLast4)
        assertEquals("DISCORD* TEMPORARYAUTH", tx.merchantName)
        assertEquals(Category.UNCATEGORIZED, tx.category)
        assertEquals(expectedBodyMs, tx.timestampEpochMs)
    }

    @Test
    fun `parses deposit fixture as CREDIT transaction AND BalanceSnapshot`() {
        val sentMs = istEpochMs("2026-12-01T22:03:00+05:30")
        val email = RawEmailMessage(
            messageId = "<deposit-1@hdfcbank.bank.in>",
            imapUid = 106L,
            from = "HDFC Bank InstaAlerts <alerts@hdfcbank.bank.in>",
            subject = "New Deposit Alert: Check your A/c balance now!",
            sentEpochMs = sentMs,
            textBody = """
                Dear Customer,

                You have received a credit in your HDFC Bank account.

                Details of the transaction:
                Amount received: INR 10,000.00
                Account: XX6885
                Date: 01-DEC-2026
                Reference Details: NEFT Cr-CNRB0000500-SAROJ KHAN-MD SAMAR
                KHAN-CNRBH00179597291

                Available Balance: INR 10,206.02

                For real-time account balance, please call 1800 270 3333.
                Thank you for banking with HDFC Bank.
                Warm Regards,
                HDFC Bank
            """.trimIndent()
        )

        val result = parser.parse(email)
        assertTrue(result is ParsedEmailResult.TransactionAndSnapshot)
        val combined = result as ParsedEmailResult.TransactionAndSnapshot

        val tx = combined.transaction
        assertEquals(TransactionDirection.CREDIT, tx.direction)
        assertEquals(PaymentMethod.BANK_TRANSFER, tx.paymentMethod)
        assertEquals(1000000L, tx.originalAmountPaise)
        assertEquals("6885", tx.accountLast4)
        assertEquals("SAROJ KHAN", tx.merchantName)
        assertEquals("CNRBH00179597291", tx.referenceNo)
        assertEquals(Category.INCOME, tx.category)
        assertEquals(sentMs, tx.timestampEpochMs)

        val snapshot = combined.snapshot
        assertEquals("<deposit-1@hdfcbank.bank.in>", snapshot.emailMessageId)
        assertEquals("6885", snapshot.accountLast4)
        assertEquals(1020602L, snapshot.amountPaise)
        assertEquals(SnapshotSource.DEPOSIT_ALERT, snapshot.sourceType)
        assertEquals(sentMs, snapshot.asOfTimestampEpochMs)
        assertEquals(sentMs, snapshot.receivedTimestampEpochMs)
    }

    @Test
    fun `parses weekly_balance_update fixture as SnapshotOnly with zero transactions`() {
        val receivedMs = istEpochMs("2026-12-08T08:37:00+05:30")
        val expectedAsOfMs = istEpochMs("2026-12-07T23:59:59+05:30")
        val email = RawEmailMessage(
            messageId = "<weekly-bal-1@hdfcbank.bank.in>",
            imapUid = 107L,
            from = "HDFC Bank InstaAlerts <alerts@hdfcbank.bank.in>",
            subject = "View: Account update for your HDFC Bank A/c",
            sentEpochMs = receivedMs,
            textBody = """
                Dear Customer,
                Greetings from HDFC Bank!
                Available balance in your account ending XX6885 is Rs. INR 7,919.52 as on
                07-DEC-26.
                The balance in the account does not include the uncleared cheque amount, if
                any.
                For real-time balance updates, you can call us at 1800 270 3333.
                Thank you for banking with us.
                Warm Regards,
                HDFC Bank
            """.trimIndent()
        )

        val result = parser.parse(email)
        assertTrue(result is ParsedEmailResult.SnapshotOnly)
        val snapshot = (result as ParsedEmailResult.SnapshotOnly).snapshot

        assertEquals("<weekly-bal-1@hdfcbank.bank.in>", snapshot.emailMessageId)
        assertEquals("6885", snapshot.accountLast4)
        assertEquals(791952L, snapshot.amountPaise)
        assertEquals(SnapshotSource.WEEKLY_BALANCE, snapshot.sourceType)
        assertEquals(expectedAsOfMs, snapshot.asOfTimestampEpochMs)
        assertEquals(receivedMs, snapshot.receivedTimestampEpochMs)
    }

    @Test
    fun `ignores unsuccessful_payment_alert_not_to_be_tracked fixture completely`() {
        val sentMs = istEpochMs("2026-12-05T14:21:00+05:30")
        val email = RawEmailMessage(
            messageId = "<unsuccessful-1@hdfcbank.bank.in>",
            imapUid = 108L,
            from = "HDFC Bank InstaAlerts <alerts@hdfcbank.bank.in>",
            subject = "Payment Unsuccessful - HDFC Bank Debit Card ending with 4794",
            sentEpochMs = sentMs,
            textBody = """
                Dear Customer,
                Greetings from HDFC Bank!
                Here is an important update for you.
                We'd like to inform you that a transaction using your HDFC Bank Debit Card
                ending with 4794 could not be completed.
                Reason
                This transaction was declined due to technical reasons.
                Please wait for a short while and try the transaction again.
            """.trimIndent()
        )

        val result = parser.parse(email)
        assertEquals(ParsedEmailResult.Ignored, result)
    }

    @Test
    fun `normalizes HTML-only email with nbsp, promo banner, and security footer via Jsoup`() {
        val sentMs = istEpochMs("2026-12-01T22:48:00+05:30")
        val email = RawEmailMessage(
            messageId = "<html-upi@hdfcbank.bank.in>",
            imapUid = 109L,
            from = "alerts@hdfcbank.bank.in",
            subject = "You have done a UPI txn. Check details!",
            sentEpochMs = sentMs,
            textBody = null,
            htmlBody = """
                <html><body>
                  <div>HDFC Bank Festive Treats Lets You Treat With All Your Heart</div>
                  <p>Dear Customer,</p>
                  <p>Rs.&nbsp;488.76 is debited from your account ending 6885 towards VPA
                  *********1.bd@axisbank (Google Play) on 01-12-26.</p>
                  <p>UPI transaction reference no.: 967763533356.</p>
                  <div>Stay safe - there is no such thing as a digital arrest.</div>
                </body></html>
            """.trimIndent()
        )

        val result = parser.parse(email)
        assertTrue(result is ParsedEmailResult.TransactionOnly)
        val tx = (result as ParsedEmailResult.TransactionOnly).transaction
        assertEquals(48876L, tx.originalAmountPaise)
        assertEquals("Google Play", tx.merchantName)
        assertEquals("967763533356", tx.referenceNo)
    }

    @Test
    fun `accepts legacy alerts@hdfcbank_net sender`() {
        val sentMs = istEpochMs("2026-12-08T13:56:00+05:30")
        val email = RawEmailMessage(
            messageId = "<legacy-sender@hdfcbank.net>",
            imapUid = 110L,
            from = "HDFC Bank InstaAlerts <alerts@hdfcbank.net>",
            subject = "You have done a UPI txn. Check details!",
            sentEpochMs = sentMs,
            textBody = "Rs.55.00 is debited from your account ending 6885 towards VPA ******9621@ybl (KIIT KAFE 9 A) on 08-12-26. UPI transaction reference no.: 634279779388."
        )

        val result = parser.parse(email)
        assertTrue(result is ParsedEmailResult.TransactionOnly)
        assertEquals(5500L, (result as ParsedEmailResult.TransactionOnly).transaction.originalAmountPaise)
    }

    @Test
    fun `ignores unrecognized sender even if body looks like a debit`() {
        val sentMs = istEpochMs("2026-12-08T13:56:00+05:30")
        val email = RawEmailMessage(
            messageId = "<unknown-sender@example.com>",
            imapUid = 111L,
            from = "promo@example.com",
            subject = "You have done a UPI txn. Check details!",
            sentEpochMs = sentMs,
            textBody = "Rs.55.00 is debited from your account ending 6885 towards VPA ******9621@ybl (KIIT KAFE 9 A) on 08-12-26. UPI transaction reference no.: 634279779388."
        )

        val result = parser.parse(email)
        assertEquals(ParsedEmailResult.Ignored, result)
    }

    @Test
    fun `falls back to htmlBody when textBody is a non-blank stub`() {
        val sentMs = istEpochMs("2026-12-01T22:48:00+05:30")
        val email = RawEmailMessage(
            messageId = "<stub-text-html@hdfcbank.bank.in>",
            imapUid = 112L,
            from = "alerts@hdfcbank.bank.in",
            subject = "You have done a UPI txn. Check details!",
            sentEpochMs = sentMs,
            textBody = "Please view this message in an HTML-compatible email client.",
            htmlBody = """
                <html><body>
                  <p>Rs.&nbsp;488.76 is debited from your account ending 6885 towards VPA
                  *********1.bd@axisbank (Google Play) on 01-12-26.</p>
                  <p>UPI transaction reference no.: 967763533356.</p>
                </body></html>
            """.trimIndent()
        )

        val result = parser.parse(email)
        assertTrue(result is ParsedEmailResult.TransactionOnly)
        val tx = (result as ParsedEmailResult.TransactionOnly).transaction
        assertEquals(48876L, tx.originalAmountPaise)
        assertEquals("Google Play", tx.merchantName)
    }

    @Test
    fun `returns Ignored instead of throwing on malformed date in HDFC alert`() {
        val sentMs = istEpochMs("2026-12-08T13:56:00+05:30")
        val email = RawEmailMessage(
            messageId = "<bad-date@hdfcbank.bank.in>",
            imapUid = 113L,
            from = "alerts@hdfcbank.bank.in",
            subject = "You have done a UPI txn. Check details!",
            sentEpochMs = sentMs,
            textBody = "Rs.55.00 is debited from your account ending 6885 towards VPA ******9621@ybl (KIIT KAFE 9 A) on 99-99-99. UPI transaction reference no.: 634279779388."
        )

        val result = parser.parse(email)
        assertEquals(ParsedEmailResult.Ignored, result)
    }
}
