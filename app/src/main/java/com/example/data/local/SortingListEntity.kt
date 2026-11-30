package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.SortingList

@Entity(
    tableName = "sorting_lists",
    indices = [
        Index(value = ["name"], unique = true)
    ]
)
data class SortingListEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class SortingListWithCount(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val recordCount: Int
) {
    fun toDomain(): SortingList = SortingList(
        id = id,
        name = name,
        recordCount = recordCount,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}
