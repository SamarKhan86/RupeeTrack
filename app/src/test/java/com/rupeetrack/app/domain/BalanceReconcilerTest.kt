package com.rupeetrack.app.domain

import com.rupeetrack.app.data.local.BalanceSnapshotEntity
import com.rupeetrack.app.data.local.TransactionEntity
import com.rupeetrack.app.domain.balance.BalanceReconciler
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.PaymentMethod
import com.rupeetrack.app.domain.model.SnapshotSource
import com.rupeetrack.app.domain.model.TransactionDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BalanceReconcilerTest {

    private val reconciler = BalanceReconciler()

    private fun snapshot(
        id: Long = 1L,
        amountPaise: Long,
        asOfEpochMs: Long,
        receivedEpochMs: Long = asOfEpochMs + 1_000L,
        sourceType: SnapshotSource = SnapshotSource.WEEKLY_BALANCE,
        accountLast4: String = "6885"
    ) = BalanceSnapshotEntity(
        id = id,
        emailMessageId = "<snap-$id@hdfcbank.bank.in>",
        accountLast4 = accountLast4,
        amountPaise = amountPaise,
        sourceType = sourceType,
        asOfTimestampEpochMs = asOfEpochMs,
        receivedTimestampEpochMs = receivedEpochMs
    )

    private fun tx(
        id: Long,
        direction: TransactionDirection,
        originalAmountPaise: Long,
        timestampEpochMs: Long,
        effectiveAmountPaise: Long = originalAmountPaise,
        isAmountEdited: Boolean = false,
        isExcludedFromSpend: Boolean = false
    ) = TransactionEntity(
        id = id,
        emailMessageId = "<tx-$id@hdfcbank.bank.in>",
        imapUid = id,
        referenceNo = "REF$id",
        direction = direction,
        paymentMethod = PaymentMethod.UPI,
        accountLast4 = "6885",
        cardLast4 = null,
        vpa = "merchant@upi",
        merchantName = "Merchant $id",
        originalAmountPaise = originalAmountPaise,
        effectiveAmountPaise = effectiveAmountPaise,
        isAmountEdited = isAmountEdited,
        category = if (direction == TransactionDirection.CREDIT) Category.INCOME else Category.UNCATEGORIZED,
        timestampEpochMs = timestampEpochMs
    )

    @Test
    fun `computeLiveBalance returns null when snapshots list is empty`() {
        val transactions = listOf(
            tx(id = 1L, direction = TransactionDirection.DEBIT, originalAmountPaise = 5000L, timestampEpochMs = 1_000L)
        )

        val result = reconciler.computeLiveBalance(emptyList(), transactions)

        assertNull(result)
    }

    @Test
    fun `computeLiveBalance subtracts debits and adds credits strictly after latest snapshot`() {
        val snap = snapshot(id = 1L, amountPaise = 1_000_000L, asOfEpochMs = 10_000L)
        val transactions = listOf(
            tx(id = 1L, direction = TransactionDirection.DEBIT, originalAmountPaise = 50_000L, timestampEpochMs = 9_000L),
            tx(id = 2L, direction = TransactionDirection.DEBIT, originalAmountPaise = 25_000L, timestampEpochMs = 10_000L),
            tx(id = 3L, direction = TransactionDirection.DEBIT, originalAmountPaise = 40_000L, timestampEpochMs = 11_000L),
            tx(id = 4L, direction = TransactionDirection.CREDIT, originalAmountPaise = 15_000L, timestampEpochMs = 12_000L)
        )

        val result = reconciler.computeLiveBalance(listOf(snap), transactions)!!

        assertEquals(975_000L, result.currentBalancePaise)
        assertEquals("6885", result.accountLast4)
        assertEquals(snap, result.anchorSnapshot)
        assertEquals(2, result.appliedTransactionCount)
        assertEquals(12_000L, result.lastUpdatedEpochMs)
    }

    @Test
    fun `computeLiveBalance uses originalAmountPaise even when amount is edited or excluded from spend`() {
        val snap = snapshot(id = 1L, amountPaise = 500_000L, asOfEpochMs = 10_000L)
        val transactions = listOf(
            // Edited spend (split bill: bank debited 20000, user edited spend to 10000) -> balance must subtract 20000
            tx(
                id = 1L,
                direction = TransactionDirection.DEBIT,
                originalAmountPaise = 20_000L,
                effectiveAmountPaise = 10_000L,
                isAmountEdited = true,
                timestampEpochMs = 11_000L
            ),
            // Excluded from spend (e.g. temporary auth or transfer) -> balance must still subtract 9_213
            tx(
                id = 2L,
                direction = TransactionDirection.DEBIT,
                originalAmountPaise = 9_213L,
                isExcludedFromSpend = true,
                timestampEpochMs = 12_000L
            )
        )

        val result = reconciler.computeLiveBalance(listOf(snap), transactions)!!

        assertEquals(470_787L, result.currentBalancePaise)
        assertEquals(2, result.appliedTransactionCount)
    }

    @Test
    fun `computeLiveBalance selects latest snapshot by asOfTimestampEpochMs and id tie-breaker`() {
        val older = snapshot(id = 10L, amountPaise = 1_000_000L, asOfEpochMs = 5_000L)
        val newerA = snapshot(id = 1L, amountPaise = 800_000L, asOfEpochMs = 10_000L)
        val newerB = snapshot(id = 2L, amountPaise = 791_952L, asOfEpochMs = 10_000L)
        val afterTx = tx(
            id = 1L,
            direction = TransactionDirection.DEBIT,
            originalAmountPaise = 5_500L,
            timestampEpochMs = 15_000L
        )

        val result = reconciler.computeLiveBalance(listOf(older, newerA, newerB), listOf(afterTx))!!

        assertEquals(newerB, result.anchorSnapshot)
        assertEquals(786_452L, result.currentBalancePaise)
    }

    @Test
    fun `computeReconciliationDrift returns null when previousSnapshot is null`() {
        val newSnap = snapshot(id = 1L, amountPaise = 791_952L, asOfEpochMs = 20_000L)

        val drift = reconciler.computeReconciliationDrift(null, newSnap, emptyList())

        assertNull(drift)
    }

    @Test
    fun `computeReconciliationDrift computes mailReported minus localComputed in intervening window`() {
        val prevSnap = snapshot(id = 1L, amountPaise = 1_020_602L, asOfEpochMs = 10_000L)
        val newSnap = snapshot(id = 2L, amountPaise = 791_952L, asOfEpochMs = 20_000L)
        val txs = listOf(
            // Before prev -> ignored
            tx(id = 1L, direction = TransactionDirection.DEBIT, originalAmountPaise = 10_000L, timestampEpochMs = 9_000L),
            // Inside window (10_000, 20_000] -> -200_000 (even though edited to 100_000)
            tx(
                id = 2L,
                direction = TransactionDirection.DEBIT,
                originalAmountPaise = 200_000L,
                effectiveAmountPaise = 100_000L,
                isAmountEdited = true,
                timestampEpochMs = 15_000L
            ),
            // Exactly at newSnap.asOf -> included
            tx(id = 3L, direction = TransactionDirection.DEBIT, originalAmountPaise = 28_000L, timestampEpochMs = 20_000L),
            // Strictly after newSnap.asOf -> ignored for drift
            tx(id = 4L, direction = TransactionDirection.DEBIT, originalAmountPaise = 5_500L, timestampEpochMs = 21_000L)
        )
        // localComputedAtSnapshot = 1_020_602 - 200_000 - 28_000 = 792_602
        // drift = 791_952 - 792_602 = -650 (e.g. missed SMS charge of Rs. 6.50)
        val drift = reconciler.computeReconciliationDrift(prevSnap, newSnap, txs)

        assertEquals(-650L, drift)
    }

    @Test
    fun `reconcileNewSnapshot attaches drift and re-anchors future live balance`() {
        val prevSnap = snapshot(id = 1L, amountPaise = 500_000L, asOfEpochMs = 10_000L)
        val rawNewSnap = snapshot(id = 2L, amountPaise = 490_000L, asOfEpochMs = 20_000L)
        val txs = listOf(
            tx(id = 1L, direction = TransactionDirection.DEBIT, originalAmountPaise = 15_000L, timestampEpochMs = 15_000L),
            tx(id = 2L, direction = TransactionDirection.DEBIT, originalAmountPaise = 5_000L, timestampEpochMs = 25_000L)
        )

        // localComputedAtSnapshot = 500_000 - 15_000 = 485_000; drift = 490_000 - 485_000 = +5_000
        val reconciled = reconciler.reconcileNewSnapshot(prevSnap, rawNewSnap, txs)
        assertEquals(5_000L, reconciled.reconciledDriftPaise)

        val liveAfter = reconciler.computeLiveBalance(listOf(prevSnap, reconciled), txs)!!
        assertEquals(reconciled, liveAfter.anchorSnapshot)
        // Re-anchored to 490_000 - 5_000 = 485_000
        assertEquals(485_000L, liveAfter.currentBalancePaise)
        assertEquals(1, liveAfter.appliedTransactionCount)
    }
}
