package com.example.data

import android.content.ContentValues
import android.content.Context
import android.os.Build
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.example.crypto.DeviceAtRestVault
import com.example.crypto.ImageNftVault
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File

@Database(
    entities = [
        ValidatorEntity::class,
        BlockEntity::class,
        RecordEntity::class,
        MarketplaceItemEntity::class,
        EscrowEntity::class,
        NftEntity::class,
        TokenPurchaseEntity::class,
        P2pPeerEntity::class,
        WalletBalanceEntity::class,
        BalanceLedgerEntryEntity::class
    ],
    version = 8,
    exportSchema = false
)
abstract class DltDatabase : RoomDatabase() {
    abstract fun dltDao(): DltDao

    companion object {
        @Volatile
        private var INSTANCE: DltDatabase? = null

        @Volatile
        private var sqlCipherActive: Boolean = false

        private const val PLAIN_DB_NAME = "dtra_quantum_dlt.db"
        private const val SEALED_DB_NAME = "dtra_quantum_dlt_sealed.db"

        fun isSqlCipherActive(): Boolean = sqlCipherActive

        private fun isRobolectricRuntime(): Boolean =
            Build.FINGERPRINT.equals("robolectric", ignoreCase = true)

        private fun tryLoadSqlCipherNative(): Boolean {
            if (isRobolectricRuntime()) return false
            return runCatching {
                System.loadLibrary("sqlcipher")
                true
            }.getOrDefault(false)
        }

        private fun hasColumn(db: SupportSQLiteDatabase, table: String, column: String): Boolean {
            db.query("PRAGMA table_info(`$table`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                if (nameIdx < 0) return false
                while (cursor.moveToNext()) {
                    if (cursor.getString(nameIdx) == column) return true
                }
            }
            return false
        }

        private fun addColumnIfMissing(
            db: SupportSQLiteDatabase,
            table: String,
            column: String,
            definitionSql: String
        ) {
            if (!hasColumn(db, table, column)) {
                db.execSQL("ALTER TABLE `$table` ADD COLUMN `$column` $definitionSql")
            }
        }

        /**
         * Ensures every v7 table and column exists non-destructively without dropping user data,
         * blocks, records, escrows, NFTs, token purchases, paired P2P peers, or wallet balances.
         */
        internal fun ensureAllV6SchemaObjects(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `validators` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `name` TEXT NOT NULL,
                    `role` TEXT NOT NULL,
                    `isOnline` INTEGER NOT NULL,
                    `sigAlgorithm` TEXT NOT NULL,
                    `sigPublicKeyBase64` TEXT NOT NULL,
                    `sigPrivateKeyBase64` TEXT NOT NULL,
                    `sigFingerprint` TEXT NOT NULL,
                    `kemPublicKeyBase64` TEXT NOT NULL,
                    `kemPrivateKeyBase64` TEXT NOT NULL,
                    `kemFingerprint` TEXT NOT NULL,
                    `ownerUid` TEXT NOT NULL DEFAULT '',
                    `ownerLabel` TEXT NOT NULL DEFAULT ''
                )
                """.trimIndent()
            )
            addColumnIfMissing(db, "validators", "ownerUid", "TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "validators", "ownerLabel", "TEXT NOT NULL DEFAULT ''")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `blocks` (
                    `index` INTEGER NOT NULL PRIMARY KEY,
                    `consensusRound` INTEGER NOT NULL,
                    `previousHash` TEXT NOT NULL,
                    `otherParentHash` TEXT NOT NULL,
                    `merkleRoot` TEXT NOT NULL,
                    `blockHash` TEXT NOT NULL,
                    `proposerNodeId` TEXT NOT NULL,
                    `proposerNodeName` TEXT NOT NULL,
                    `quorumVotesJson` TEXT NOT NULL,
                    `kemEnvelopeDigest` TEXT NOT NULL,
                    `kemEncapsulationBytes` INTEGER NOT NULL,
                    `timestampMillis` INTEGER NOT NULL,
                    `consensusTimestampMillis` INTEGER NOT NULL
                )
                """.trimIndent()
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `records` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `blockIndex` INTEGER NOT NULL,
                    `recordType` TEXT NOT NULL,
                    `dataSource` TEXT NOT NULL,
                    `subject` TEXT NOT NULL,
                    `payload` TEXT NOT NULL,
                    `originalPayload` TEXT,
                    `payloadSha3` TEXT NOT NULL,
                    `rowCount` INTEGER NOT NULL,
                    `dataBytes` INTEGER NOT NULL,
                    `contributionCredits` INTEGER NOT NULL,
                    `sanitizedColumns` TEXT NOT NULL,
                    `signerNodeId` TEXT NOT NULL,
                    `signerNodeName` TEXT NOT NULL,
                    `pqcAlgorithm` TEXT NOT NULL,
                    `signatureBase64` TEXT NOT NULL,
                    `timestampMillis` INTEGER NOT NULL,
                    `merkleIndex` INTEGER NOT NULL,
                    `isPrivate` INTEGER NOT NULL DEFAULT 0,
                    `encryptedPayload` TEXT,
                    `dagRingProofJson` TEXT,
                    `keyImage` TEXT
                )
                """.trimIndent()
            )
            addColumnIfMissing(db, "records", "isPrivate", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "records", "encryptedPayload", "TEXT")
            addColumnIfMissing(db, "records", "dagRingProofJson", "TEXT")
            addColumnIfMissing(db, "records", "keyImage", "TEXT")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `marketplace_items` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `title` TEXT NOT NULL,
                    `description` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `priceMicroSafeth` INTEGER NOT NULL,
                    `sellerName` TEXT NOT NULL,
                    `sellerAddress` TEXT NOT NULL,
                    `sellerPgpKeyId` TEXT NOT NULL,
                    `nftTokenId` TEXT NOT NULL,
                    `nftImagePath` TEXT NOT NULL,
                    `nftImageSha3` TEXT NOT NULL,
                    `nftSignaturePrefix` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `copyrightNotice` TEXT NOT NULL DEFAULT '© Safeth Ministries',
                    `isAnonymous` INTEGER NOT NULL DEFAULT 0,
                    `sellerUid` TEXT NOT NULL DEFAULT '',
                    `buyerUid` TEXT NOT NULL DEFAULT ''
                )
                """.trimIndent()
            )
            addColumnIfMissing(db, "marketplace_items", "copyrightNotice", "TEXT NOT NULL DEFAULT '© Safeth Ministries'")
            addColumnIfMissing(db, "marketplace_items", "isAnonymous", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "marketplace_items", "sellerUid", "TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "marketplace_items", "buyerUid", "TEXT NOT NULL DEFAULT ''")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `escrow_transactions` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `itemId` TEXT NOT NULL,
                    `itemTitle` TEXT NOT NULL,
                    `amountMicroSafeth` INTEGER NOT NULL,
                    `buyerAddress` TEXT NOT NULL,
                    `buyerPgpKeyId` TEXT NOT NULL,
                    `buyerPgpPublicKeyBase64` TEXT NOT NULL,
                    `buyerPgpPrivateKeyBase64` TEXT NOT NULL,
                    `buyerArmoredPublicKey` TEXT NOT NULL,
                    `sellerAddress` TEXT NOT NULL,
                    `sellerPgpKeyId` TEXT NOT NULL,
                    `arbitratorNodeName` TEXT NOT NULL,
                    `htlcHashLockSha3` TEXT NOT NULL,
                    `htlcPreimage` TEXT NOT NULL,
                    `nftTokenId` TEXT NOT NULL,
                    `nftImagePath` TEXT NOT NULL,
                    `nftImageSha3` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `buyerArmoredApproval` TEXT,
                    `fundingBlockIndex` INTEGER NOT NULL,
                    `settlementBlockIndex` INTEGER,
                    `createdAtMillis` INTEGER NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL,
                    `trackingCarrier` TEXT NOT NULL DEFAULT '',
                    `trackingNumber` TEXT NOT NULL DEFAULT '',
                    `trackingStatus` TEXT NOT NULL DEFAULT 'AWAITING_SHIPMENT',
                    `deliveredAtMillis` INTEGER NOT NULL DEFAULT 0,
                    `feedbackRating` TEXT NOT NULL DEFAULT '',
                    `feedbackStars` INTEGER NOT NULL DEFAULT 0,
                    `feedbackComment` TEXT NOT NULL DEFAULT '',
                    `feedbackLeftAtMillis` INTEGER NOT NULL DEFAULT 0,
                    `buyerUid` TEXT NOT NULL DEFAULT '',
                    `sellerUid` TEXT NOT NULL DEFAULT ''
                )
                """.trimIndent()
            )
            addColumnIfMissing(db, "escrow_transactions", "trackingCarrier", "TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "escrow_transactions", "trackingNumber", "TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "escrow_transactions", "trackingStatus", "TEXT NOT NULL DEFAULT 'AWAITING_SHIPMENT'")
            addColumnIfMissing(db, "escrow_transactions", "deliveredAtMillis", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "escrow_transactions", "feedbackRating", "TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "escrow_transactions", "feedbackStars", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "escrow_transactions", "feedbackComment", "TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "escrow_transactions", "feedbackLeftAtMillis", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "escrow_transactions", "buyerUid", "TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "escrow_transactions", "sellerUid", "TEXT NOT NULL DEFAULT ''")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `dtra_nfts` (
                    `tokenId` TEXT NOT NULL PRIMARY KEY,
                    `serialNumber` INTEGER NOT NULL,
                    `dappOrigin` TEXT NOT NULL,
                    `platform` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `ownerAddress` TEXT NOT NULL,
                    `merkleRootSha3` TEXT NOT NULL,
                    `rowCount` INTEGER NOT NULL,
                    `dataBytes` INTEGER NOT NULL,
                    `pqcSignaturePrefix` TEXT NOT NULL,
                    `mintedAtMillis` INTEGER NOT NULL,
                    `isImageNft` INTEGER NOT NULL,
                    `imagePath` TEXT,
                    `imageSha3` TEXT,
                    `screenshotProtected` INTEGER NOT NULL,
                    `productCategory` TEXT NOT NULL DEFAULT 'Electronics',
                    `copyrightNotice` TEXT NOT NULL DEFAULT '© Safeth Ministries'
                )
                """.trimIndent()
            )
            addColumnIfMissing(db, "dtra_nfts", "productCategory", "TEXT NOT NULL DEFAULT 'Electronics'")
            addColumnIfMissing(db, "dtra_nfts", "copyrightNotice", "TEXT NOT NULL DEFAULT '© Safeth Ministries'")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `token_purchases` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `ownerUid` TEXT NOT NULL,
                    `orderReference` TEXT NOT NULL,
                    `targetToken` TEXT NOT NULL,
                    `paymentRail` TEXT NOT NULL,
                    `txHash` TEXT NOT NULL,
                    `recipientAddress` TEXT NOT NULL,
                    `nativeAmountPaid` TEXT NOT NULL,
                    `tokenAmountDisplay` TEXT NOT NULL,
                    `usdEstimate` REAL NOT NULL,
                    `confirmations` INTEGER NOT NULL,
                    `status` TEXT NOT NULL,
                    `explorerUrl` TEXT NOT NULL,
                    `verifiedAtMillis` INTEGER NOT NULL
                )
                """.trimIndent()
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `p2p_peers` (
                    `peerId` TEXT NOT NULL PRIMARY KEY,
                    `displayName` TEXT NOT NULL,
                    `walletAddress` TEXT NOT NULL,
                    `pgpKeyId` TEXT NOT NULL,
                    `pgpPublicKeyBase64` TEXT NOT NULL DEFAULT '',
                    `kemPublicKeyBase64` TEXT NOT NULL DEFAULT '',
                    `ringPublicKeyBase64` TEXT NOT NULL DEFAULT '',
                    `host` TEXT NOT NULL DEFAULT '',
                    `port` INTEGER NOT NULL DEFAULT 0,
                    `isOnline` INTEGER NOT NULL DEFAULT 1,
                    `lastSeenMillis` INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            addColumnIfMissing(db, "p2p_peers", "pgpPublicKeyBase64", "TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "p2p_peers", "kemPublicKeyBase64", "TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "p2p_peers", "ringPublicKeyBase64", "TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "p2p_peers", "host", "TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "p2p_peers", "port", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "p2p_peers", "isOnline", "INTEGER NOT NULL DEFAULT 1")
            addColumnIfMissing(db, "p2p_peers", "lastSeenMillis", "INTEGER NOT NULL DEFAULT 0")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `wallet_balances` (
                    `balanceKey` TEXT NOT NULL PRIMARY KEY,
                    `ownerUid` TEXT NOT NULL,
                    `walletAddress` TEXT NOT NULL,
                    `displayName` TEXT NOT NULL,
                    `symbol` TEXT NOT NULL,
                    `wholeUnits` TEXT NOT NULL,
                    `tenThousandthsUnits` TEXT NOT NULL,
                    `formattedCompact` TEXT NOT NULL,
                    `isAdminWallet` INTEGER NOT NULL,
                    `lastLedgerRound` INTEGER NOT NULL,
                    `stateRootSha3` TEXT NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `idx_wallet_balances_owner_uid` ON `wallet_balances` (`ownerUid`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `idx_wallet_balances_wallet_address` ON `wallet_balances` (`walletAddress`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `idx_wallet_balances_symbol` ON `wallet_balances` (`symbol`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `balance_ledger_entries` (
                    `entryId` TEXT NOT NULL PRIMARY KEY,
                    `recordId` TEXT NOT NULL,
                    `blockIndex` INTEGER NOT NULL,
                    `consensusRound` INTEGER NOT NULL,
                    `accountId` TEXT NOT NULL,
                    `walletAddress` TEXT NOT NULL,
                    `displayName` TEXT NOT NULL,
                    `symbol` TEXT NOT NULL,
                    `deltaTenThousandths` TEXT NOT NULL,
                    `balanceAfterTenThousandths` TEXT NOT NULL,
                    `counterpartyAddress` TEXT NOT NULL,
                    `entryType` TEXT NOT NULL,
                    `memo` TEXT NOT NULL,
                    `timestampMillis` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `idx_ledger_entries_account_id` ON `balance_ledger_entries` (`accountId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `idx_ledger_entries_wallet_address` ON `balance_ledger_entries` (`walletAddress`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `idx_ledger_entries_record_id` ON `balance_ledger_entries` (`recordId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `idx_ledger_entries_symbol` ON `balance_ledger_entries` (`symbol`)")
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) = ensureAllV6SchemaObjects(db)
        }
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) = ensureAllV6SchemaObjects(db)
        }
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) = ensureAllV6SchemaObjects(db)
        }
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) = ensureAllV6SchemaObjects(db)
        }
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) = ensureAllV6SchemaObjects(db)
        }
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) = ensureAllV6SchemaObjects(db)
        }
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) = ensureAllV6SchemaObjects(db)
        }

        val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8
        )

        @Volatile
        private var inMemoryFallbackActive: Boolean = false

        fun isInMemoryFallbackActive(): Boolean = inMemoryFallbackActive

        private fun copyAllTablesFromPlaintext(
            appCtx: Context,
            plainDbFile: File,
            destDb: SupportSQLiteDatabase
        ) {
            if (!plainDbFile.exists() || plainDbFile.length() == 0L) return
            val srcHelper = FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(appCtx)
                    .name(plainDbFile.absolutePath)
                    .callback(object : SupportSQLiteOpenHelper.Callback(8) {
                        override fun onCreate(db: SupportSQLiteDatabase) = Unit
                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                    })
                    .build()
            )
            try {
                val srcDb = srcHelper.readableDatabase
                ensureAllV6SchemaObjects(destDb)
                val tables = listOf(
                    "validators",
                    "blocks",
                    "records",
                    "marketplace_items",
                    "escrow_transactions",
                    "dtra_nfts",
                    "token_purchases",
                    "p2p_peers",
                    "wallet_balances",
                    "balance_ledger_entries"
                )
                destDb.beginTransaction()
                try {
                    for (table in tables) {
                        val hasSrcTable = srcDb.query(
                            "SELECT name FROM sqlite_master WHERE type='table' AND name=?",
                            arrayOf(table)
                        ).use { it.moveToFirst() }
                        if (!hasSrcTable) continue

                        val destCols = buildSet {
                            destDb.query("PRAGMA table_info(`$table`)").use { c ->
                                val idx = c.getColumnIndex("name")
                                while (idx >= 0 && c.moveToNext()) add(c.getString(idx))
                            }
                        }
                        srcDb.query("SELECT * FROM `$table`").use { cursor ->
                            val colNames = cursor.columnNames
                            while (cursor.moveToNext()) {
                                val values = ContentValues()
                                for (i in colNames.indices) {
                                    val name = colNames[i]
                                    if (name !in destCols) continue
                                    when (cursor.getType(i)) {
                                        android.database.Cursor.FIELD_TYPE_NULL -> values.putNull(name)
                                        android.database.Cursor.FIELD_TYPE_INTEGER -> values.put(name, cursor.getLong(i))
                                        android.database.Cursor.FIELD_TYPE_FLOAT -> values.put(name, cursor.getDouble(i))
                                        android.database.Cursor.FIELD_TYPE_BLOB -> values.put(name, cursor.getBlob(i))
                                        else -> values.put(name, cursor.getString(i))
                                    }
                                }
                                if (values.size() > 0) {
                                    destDb.insert(table, android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE, values)
                                }
                            }
                        }
                    }
                    destDb.setTransactionSuccessful()
                } finally {
                    destDb.endTransaction()
                }
            } finally {
                runCatching { srcHelper.close() }
            }
        }

        fun getInstance(context: Context): DltDatabase {
            val appCtx = context.applicationContext
            DeviceAtRestVault.init(appCtx)
            ImageNftVault.init(appCtx)
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: run {
                    val sqlCipherReady = tryLoadSqlCipherNative()
                    val plainFile = appCtx.getDatabasePath(PLAIN_DB_NAME)

                    val db = if (sqlCipherReady) {
                        runCatching {
                            val passphrase = DeviceAtRestVault.getOrCreateDatabasePassphrase(appCtx)
                            val cipherFactory = SupportOpenHelperFactory(passphrase)
                            val candidate = Room.databaseBuilder(
                                appCtx,
                                DltDatabase::class.java,
                                SEALED_DB_NAME
                            )
                                .openHelperFactory(cipherFactory)
                                .addMigrations(*ALL_MIGRATIONS)
                                .addCallback(object : Callback() {
                                    override fun onCreate(db: SupportSQLiteDatabase) {
                                        super.onCreate(db)
                                        ensureAllV6SchemaObjects(db)
                                    }

                                    override fun onOpen(db: SupportSQLiteDatabase) {
                                        super.onOpen(db)
                                        ensureAllV6SchemaObjects(db)
                                        if (plainFile.exists() && plainFile.length() > 0L) {
                                            val alreadyHasBlocks = db.query("SELECT COUNT(*) FROM `blocks`").use {
                                                it.moveToFirst() && it.getLong(0) > 0L
                                            }
                                            if (!alreadyHasBlocks) {
                                                runCatching {
                                                    copyAllTablesFromPlaintext(appCtx, plainFile, db)
                                                    val bak = File(plainFile.parentFile, "$PLAIN_DB_NAME.migrated.bak")
                                                    plainFile.renameTo(bak)
                                                }.onFailure { err ->
                                                    android.util.Log.w("DltDatabase", "Plaintext->SQLCipher copy skipped: ${err.message}")
                                                }
                                            }
                                        }
                                    }
                                })
                                .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
                                .build()
                            // Force-open SQLCipher DB inside runCatching so key/cipher mismatches cannot fail lazily later.
                            candidate.openHelper.writableDatabase
                            sqlCipherActive = true
                            inMemoryFallbackActive = false
                            candidate
                        }.onFailure { err ->
                            android.util.Log.e("DltDatabase", "SQLCipher DB open failed: ${err.message}", err)
                        }.getOrNull()
                    } else {
                        null
                    } ?: run {
                        sqlCipherActive = false
                        runCatching {
                            val candidate = Room.databaseBuilder(
                                appCtx,
                                DltDatabase::class.java,
                                PLAIN_DB_NAME
                            )
                                .addMigrations(*ALL_MIGRATIONS)
                                .addCallback(object : Callback() {
                                    override fun onCreate(db: SupportSQLiteDatabase) {
                                        super.onCreate(db)
                                        ensureAllV6SchemaObjects(db)
                                    }

                                    override fun onOpen(db: SupportSQLiteDatabase) {
                                        super.onOpen(db)
                                        ensureAllV6SchemaObjects(db)
                                    }
                                })
                                .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
                                .build()
                            candidate.openHelper.writableDatabase
                            inMemoryFallbackActive = false
                            candidate
                        }.getOrElse { err ->
                            android.util.Log.e(
                                "DltDatabase",
                                "Persistent Room DB failed to open — falling back to in-memory DB: ${err.message}",
                                err
                            )
                            inMemoryFallbackActive = true
                            Room.inMemoryDatabaseBuilder(
                                appCtx,
                                DltDatabase::class.java
                            )
                                .fallbackToDestructiveMigration()
                                .build()
                        }
                    }
                    db.also { INSTANCE = it }
                }
            }
        }
    }
}
