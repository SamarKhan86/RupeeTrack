package com.rupeetrack.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.ParsedBalanceSnapshot
import com.rupeetrack.app.domain.model.ParsedTransaction
import com.rupeetrack.app.domain.model.PaymentMethod
import com.rupeetrack.app.domain.model.SnapshotSource
import com.rupeetrack.app.domain.model.TransactionDirection

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["emailMessageId"], unique = true),
        Index(value = ["referenceNo"]),
        Index(value = ["timestampEpochMs"])
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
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
    val effectiveAmountPaise: Long = originalAmountPaise,
    val isAmountEdited: Boolean = false,
    val category: Category = Category.UNCATEGORIZED,
    val customCategoryName: String? = null,
    val isCategoryManuallySet: Boolean = false,
    val isExcludedFromSpend: Boolean = false,
    val note: String? = null,
    val tagsCsv: String? = null,
    val timestampEpochMs: Long
) {
    companion object {
        fun fromParsed(parsed: ParsedTransaction): TransactionEntity = TransactionEntity(
            emailMessageId = parsed.emailMessageId,
            imapUid = parsed.imapUid,
            referenceNo = parsed.referenceNo,
            direction = parsed.direction,
            paymentMethod = parsed.paymentMethod,
            accountLast4 = parsed.accountLast4,
            cardLast4 = parsed.cardLast4,
            vpa = parsed.vpa,
            merchantName = parsed.merchantName,
            originalAmountPaise = parsed.originalAmountPaise,
            effectiveAmountPaise = parsed.originalAmountPaise,
            category = parsed.category,
            timestampEpochMs = parsed.timestampEpochMs
        )
    }
}

@Entity(tableName = "merchant_rules")
data class MerchantRuleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val keywordsCsv: String,
    val targetCategory: Category,
    val customCategoryName: String? = null,
    val isActive: Boolean = true,
    val createdAtEpochMs: Long
)

@Entity(
    tableName = "balance_snapshots",
    indices = [
        Index(value = ["emailMessageId"], unique = true),
        Index(value = ["asOfTimestampEpochMs"])
    ]
)
data class BalanceSnapshotEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val emailMessageId: String,
    val accountLast4: String,
    val amountPaise: Long,
    val sourceType: SnapshotSource,
    val asOfTimestampEpochMs: Long,
    val receivedTimestampEpochMs: Long,
    val reconciledDriftPaise: Long? = null
) {
    companion object {
        fun fromParsed(
            parsed: ParsedBalanceSnapshot,
            reconciledDriftPaise: Long? = null
        ): BalanceSnapshotEntity = BalanceSnapshotEntity(
            emailMessageId = parsed.emailMessageId,
            accountLast4 = parsed.accountLast4,
            amountPaise = parsed.amountPaise,
            sourceType = parsed.sourceType,
            asOfTimestampEpochMs = parsed.asOfTimestampEpochMs,
            receivedTimestampEpochMs = parsed.receivedTimestampEpochMs,
            reconciledDriftPaise = reconciledDriftPaise
        )
    }
}

@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey
    val id: Int = SINGLETON_ID,
    val uidValidity: Long? = null,
    val lastSyncedUid: Long? = null,
    val lastSyncTimestampEpochMs: Long? = null,
    val lastParsedAlertTimestampEpochMs: Long? = null
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}
