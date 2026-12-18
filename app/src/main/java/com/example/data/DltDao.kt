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

    @Query("DELETE FROM blocks")
    suspend fun clearBlocks()

    @Query("DELETE FROM records")
    suspend fun clearRecords()

    @Query("DELETE FROM validators")
    suspend fun clearValidators()
}
