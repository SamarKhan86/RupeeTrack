package com.rupeetrack.app.domain

import com.rupeetrack.app.data.local.TransactionEntity
import com.rupeetrack.app.domain.filter.ActivityFilterCriteria
import com.rupeetrack.app.domain.filter.ActivityQuickFilter
import com.rupeetrack.app.domain.filter.TransactionFilter
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.PaymentMethod
import com.rupeetrack.app.domain.model.TransactionDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class TransactionFilterTest {

    private val ist = ZoneId.of("Asia/Kolkata")
    private val fixedNow = LocalDateTime.of(2026, 12, 8, 18, 0).atZone(ist).toInstant().toEpochMilli()

    private val sampleTransactions = listOf(
        debitTx(
            id = 1L,
            merchant = "Zomato",
            vpa = "zomato@okaxis",
            ref = "967763533356",
            amountPaise = 42_000L,
            category = Category.FOOD,
            method = PaymentMethod.UPI,
            note = "late night pizza #hostel",
            tagsCsv = "hostel",
            timestamp = epochMs(2026, 12, 8, 14, 15)
        ),
        debitTx(
            id = 2L,
            merchant = "Blinkit",
            vpa = "blinkit@ybl",
            ref = "112233445566",
            amountPaise = 125_000L,
            category = Category.GROCERIES,
            method = PaymentMethod.UPI,
            note = "weekend snacks #goa",
            tagsCsv = "goa",
            timestamp = epochMs(2026, 12, 7, 19, 30)
        ),
        debitTx(
            id = 3L,
            merchant = "Discord* TemporaryAuth",
            vpa = null,
            ref = null,
            amountPaise = 9_213L,
            category = Category.UNCATEGORIZED,
            method = PaymentMethod.DEBIT_CARD,
            note = null,
            tagsCsv = null,
            isExcluded = true,
            timestamp = epochMs(2026, 12, 4, 0, 32)
        ),
        debitTx(
            id = 4L,
            merchant = "KIIT Kafe 9 A",
            vpa = "kiitkafe@ybl",
            ref = "556677889900",
            amountPaise = 6_100L,
            category = Category.UNCATEGORIZED,
            method = PaymentMethod.UPI,
            note = "#hostel coffee",
            tagsCsv = "hostel",
            timestamp = epochMs(2026, 11, 20, 11, 0)
        ),
        creditTx(
            id = 5L,
            sender = "Saroj Khan",
            ref = "CNRBH00179597291",
            amountPaise = 1_000_000L,
            timestamp = epochMs(2026, 12, 1, 22, 3)
        )
    )

    @Test
    fun `search filters live across merchant vpa ref amount note and hash tags`() {
        // Tag search with #
        val hostel = TransactionFilter.apply(
            transactions = sampleTransactions,
            criteria = ActivityFilterCriteria(query = "#hostel"),
            zoneId = ist
        )
        assertEquals(listOf(1L, 4L), hostel.transactions.map { it.id })
        // 42,000 + 6,100 = 48,100
        assertEquals(48_100L, hostel.filteredSpendPaise)
        assertTrue(hostel.hasActiveFilter)

        // Reference number search
        val byRef = TransactionFilter.apply(
            transactions = sampleTransactions,
            criteria = ActivityFilterCriteria(query = "967763533356"),
            zoneId = ist
        )
        assertEquals(listOf(1L), byRef.transactions.map { it.id })

        // Formatted amount search
        val byAmount = TransactionFilter.apply(
            transactions = sampleTransactions,
            criteria = ActivityFilterCriteria(query = "1,250"),
            zoneId = ist
        )
        assertEquals(listOf(2L), byAmount.transactions.map { it.id })

        // VPA search
        val byVpa = TransactionFilter.apply(
            transactions = sampleTransactions,
            criteria = ActivityFilterCriteria(query = "kiitkafe@ybl"),
            zoneId = ist
        )
        assertEquals(listOf(4L), byVpa.transactions.map { it.id })

        // Note search
        val byNote = TransactionFilter.apply(
            transactions = sampleTransactions,
            criteria = ActivityFilterCriteria(query = "pizza"),
            zoneId = ist
        )
        assertEquals(listOf(1L), byNote.transactions.map { it.id })
    }

    @Test
    fun `filteredSpendPaise excludes credits and isExcludedFromSpend transactions`() {
        val result = TransactionFilter.apply(
            transactions = sampleTransactions,
            criteria = ActivityFilterCriteria(month = YearMonth.of(2026, 12)),
            zoneId = ist
        )
        // Dec has id 1 (42,000), id 2 (125,000), id 3 (excluded 9,213), id 5 (credit 1,000,000)
        assertEquals(4, result.transactions.size)
        assertEquals(167_000L, result.filteredSpendPaise)
    }

    @Test
    fun `quick filters and category filter work accurately`() {
        val uncategorized = TransactionFilter.apply(
            transactions = sampleTransactions,
            criteria = ActivityFilterCriteria(quickFilter = ActivityQuickFilter.UNCATEGORIZED),
            zoneId = ist
        )
        assertEquals(listOf(3L, 4L), uncategorized.transactions.map { it.id })

        val card = TransactionFilter.apply(
            transactions = sampleTransactions,
            criteria = ActivityFilterCriteria(quickFilter = ActivityQuickFilter.CARD),
            zoneId = ist
        )
        assertEquals(listOf(3L), card.transactions.map { it.id })

        val credits = TransactionFilter.apply(
            transactions = sampleTransactions,
            criteria = ActivityFilterCriteria(quickFilter = ActivityQuickFilter.CREDITS),
            zoneId = ist
        )
        assertEquals(listOf(5L), credits.transactions.map { it.id })
        assertEquals(0L, credits.filteredSpendPaise)

        val food = TransactionFilter.apply(
            transactions = sampleTransactions,
            criteria = ActivityFilterCriteria(category = Category.FOOD),
            zoneId = ist
        )
        assertEquals(listOf(1L), food.transactions.map { it.id })
        assertEquals(42_000L, food.filteredSpendPaise)
    }

    @Test
    fun `no active filter sets hasActiveFilter false`() {
        val result = TransactionFilter.apply(
            transactions = sampleTransactions,
            criteria = ActivityFilterCriteria(),
            zoneId = ist
        )
        assertFalse(result.hasActiveFilter)
        assertEquals(5, result.transactions.size)
    }

    @Test
    fun `groupByDate creates Today Yesterday and formatted date headers with daily spend`() {
        val groups = TransactionFilter.groupByDate(
            transactions = sampleTransactions,
            nowEpochMs = fixedNow,
            zoneId = ist
        )

        assertEquals(5, groups.size)
        assertEquals("Today", groups[0].header)
        assertEquals(42_000L, groups[0].dailySpendPaise)
        assertEquals("Yesterday", groups[1].header)
        assertEquals(125_000L, groups[1].dailySpendPaise)
        assertEquals("04 Dec 2026", groups[2].header)
        // id 3 is excluded from spend -> dailySpendPaise = 0
        assertEquals(0L, groups[2].dailySpendPaise)
        assertEquals("01 Dec 2026", groups[3].header)
        // id 5 is credit -> dailySpendPaise = 0
        assertEquals(0L, groups[3].dailySpendPaise)
        assertEquals("20 Nov 2026", groups[4].header)
        assertEquals(6_100L, groups[4].dailySpendPaise)
    }

    private fun epochMs(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(ist).toInstant().toEpochMilli()

    private fun debitTx(
        id: Long,
        merchant: String,
        vpa: String?,
        ref: String?,
        amountPaise: Long,
        category: Category,
        method: PaymentMethod,
        note: String?,
        tagsCsv: String?,
        isExcluded: Boolean = false,
        timestamp: Long
    ): TransactionEntity = TransactionEntity(
        id = id,
        emailMessageId = "<tx-$id@hdfcbank.bank.in>",
        imapUid = id,
        referenceNo = ref,
        direction = TransactionDirection.DEBIT,
        paymentMethod = method,
        accountLast4 = "6885",
        cardLast4 = if (method == PaymentMethod.DEBIT_CARD) "4794" else null,
        vpa = vpa,
        merchantName = merchant,
        originalAmountPaise = amountPaise,
        effectiveAmountPaise = amountPaise,
        category = category,
        isExcludedFromSpend = isExcluded,
        note = note,
        tagsCsv = tagsCsv,
        timestampEpochMs = timestamp
    )

    private fun creditTx(
        id: Long,
        sender: String,
        ref: String?,
        amountPaise: Long,
        timestamp: Long
    ): TransactionEntity = TransactionEntity(
        id = id,
        emailMessageId = "<tx-$id@hdfcbank.bank.in>",
        imapUid = id,
        referenceNo = ref,
        direction = TransactionDirection.CREDIT,
        paymentMethod = PaymentMethod.BANK_TRANSFER,
        accountLast4 = "6885",
        cardLast4 = null,
        vpa = null,
        merchantName = sender,
        originalAmountPaise = amountPaise,
        effectiveAmountPaise = amountPaise,
        category = Category.INCOME,
        timestampEpochMs = timestamp
    )
}
