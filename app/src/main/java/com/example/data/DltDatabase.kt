package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ValidatorEntity::class,
        BlockEntity::class,
        RecordEntity::class,
        MarketplaceItemEntity::class,
        EscrowEntity::class,
        NftEntity::class,
        TokenPurchaseEntity::class,
        P2pPeerEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class DltDatabase : RoomDatabase() {
    abstract fun dltDao(): DltDao

    companion object {
        @Volatile
        private var INSTANCE: DltDatabase? = null

        fun getInstance(context: Context): DltDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DltDatabase::class.java,
                    "dtra_quantum_dlt.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
