package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface DltDao {

    @Query("SELECT * FROM validators ORDER BY id ASC")
    fun observeValidators(): Flow<List<ValidatorEntity>>

    @Query("SELECT * FROM validators ORDER BY id ASC")
    suspend fun getValidatorsOnce(): List<ValidatorEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertValidators(validators: List<ValidatorEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertValidator(validator: ValidatorEntity)

    @Query("DELETE FROM validators WHERE id IN (:ids)")
    suspend fun deleteValidatorsByIds(ids: List<String>)

    @Query("SELECT * FROM blocks ORDER BY `index` DESC")
    fun observeBlocks(): Flow<List<BlockEntity>>

    @Query("SELECT * FROM blocks ORDER BY `index` ASC")
    suspend fun getBlocksAscOnce(): List<BlockEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBlock(block: BlockEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBlocks(blocks: List<BlockEntity>)

    @Query("SELECT * FROM records ORDER BY timestampMillis DESC")
    fun observeAllRecords(): Flow<List<RecordEntity>>

    @Query("SELECT * FROM records ORDER BY timestampMillis ASC")
    suspend fun getAllRecordsOnce(): List<RecordEntity>

    @Query("SELECT * FROM records WHERE blockIndex = -1 ORDER BY timestampMillis ASC")
    suspend fun getPendingRecordsOnce(): List<RecordEntity>

    @Query("SELECT * FROM records WHERE id = :id LIMIT 1")
    suspend fun getRecordById(id: String): RecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecord(record: RecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecords(records: List<RecordEntity>)

    @Transaction
    suspend fun insertBlockWithRecords(block: BlockEntity, records: List<RecordEntity>) {
        insertBlock(block)
        if (records.isNotEmpty()) {
            insertRecords(records)
        }
    }

    @Query("DELETE FROM records WHERE recordType = 'ESCROW_TRACKING' AND blockIndex = -1 AND payload LIKE :escrowPattern")
    suspend fun deletePendingEscrowTrackingRecords(escrowPattern: String): Int

    @Query("SELECT * FROM records WHERE recordType = 'ESCROW_TRACKING' AND payload LIKE :escrowPattern")
    suspend fun getEscrowTrackingRecordsForEscrow(escrowPattern: String): List<RecordEntity>

    @Query("SELECT * FROM marketplace_items ORDER BY createdAtMillis DESC")
    fun observeMarketplaceItems(): Flow<List<MarketplaceItemEntity>>

    @Query("SELECT * FROM marketplace_items ORDER BY createdAtMillis DESC")
    suspend fun getMarketplaceItemsOnce(): List<MarketplaceItemEntity>

    @Query("SELECT * FROM marketplace_items WHERE id = :id LIMIT 1")
    suspend fun getMarketplaceItemById(id: String): MarketplaceItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMarketplaceItem(item: MarketplaceItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMarketplaceItems(items: List<MarketplaceItemEntity>)

    @Query("DELETE FROM marketplace_items WHERE id = :id")
    suspend fun deleteMarketplaceItemById(id: String)

    @Query("DELETE FROM marketplace_items WHERE id IN ('mkt_prod_tv', 'mkt_prod_games', 'mkt_prod_book') AND status = 'AVAILABLE'")
    suspend fun deleteSeededMarketplaceItems()

    @Query("SELECT * FROM escrow_transactions ORDER BY updatedAtMillis DESC")
    fun observeEscrows(): Flow<List<EscrowEntity>>

    @Query("SELECT * FROM escrow_transactions ORDER BY updatedAtMillis DESC")
    suspend fun getEscrowsOnce(): List<EscrowEntity>

    @Query("SELECT * FROM escrow_transactions WHERE id = :id LIMIT 1")
    suspend fun getEscrowById(id: String): EscrowEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEscrow(escrow: EscrowEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEscrows(escrows: List<EscrowEntity>)

    @Query("SELECT * FROM dtra_nfts ORDER BY serialNumber DESC")
    fun observeNfts(): Flow<List<NftEntity>>

    @Query("SELECT * FROM dtra_nfts ORDER BY serialNumber DESC")
    suspend fun getNftsOnce(): List<NftEntity>

    @Query("SELECT * FROM dtra_nfts WHERE tokenId = :tokenId LIMIT 1")
    suspend fun getNftById(tokenId: String): NftEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNft(nft: NftEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNfts(nfts: List<NftEntity>)

    @Query("DELETE FROM dtra_nfts WHERE tokenId IN ('DTRA-PROD-0001', 'DTRA-PROD-0002', 'DTRA-PROD-0003') AND tokenId NOT IN (SELECT nftTokenId FROM escrow_transactions) AND tokenId NOT IN (SELECT nftTokenId FROM marketplace_items)")
    suspend fun deleteSeededProductNfts()

    @Query("SELECT * FROM p2p_peers ORDER BY lastSeenMillis DESC")
    fun observeP2pPeers(): Flow<List<P2pPeerEntity>>

    @Query("SELECT * FROM p2p_peers ORDER BY lastSeenMillis DESC")
    suspend fun getP2pPeersOnce(): List<P2pPeerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertP2pPeer(peer: P2pPeerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertP2pPeers(peers: List<P2pPeerEntity>)

    @Query("DELETE FROM blocks")
    suspend fun clearBlocks()

    @Query("DELETE FROM records")
    suspend fun clearRecords()

    @Query("DELETE FROM validators")
    suspend fun clearValidators()

    @Query("DELETE FROM marketplace_items")
    suspend fun clearMarketplaceItems()

    @Query("DELETE FROM escrow_transactions")
    suspend fun clearEscrows()

    @Query("DELETE FROM dtra_nfts")
    suspend fun clearNfts()

    @Query("DELETE FROM p2p_peers")
    suspend fun clearP2pPeers()

    @Query("SELECT * FROM token_purchases WHERE ownerUid = :ownerUid ORDER BY verifiedAtMillis DESC")
    fun observeTokenPurchases(ownerUid: String): Flow<List<TokenPurchaseEntity>>

    @Query("SELECT * FROM token_purchases WHERE id = :id LIMIT 1")
    suspend fun getTokenPurchaseById(id: String): TokenPurchaseEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTokenPurchase(purchase: TokenPurchaseEntity)

    @Query("SELECT * FROM wallet_balances ORDER BY updatedAtMillis DESC")
    fun observeWalletBalances(): Flow<List<WalletBalanceEntity>>

    @Query("SELECT * FROM wallet_balances ORDER BY updatedAtMillis DESC")
    suspend fun getWalletBalancesOnce(): List<WalletBalanceEntity>

    @Query("SELECT * FROM wallet_balances WHERE ownerUid = :ownerUid ORDER BY symbol ASC")
    suspend fun getWalletBalancesForOwner(ownerUid: String): List<WalletBalanceEntity>

    @Query("SELECT * FROM wallet_balances WHERE LOWER(walletAddress) = LOWER(:walletAddress) ORDER BY symbol ASC")
    suspend fun getWalletBalancesByAddress(walletAddress: String): List<WalletBalanceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWalletBalances(balances: List<WalletBalanceEntity>)

    @Query("DELETE FROM wallet_balances")
    suspend fun clearWalletBalances()

    @Query("SELECT * FROM balance_ledger_entries ORDER BY timestampMillis DESC, consensusRound DESC")
    fun observeBalanceLedgerEntries(): Flow<List<BalanceLedgerEntryEntity>>

    @Query("SELECT * FROM balance_ledger_entries ORDER BY timestampMillis ASC, consensusRound ASC")
    suspend fun getBalanceLedgerEntriesOnce(): List<BalanceLedgerEntryEntity>

    @Query("SELECT * FROM balance_ledger_entries WHERE accountId = :accountId ORDER BY timestampMillis DESC, consensusRound DESC")
    suspend fun getBalanceLedgerEntriesForAccount(accountId: String): List<BalanceLedgerEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBalanceLedgerEntries(entries: List<BalanceLedgerEntryEntity>)

    @Query("DELETE FROM balance_ledger_entries")
    suspend fun clearBalanceLedgerEntries()

    @Transaction
    suspend fun replaceAllBalancesAndLedgerEntries(
        balances: List<WalletBalanceEntity>,
        entries: List<BalanceLedgerEntryEntity>
    ) {
        clearWalletBalances()
        if (balances.isNotEmpty()) {
            upsertWalletBalances(balances)
        }
        clearBalanceLedgerEntries()
        if (entries.isNotEmpty()) {
            upsertBalanceLedgerEntries(entries)
        }
    }
}
