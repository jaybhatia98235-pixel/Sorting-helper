package com.example.domain.model

data class SortingList(
    val id: Long = 0L,
    val name: String,
    val recordCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
