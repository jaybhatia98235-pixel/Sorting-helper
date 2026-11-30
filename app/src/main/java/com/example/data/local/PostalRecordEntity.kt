package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.PostalRecord
import com.example.domain.normalizer.DedupKey
import com.example.domain.normalizer.PostalNormalizer

@Entity(
    tableName = "postal_records",
    foreignKeys = [
        ForeignKey(
            entity = SortingListEntity::class,
            parentColumns = ["id"],
            childColumns = ["listId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["listId"]),
        Index(value = ["villageNorm"]),
        Index(value = ["deliveryPoNorm"]),
        Index(value = ["accountOfficeNorm"]),
        Index(value = ["pinCodeNorm"]),
        Index(
            value = ["listId", "villageNorm", "deliveryPoNorm", "accountOfficeNorm", "districtNorm", "pinCodeNorm"],
            unique = true
        )
    ]
)
data class PostalRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val listId: Long = 1L,
    val villageName: String,
    val deliveryPostOffice: String,
    val accountOffice: String,
    val district: String,
    val pinCode: String,
    val villageNorm: String,
    val deliveryPoNorm: String,
    val accountOfficeNorm: String,
    val districtNorm: String,
    val pinCodeNorm: String,
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun toDomain(): PostalRecord = PostalRecord(
        id = id,
        listId = listId,
        villageName = villageName,
        deliveryPostOffice = deliveryPostOffice,
        accountOffice = accountOffice,
        district = district,
        pinCode = pinCode,
        updatedAt = updatedAt
    )

    fun toDedupKey(): DedupKey = DedupKey(
        villageNorm = villageNorm,
        deliveryPoNorm = deliveryPoNorm,
        accountOfficeNorm = accountOfficeNorm,
        districtNorm = districtNorm,
        pinCodeNorm = pinCodeNorm
    )

    companion object {
        fun fromDomain(record: PostalRecord, listIdOverride: Long = record.listId): PostalRecordEntity {
            val clean = PostalNormalizer.normalizeRecord(record)
            return PostalRecordEntity(
                id = clean.id,
                listId = listIdOverride,
                villageName = clean.villageName,
                deliveryPostOffice = clean.deliveryPostOffice,
                accountOffice = clean.accountOffice,
                district = clean.district,
                pinCode = clean.pinCode,
                villageNorm = PostalNormalizer.normalizeKey(clean.villageName),
                deliveryPoNorm = PostalNormalizer.normalizeKey(clean.deliveryPostOffice),
                accountOfficeNorm = PostalNormalizer.normalizeKey(clean.accountOffice),
                districtNorm = PostalNormalizer.normalizeKey(clean.district),
                pinCodeNorm = PostalNormalizer.normalizeKey(clean.pinCode),
                updatedAt = clean.updatedAt
            )
        }
    }
}
