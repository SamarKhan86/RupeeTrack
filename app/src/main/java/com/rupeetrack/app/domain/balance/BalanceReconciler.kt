package com.rupeetrack.app.domain.balance

import com.rupeetrack.app.data.local.BalanceSnapshotEntity
import com.rupeetrack.app.data.local.TransactionEntity
import com.rupeetrack.app.domain.model.TransactionDirection

data class LiveBalanceResult(
    val currentBalancePaise: Long,
    val accountLast4: String,
    val anchorSnapshot: BalanceSnapshotEntity,
    val lastUpdatedEpochMs: Long,
    val appliedTransactionCount: Int
)

/**
 * Computes live account balance from the latest authoritative [BalanceSnapshotEntity]
 * and reconciles drift when a new Deposit or Weekly Balance snapshot arrives.
 *
 * Always uses [TransactionEntity.originalAmountPaise] and includes excluded transactions,
 * because the real bank balance reflects actual bank debits/credits regardless of budget edits.
 */
class BalanceReconciler {

    fun computeLiveBalance(
        snapshots: List<BalanceSnapshotEntity>,
        transactions: List<TransactionEntity>
    ): LiveBalanceResult? {
        val latest = snapshots.maxWithOrNull(
            compareBy<BalanceSnapshotEntity> { it.asOfTimestampEpochMs }.thenBy { it.id }
        ) ?: return null

        val subsequent = transactions.filter { it.timestampEpochMs > latest.asOfTimestampEpochMs }
        val balance = applyTransactions(latest.amountPaise, subsequent)
        val lastUpdated = maxOf(
            latest.receivedTimestampEpochMs,
            latest.asOfTimestampEpochMs,
            subsequent.maxOfOrNull { it.timestampEpochMs } ?: 0L
        )

        return LiveBalanceResult(
            currentBalancePaise = balance,
            accountLast4 = latest.accountLast4,
            anchorSnapshot = latest,
            lastUpdatedEpochMs = lastUpdated,
            appliedTransactionCount = subsequent.size
        )
    }

    fun computeReconciliationDrift(
        previousSnapshot: BalanceSnapshotEntity?,
        newSnapshot: BalanceSnapshotEntity,
        interveningTransactions: List<TransactionEntity>
    ): Long? {
        if (previousSnapshot == null) return null

        val inWindow = interveningTransactions.filter {
            it.timestampEpochMs > previousSnapshot.asOfTimestampEpochMs &&
                it.timestampEpochMs <= newSnapshot.asOfTimestampEpochMs
        }
        val localComputed = applyTransactions(previousSnapshot.amountPaise, inWindow)
        return newSnapshot.amountPaise - localComputed
    }

    fun reconcileNewSnapshot(
        previousSnapshot: BalanceSnapshotEntity?,
        newSnapshot: BalanceSnapshotEntity,
        transactions: List<TransactionEntity>
    ): BalanceSnapshotEntity {
        val drift = computeReconciliationDrift(previousSnapshot, newSnapshot, transactions)
        return newSnapshot.copy(reconciledDriftPaise = drift)
    }

    private fun applyTransactions(
        startingBalancePaise: Long,
        transactions: List<TransactionEntity>
    ): Long {
        var balance = startingBalancePaise
        for (tx in transactions) {
            balance = when (tx.direction) {
                TransactionDirection.DEBIT -> balance - tx.originalAmountPaise
                TransactionDirection.CREDIT -> balance + tx.originalAmountPaise
            }
        }
        return balance
    }
}
