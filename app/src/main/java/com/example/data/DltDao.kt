package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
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

    @Query("SELECT * FROM records ORDER BY timestampMillis DESC")
    fun observeAllRecords(): Flow<List<RecordEntity>>

    @Query("SELECT * FROM records WHERE blockIndex = -1 ORDER BY timestampMillis ASC")
    suspend fun getPendingRecordsOnce(): List<RecordEntity>

    @Query("SELECT * FROM records WHERE id = :id LIMIT 1")
    suspend fun getRecordById(id: String): RecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecord(record: RecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecords(records: List<RecordEntity>)

    @Query("SELECT * FROM marketplace_items ORDER BY createdAtMillis DESC")
    fun observeMarketplaceItems(): Flow<List<MarketplaceItemEntity>>

    @Query("SELECT * FROM marketplace_items WHERE id = :id LIMIT 1")
    suspend fun getMarketplaceItemById(id: String): MarketplaceItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMarketplaceItem(item: MarketplaceItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMarketplaceItems(items: List<MarketplaceItemEntity>)

    @Query("SELECT * FROM escrow_transactions ORDER BY updatedAtMillis DESC")
    fun observeEscrows(): Flow<List<EscrowEntity>>

    @Query("SELECT * FROM escrow_transactions WHERE id = :id LIMIT 1")
    suspend fun getEscrowById(id: String): EscrowEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEscrow(escrow: EscrowEntity)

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

    @Query("SELECT * FROM token_purchases WHERE ownerUid = :ownerUid ORDER BY verifiedAtMillis DESC")
    fun observeTokenPurchases(ownerUid: String): Flow<List<TokenPurchaseEntity>>

    @Query("SELECT * FROM token_purchases WHERE id = :id LIMIT 1")
    suspend fun getTokenPurchaseById(id: String): TokenPurchaseEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTokenPurchase(purchase: TokenPurchaseEntity)
}
