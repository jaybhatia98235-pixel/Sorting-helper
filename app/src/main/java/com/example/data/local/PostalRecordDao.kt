package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class DedupKeyTuple(
    val villageNorm: String,
    val deliveryPoNorm: String,
    val accountOfficeNorm: String,
    val districtNorm: String,
    val pinCodeNorm: String
)

@Dao
interface PostalRecordDao {

    @Query("SELECT COUNT(*) FROM postal_records")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM postal_records")
    suspend fun getCount(): Int

    @Query("SELECT * FROM postal_records ORDER BY villageNorm ASC, pinCodeNorm ASC")
    fun observeAllRecords(): Flow<List<PostalRecordEntity>>

    @Query("SELECT * FROM postal_records ORDER BY villageNorm ASC, pinCodeNorm ASC")
    suspend fun getAllRecordsList(): List<PostalRecordEntity>

    @Query("SELECT * FROM postal_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): PostalRecordEntity?

    @Query("SELECT villageNorm, deliveryPoNorm, accountOfficeNorm, districtNorm, pinCodeNorm FROM postal_records")
    suspend fun getAllDedupTuples(): List<DedupKeyTuple>

    /**
     * Searches ONLY Village Name, Delivery Post Office, Account Office, and PIN Code.
     * District is explicitly excluded from searchable columns.
     */
    @Query(
        """
        SELECT * FROM postal_records
        WHERE villageNorm = :exact
           OR deliveryPoNorm = :exact
           OR accountOfficeNorm = :exact
           OR pinCodeNorm = :exact
           OR villageNorm LIKE :likePattern ESCAPE '\'
           OR deliveryPoNorm LIKE :likePattern ESCAPE '\'
           OR accountOfficeNorm LIKE :likePattern ESCAPE '\'
           OR pinCodeNorm LIKE :likePattern ESCAPE '\'
        LIMIT :limit
        """
    )
    suspend fun searchExactAndPartial(
        exact: String,
        likePattern: String,
        limit: Int = 300
    ): List<PostalRecordEntity>

    /**
     * Indexed candidate retrieval for fuzzy matching across the 4 searchable fields ONLY.
     * Uses prefix/suffix/infix SQL LIKE hints so we never load the entire DB for large datasets.
     */
    @Query(
        """
        SELECT * FROM postal_records
        WHERE villageNorm LIKE :hintA ESCAPE '\'
           OR deliveryPoNorm LIKE :hintA ESCAPE '\'
           OR accountOfficeNorm LIKE :hintA ESCAPE '\'
           OR pinCodeNorm LIKE :hintA ESCAPE '\'
           OR villageNorm LIKE :hintB ESCAPE '\'
           OR deliveryPoNorm LIKE :hintB ESCAPE '\'
           OR accountOfficeNorm LIKE :hintB ESCAPE '\'
           OR pinCodeNorm LIKE :hintB ESCAPE '\'
           OR villageNorm LIKE :hintC ESCAPE '\'
           OR deliveryPoNorm LIKE :hintC ESCAPE '\'
           OR accountOfficeNorm LIKE :hintC ESCAPE '\'
           OR pinCodeNorm LIKE :hintC ESCAPE '\'
        LIMIT :limit
        """
    )
    suspend fun searchFuzzyCandidates(
        hintA: String,
        hintB: String,
        hintC: String,
        limit: Int = 450
    ): List<PostalRecordEntity>

    /**
     * Bounded fallback scan for small-to-medium tables or 1st-letter typos when hints yield few rows.
     */
    @Query("SELECT * FROM postal_records LIMIT :limit")
    suspend fun getBoundedSample(limit: Int = 2000): List<PostalRecordEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(record: PostalRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(records: List<PostalRecordEntity>): List<Long>

    @Update
    suspend fun update(record: PostalRecordEntity)

    @Query("DELETE FROM postal_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM postal_records")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAllRecords(records: List<PostalRecordEntity>): Int {
        deleteAll()
        if (records.isEmpty()) return 0
        val results = insertAllIgnore(records)
        return results.count { it > 0L }
    }
}
