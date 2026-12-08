package com.rupeetrack.app.data.local

import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.ParsedBalanceSnapshot
import com.rupeetrack.app.domain.model.ParsedTransaction
import com.rupeetrack.app.domain.model.PaymentMethod
import com.rupeetrack.app.domain.model.SnapshotSource
import com.rupeetrack.app.domain.model.TransactionDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalSchemaTest {

    private val converters = Converters()

    @Test
    fun `converters round-trip all TransactionDirection values`() {
        TransactionDirection.entries.forEach { direction ->
            val encoded = converters.fromTransactionDirection(direction)
            assertEquals(direction, converters.toTransactionDirection(encoded))
        }
    }

    @Test
    fun `converters round-trip all PaymentMethod values`() {
        PaymentMethod.entries.forEach { method ->
            val encoded = converters.fromPaymentMethod(method)
            assertEquals(method, converters.toPaymentMethod(encoded))
        }
    }

    @Test
    fun `converters round-trip all 15 Category values`() {
        assertEquals(15, Category.entries.size)
        Category.entries.forEach { category ->
            val encoded = converters.fromCategory(category)
            assertEquals(category, converters.toCategory(encoded))
        }
    }

    @Test
    fun `converters round-trip all SnapshotSource values`() {
        SnapshotSource.entries.forEach { source ->
            val encoded = converters.fromSnapshotSource(source)
            assertEquals(source, converters.toSnapshotSource(encoded))
        }
    }

    @Test
    fun `TransactionEntity fromParsed preserves originalAmountPaise and defaults edit flags`() {
        val parsed = ParsedTransaction(
            emailMessageId = "<tx-1@hdfcbank.bank.in>",
            imapUid = 42L,
            referenceNo = "967763533356",
            direction = TransactionDirection.DEBIT,
            paymentMethod = PaymentMethod.UPI,
            accountLast4 = "6885",
            cardLast4 = null,
            vpa = "*********1.bd@axisbank",
            merchantName = "Google Play",
            originalAmountPaise = 48876L,
            category = Category.UNCATEGORIZED,
            timestampEpochMs = 1796145480000L
        )

        val entity = TransactionEntity.fromParsed(parsed)

        assertEquals(0L, entity.id)
        assertEquals("<tx-1@hdfcbank.bank.in>", entity.emailMessageId)
        assertEquals(42L, entity.imapUid)
        assertEquals("967763533356", entity.referenceNo)
        assertEquals(TransactionDirection.DEBIT, entity.direction)
        assertEquals(PaymentMethod.UPI, entity.paymentMethod)
        assertEquals("6885", entity.accountLast4)
        assertNull(entity.cardLast4)
        assertEquals("*********1.bd@axisbank", entity.vpa)
        assertEquals("Google Play", entity.merchantName)
        assertEquals(48876L, entity.originalAmountPaise)
        assertEquals(48876L, entity.effectiveAmountPaise)
        assertFalse(entity.isAmountEdited)
        assertEquals(Category.UNCATEGORIZED, entity.category)
        assertFalse(entity.isCategoryManuallySet)
        assertFalse(entity.isExcludedFromSpend)
        assertNull(entity.note)
        assertNull(entity.tagsCsv)
        assertEquals(1796145480000L, entity.timestampEpochMs)
    }

    @Test
    fun `BalanceSnapshotEntity fromParsed copies snapshot fields and reconciledDriftPaise`() {
        val parsed = ParsedBalanceSnapshot(
            emailMessageId = "<snap-1@hdfcbank.bank.in>",
            accountLast4 = "6885",
            amountPaise = 791952L,
            sourceType = SnapshotSource.WEEKLY_BALANCE,
            asOfTimestampEpochMs = 1796668199000L,
            receivedTimestampEpochMs = 1796699220000L
        )

        val entity = BalanceSnapshotEntity.fromParsed(parsed, reconciledDriftPaise = -1500L)

        assertEquals(0L, entity.id)
        assertEquals("<snap-1@hdfcbank.bank.in>", entity.emailMessageId)
        assertEquals("6885", entity.accountLast4)
        assertEquals(791952L, entity.amountPaise)
        assertEquals(SnapshotSource.WEEKLY_BALANCE, entity.sourceType)
        assertEquals(1796668199000L, entity.asOfTimestampEpochMs)
        assertEquals(1796699220000L, entity.receivedTimestampEpochMs)
        assertEquals(-1500L, entity.reconciledDriftPaise)
    }

    @Test
    fun `SyncStateEntity defaults id to singleton 1 and MerchantRuleEntity defaults isActive true`() {
        val syncState = SyncStateEntity()
        assertEquals(SyncStateEntity.SINGLETON_ID, syncState.id)
        assertEquals(1, syncState.id)

        val rule = MerchantRuleEntity(
            keywordsCsv = "ZOMATO, SWIGGY",
            targetCategory = Category.FOOD,
            createdAtEpochMs = 1796000000000L
        )
        assertTrue(rule.isActive)
    }
}
