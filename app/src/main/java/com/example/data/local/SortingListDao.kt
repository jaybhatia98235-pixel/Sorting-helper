package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SortingListDao {

    @Query(
        """
        SELECT l.id, l.name, l.createdAt, l.updatedAt, COUNT(r.id) AS recordCount
        FROM sorting_lists l
        LEFT JOIN postal_records r ON r.listId = l.id
        GROUP BY l.id
        ORDER BY l.updatedAt DESC, l.id DESC
        """
    )
    fun observeListsWithCounts(): Flow<List<SortingListWithCount>>

    @Query(
        """
        SELECT l.id, l.name, l.createdAt, l.updatedAt, COUNT(r.id) AS recordCount
        FROM sorting_lists l
        LEFT JOIN postal_records r ON r.listId = l.id
        GROUP BY l.id
        ORDER BY l.updatedAt DESC, l.id DESC
        """
    )
    suspend fun getAllListsWithCounts(): List<SortingListWithCount>

    @Query(
        """
        SELECT l.id, l.name, l.createdAt, l.updatedAt, COUNT(r.id) AS recordCount
        FROM sorting_lists l
        LEFT JOIN postal_records r ON r.listId = l.id
        WHERE l.id = :listId
        GROUP BY l.id
        LIMIT 1
        """
    )
    suspend fun getListWithCountById(listId: Long): SortingListWithCount?

    @Query("SELECT * FROM sorting_lists WHERE LOWER(TRIM(name)) = LOWER(TRIM(:name)) LIMIT 1")
    suspend fun findByNameIgnoreCase(name: String): SortingListEntity?

    @Query("SELECT * FROM sorting_lists ORDER BY id ASC LIMIT 1")
    suspend fun getFirstList(): SortingListEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: SortingListEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: SortingListEntity): Long

    @Query("UPDATE sorting_lists SET name = :newName, updatedAt = :updatedAt WHERE id = :listId")
    suspend fun rename(listId: Long, newName: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE sorting_lists SET updatedAt = :updatedAt WHERE id = :listId")
    suspend fun touchUpdatedAt(listId: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM sorting_lists WHERE id = :listId")
    suspend fun deleteById(listId: Long)

    @Query("DELETE FROM sorting_lists")
    suspend fun deleteAll()
}
