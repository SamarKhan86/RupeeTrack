package com.rupeetrack.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        TransactionEntity::class,
        MerchantRuleEntity::class,
        BalanceSnapshotEntity::class,
        SyncStateEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class RupeeTrackDatabase : RoomDatabase() {

    abstract fun transactionDao(): TransactionDao
    abstract fun merchantRuleDao(): MerchantRuleDao
    abstract fun balanceSnapshotDao(): BalanceSnapshotDao
    abstract fun syncStateDao(): SyncStateDao

    companion object {
        const val DATABASE_NAME = "rupeetrack.db"

        fun build(context: Context): RupeeTrackDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                RupeeTrackDatabase::class.java,
                DATABASE_NAME
            ).build()
    }
}
