package com.example.domain.model

data class PostalRecord(
    val id: Long = 0L,
    val listId: Long = 1L,
    val villageName: String,
    val deliveryPostOffice: String,
    val accountOffice: String,
    val district: String,
    val pinCode: String,
    val updatedAt: Long = System.currentTimeMillis()
)
