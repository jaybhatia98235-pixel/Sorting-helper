package com.example.data.repository

import com.example.data.local.PostalRecordDao
import com.example.data.local.PostalRecordEntity
import com.example.domain.model.ImportedRecordDraft
import com.example.domain.model.MergeSaveSummary
import com.example.domain.model.PostalRecord
import com.example.domain.model.SearchQuerySummary
import com.example.domain.normalizer.DedupKey
import com.example.domain.normalizer.PostalNormalizer
import com.example.domain.search.UniversalSearchEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class PostalRepository(
    private val dao: PostalRecordDao,
    private val searchEngine: UniversalSearchEngine
) {

    val recordCount: Flow<Int> = dao.observeCount()

    val allRecords: Flow<List<PostalRecord>> = dao.observeAllRecords()
        .map { entities -> entities.map { it.toDomain() } }

    suspend fun search(query: String): SearchQuerySummary {
        return searchEngine.search(query)
    }

    suspend fun getAllRecordsSnapshot(): List<PostalRecord> = withContext(Dispatchers.IO) {
        dao.getAllRecordsList().map { it.toDomain() }
    }

    suspend fun getRecordById(id: Long): PostalRecord? = withContext(Dispatchers.IO) {
        dao.getById(id)?.toDomain()
    }

    suspend fun getExistingDedupKeys(): Set<DedupKey> = withContext(Dispatchers.IO) {
        dao.getAllDedupTuples().mapTo(HashSet()) { tuple ->
            DedupKey(
                villageNorm = tuple.villageNorm,
                deliveryPoNorm = tuple.deliveryPoNorm,
                accountOfficeNorm = tuple.accountOfficeNorm,
                districtNorm = tuple.districtNorm,
                pinCodeNorm = tuple.pinCodeNorm
            )
        }
    }

    suspend fun upsertRecord(record: PostalRecord): Result<Long> = withContext(Dispatchers.IO) {
        val clean = PostalNormalizer.normalizeRecord(record)
        val entity = PostalRecordEntity.fromDomain(clean)
        if (clean.id > 0L) {
            // Check if updating to an already existing duplicate row
            val existingKeys = dao.getAllRecordsList()
                .filter { it.id != clean.id }
                .map { it.toDedupKey() }
                .toHashSet()
            if (entity.toDedupKey() in existingKeys) {
                return@withContext Result.failure(
                    IllegalStateException("An identical record already exists in the database.")
                )
            }
            dao.update(entity)
            Result.success(clean.id)
        } else {
            val insertedId = dao.insertIgnore(entity)
            if (insertedId <= 0L) {
                Result.failure(IllegalStateException("An identical record already exists in the database."))
            } else {
                Result.success(insertedId)
            }
        }
    }

    suspend fun deleteRecord(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteById(id)
    }

    suspend fun replaceWithDrafts(drafts: List<ImportedRecordDraft>): Int = withContext(Dispatchers.IO) {
        val entities = draftsToUniqueEntities(drafts)
        dao.replaceAllRecords(entities)
    }

    suspend fun replaceWithRecords(records: List<PostalRecord>): Int = withContext(Dispatchers.IO) {
        val entities = recordsToUniqueEntities(records)
        dao.replaceAllRecords(entities)
    }

    suspend fun mergeDrafts(drafts: List<ImportedRecordDraft>): MergeSaveSummary = withContext(Dispatchers.IO) {
        val records = drafts.map {
            PostalRecord(
                villageName = it.villageName,
                deliveryPostOffice = it.deliveryPostOffice,
                accountOffice = it.accountOffice,
                district = it.district,
                pinCode = it.pinCode
            )
        }
        mergeRecords(records)
    }

    suspend fun mergeRecords(records: List<PostalRecord>): MergeSaveSummary = withContext(Dispatchers.IO) {
        val existingKeys = getExistingDedupKeys().toMutableSet()
        val toInsert = mutableListOf<PostalRecordEntity>()
        var skippedDuplicates = 0

        for (raw in records) {
            val entity = PostalRecordEntity.fromDomain(raw)
            val key = entity.toDedupKey()
            if (key in existingKeys) {
                skippedDuplicates++
            } else {
                existingKeys.add(key)
                toInsert.add(entity)
            }
        }

        val insertedCount = if (toInsert.isNotEmpty()) {
            // Insert in chunks to stay safely within SQLite bind limits on very large imports
            var count = 0
            for (chunk in toInsert.chunked(500)) {
                val results = dao.insertAllIgnore(chunk)
                count += results.count { it > 0L }
            }
            count
        } else {
            0
        }

        val total = dao.getCount()
        MergeSaveSummary(
            addedCount = insertedCount,
            skippedDuplicateCount = skippedDuplicates + (toInsert.size - insertedCount),
            totalInDatabase = total
        )
    }

    private fun draftsToUniqueEntities(drafts: List<ImportedRecordDraft>): List<PostalRecordEntity> {
        val seen = HashSet<DedupKey>()
        val result = ArrayList<PostalRecordEntity>(drafts.size)
        for (draft in drafts) {
            val entity = PostalRecordEntity.fromDomain(
                PostalRecord(
                    villageName = draft.villageName,
                    deliveryPostOffice = draft.deliveryPostOffice,
                    accountOffice = draft.accountOffice,
                    district = draft.district,
                    pinCode = draft.pinCode
                )
            )
            if (seen.add(entity.toDedupKey())) {
                result.add(entity)
            }
        }
        return result
    }

    private fun recordsToUniqueEntities(records: List<PostalRecord>): List<PostalRecordEntity> {
        val seen = HashSet<DedupKey>()
        val result = ArrayList<PostalRecordEntity>(records.size)
        for (record in records) {
            val entity = PostalRecordEntity.fromDomain(record)
            if (seen.add(entity.toDedupKey())) {
                result.add(entity)
            }
        }
        return result
    }
}
