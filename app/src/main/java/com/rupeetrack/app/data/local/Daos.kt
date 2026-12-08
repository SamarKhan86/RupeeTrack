package com.rupeetrack.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.PaymentMethod
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {

    @Query("SELECT * FROM transactions ORDER BY timestampEpochMs DESC, id DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY timestampEpochMs DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<TransactionEntity>>

    @Query(
        "SELECT * FROM transactions " +
            "WHERE timestampEpochMs >= :startEpochMs AND timestampEpochMs <= :endEpochMs " +
            "ORDER BY timestampEpochMs DESC, id DESC"
    )
    fun observeInRange(startEpochMs: Long, endEpochMs: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY timestampEpochMs DESC, id DESC")
    suspend fun getAll(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE timestampEpochMs > :afterEpochMs ORDER BY timestampEpochMs ASC")
    suspend fun getAfterTimestamp(afterEpochMs: Long): List<TransactionEntity>

    @Query(
        "SELECT * FROM transactions " +
            "WHERE timestampEpochMs > :afterEpochMs AND timestampEpochMs <= :upToEpochMs " +
            "ORDER BY timestampEpochMs ASC"
    )
    suspend fun getBetweenTimestamps(afterEpochMs: Long, upToEpochMs: Long): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE isCategoryManuallySet = 0 AND direction = 'DEBIT'")
    suspend fun getNonManualDebits(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE emailMessageId = :emailMessageId LIMIT 1")
    suspend fun findByEmailMessageId(emailMessageId: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE referenceNo = :referenceNo LIMIT 1")
    suspend fun findByReferenceNo(referenceNo: String): TransactionEntity?

    @Query(
        "SELECT * FROM transactions " +
            "WHERE paymentMethod = :paymentMethod " +
            "AND originalAmountPaise = :originalAmountPaise " +
            "AND timestampEpochMs = :timestampEpochMs " +
            "AND merchantName = :merchantName " +
            "LIMIT 1"
    )
    suspend fun findByFallbackKey(
        paymentMethod: PaymentMethod,
        originalAmountPaise: Long,
        timestampEpochMs: Long,
        merchantName: String
    ): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(transaction: TransactionEntity): Long

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Query("UPDATE transactions SET category = :category, customCategoryName = :customCategoryName WHERE id = :id")
    suspend fun updateCategory(id: Long, category: Category, customCategoryName: String?)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

@Dao
interface MerchantRuleDao {

    @Query("SELECT * FROM merchant_rules ORDER BY createdAtEpochMs ASC, id ASC")
    fun observeAll(): Flow<List<MerchantRuleEntity>>

    @Query("SELECT * FROM merchant_rules ORDER BY createdAtEpochMs ASC, id ASC")
    suspend fun getAll(): List<MerchantRuleEntity>

    @Query("SELECT * FROM merchant_rules WHERE isActive = 1 ORDER BY createdAtEpochMs ASC, id ASC")
    suspend fun getActive(): List<MerchantRuleEntity>

    @Query("SELECT * FROM merchant_rules WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): MerchantRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: MerchantRuleEntity): Long

    @Update
    suspend fun update(rule: MerchantRuleEntity)

    @Query("DELETE FROM merchant_rules WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM merchant_rules")
    suspend fun deleteAll()
}

@Dao
interface BalanceSnapshotDao {

    @Query("SELECT * FROM balance_snapshots ORDER BY asOfTimestampEpochMs DESC, id DESC LIMIT 1")
    fun observeLatest(): Flow<BalanceSnapshotEntity?>

    @Query("SELECT * FROM balance_snapshots ORDER BY asOfTimestampEpochMs DESC, id DESC")
    fun observeAll(): Flow<List<BalanceSnapshotEntity>>

    @Query("SELECT * FROM balance_snapshots ORDER BY asOfTimestampEpochMs DESC, id DESC LIMIT 1")
    suspend fun getLatest(): BalanceSnapshotEntity?

    @Query(
        "SELECT * FROM balance_snapshots " +
            "WHERE asOfTimestampEpochMs < :asOfEpochMs " +
            "ORDER BY asOfTimestampEpochMs DESC, id DESC LIMIT 1"
    )
    suspend fun getLatestBefore(asOfEpochMs: Long): BalanceSnapshotEntity?

    @Query("SELECT * FROM balance_snapshots WHERE emailMessageId = :emailMessageId LIMIT 1")
    suspend fun findByEmailMessageId(emailMessageId: String): BalanceSnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(snapshot: BalanceSnapshotEntity): Long

    @Query("DELETE FROM balance_snapshots")
    suspend fun deleteAll()
}

@Dao
interface SyncStateDao {

    @Query("SELECT * FROM sync_state WHERE id = 1 LIMIT 1")
    fun observe(): Flow<SyncStateEntity?>

    @Query("SELECT * FROM sync_state WHERE id = 1 LIMIT 1")
    suspend fun get(): SyncStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: SyncStateEntity)

    @Query("DELETE FROM sync_state")
    suspend fun deleteAll()
}
