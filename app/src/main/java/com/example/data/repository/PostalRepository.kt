package com.example.data.repository

import com.example.data.local.PostalRecordDao
import com.example.data.local.PostalRecordEntity
import com.example.data.local.SortingListDao
import com.example.data.local.SortingListEntity
import com.example.domain.model.ImportedRecordDraft
import com.example.domain.model.MergeSaveSummary
import com.example.domain.model.PostalRecord
import com.example.domain.model.RestoredSortingListGroup
import com.example.domain.model.SearchQuerySummary
import com.example.domain.model.SortingList
import com.example.domain.normalizer.DedupKey
import com.example.domain.normalizer.PostalNormalizer
import com.example.domain.search.UniversalSearchEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class SortingListBackupData(
    val list: SortingList,
    val records: List<PostalRecord>
)

class PostalRepository(
    private val dao: PostalRecordDao,
    private val listDao: SortingListDao,
    private val searchEngine: UniversalSearchEngine
) {

    val recordCount: Flow<Int> = dao.observeCount()

    val sortingLists: Flow<List<SortingList>> = listDao.observeListsWithCounts()
        .map { rows -> rows.map { it.toDomain() } }

    val allRecords: Flow<List<PostalRecord>> = dao.observeAllRecords()
        .map { entities -> entities.map { it.toDomain() } }

    fun observeRecordCountByList(listId: Long): Flow<Int> = dao.observeCountByList(listId)

    suspend fun getSortingListById(listId: Long): SortingList? = withContext(Dispatchers.IO) {
        listDao.getListWithCountById(listId)?.toDomain()
    }

    suspend fun search(query: String, listId: Long? = null): SearchQuerySummary {
        return searchEngine.search(query, listId)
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

    suspend fun getExistingDedupKeysForList(listId: Long): Set<DedupKey> = withContext(Dispatchers.IO) {
        dao.getDedupTuplesByList(listId).mapTo(HashSet()) { tuple ->
            DedupKey(
                villageNorm = tuple.villageNorm,
                deliveryPoNorm = tuple.deliveryPoNorm,
                accountOfficeNorm = tuple.accountOfficeNorm,
                districtNorm = tuple.districtNorm,
                pinCodeNorm = tuple.pinCodeNorm
            )
        }
    }

    suspend fun getSortingListsBackupSnapshot(listId: Long? = null): List<SortingListBackupData> =
        withContext(Dispatchers.IO) {
            val lists = listDao.getAllListsWithCounts()
                .let { all -> if (listId != null) all.filter { it.id == listId } else all }
            lists.mapNotNull { row ->
                val records = dao.getRecordsByList(row.id).map { it.toDomain() }
                if (records.isEmpty()) {
                    null
                } else {
                    SortingListBackupData(
                        list = row.toDomain(),
                        records = records
                    )
                }
            }
        }

    suspend fun getExistingDedupKeysByListName(): Map<String, Set<DedupKey>> = withContext(Dispatchers.IO) {
        val lists = listDao.getAllListsWithCounts()
        val result = HashMap<String, Set<DedupKey>>(lists.size)
        for (list in lists) {
            result[list.name.trim().lowercase()] = getExistingDedupKeysForList(list.id)
        }
        result
    }

    suspend fun createSortingList(name: String): Result<Long> = withContext(Dispatchers.IO) {
        val cleanName = PostalNormalizer.cleanDisplayText(name)
        if (cleanName.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("List name cannot be empty."))
        }
        val existing = listDao.findByNameIgnoreCase(cleanName)
        if (existing != null) {
            return@withContext Result.failure(
                IllegalStateException("A sorting list named \"${existing.name}\" already exists.")
            )
        }
        val now = System.currentTimeMillis()
        val id = listDao.insert(
            SortingListEntity(
                name = cleanName,
                createdAt = now,
                updatedAt = now
            )
        )
        Result.success(id)
    }

    suspend fun renameSortingList(listId: Long, newName: String): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanName = PostalNormalizer.cleanDisplayText(newName)
        if (cleanName.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("List name cannot be empty."))
        }
        val duplicate = listDao.findByNameIgnoreCase(cleanName)
        if (duplicate != null && duplicate.id != listId) {
            return@withContext Result.failure(
                IllegalStateException("Another list named \"${duplicate.name}\" already exists.")
            )
        }
        listDao.rename(listId = listId, newName = cleanName, updatedAt = System.currentTimeMillis())
        Result.success(Unit)
    }

    suspend fun deleteSortingList(listId: Long) = withContext(Dispatchers.IO) {
        listDao.deleteById(listId)
    }

    suspend fun upsertRecord(record: PostalRecord): Result<Long> = withContext(Dispatchers.IO) {
        val clean = PostalNormalizer.normalizeRecord(record)
        val targetListId = if (clean.id > 0L) {
            dao.getById(clean.id)?.listId ?: ensureDefaultListId()
        } else {
            val existingTarget = listDao.getListWithCountById(clean.listId)
            existingTarget?.id ?: ensureDefaultListId()
        }

        val entity = PostalRecordEntity.fromDomain(clean, listIdOverride = targetListId)
        if (clean.id > 0L) {
            val existingKeys = dao.getAllRecordsList()
                .filter { it.id != clean.id && it.listId == targetListId }
                .map { it.toDedupKey() }
                .toHashSet()
            if (entity.toDedupKey() in existingKeys) {
                return@withContext Result.failure(
                    IllegalStateException("An identical record already exists in this sorting list.")
                )
            }
            dao.update(entity)
            listDao.touchUpdatedAt(targetListId)
            Result.success(clean.id)
        } else {
            val insertedId = dao.insertIgnore(entity)
            if (insertedId <= 0L) {
                Result.failure(IllegalStateException("An identical record already exists in this sorting list."))
            } else {
                listDao.touchUpdatedAt(targetListId)
                Result.success(insertedId)
            }
        }
    }

    suspend fun deleteRecord(id: Long) = withContext(Dispatchers.IO) {
        val existing = dao.getById(id)
        dao.deleteById(id)
        if (existing != null) {
            listDao.touchUpdatedAt(existing.listId)
        }
    }

    suspend fun saveDraftsAsNewList(
        listName: String,
        drafts: List<ImportedRecordDraft>
    ): Result<Pair<Long, Int>> = withContext(Dispatchers.IO) {
        val createResult = createSortingList(listName)
        val newListId = createResult.getOrElse { return@withContext Result.failure(it) }
        val entities = draftsToUniqueEntities(drafts, listId = newListId)
        var insertedCount = 0
        for (chunk in entities.chunked(500)) {
            insertedCount += dao.insertAllIgnore(chunk).count { it > 0L }
        }
        listDao.touchUpdatedAt(newListId)
        Result.success(newListId to insertedCount)
    }

    suspend fun replaceListWithDrafts(
        listId: Long,
        drafts: List<ImportedRecordDraft>
    ): Int = withContext(Dispatchers.IO) {
        val entities = draftsToUniqueEntities(drafts, listId = listId)
        val count = dao.replaceListRecords(listId, entities)
        listDao.touchUpdatedAt(listId)
        count
    }

    suspend fun mergeDraftsIntoList(
        listId: Long,
        drafts: List<ImportedRecordDraft>
    ): MergeSaveSummary = withContext(Dispatchers.IO) {
        val records = drafts.map {
            PostalRecord(
                listId = listId,
                villageName = it.villageName,
                deliveryPostOffice = it.deliveryPostOffice,
                accountOffice = it.accountOffice,
                district = it.district,
                pinCode = it.pinCode
            )
        }
        mergeRecordsIntoList(listId, records)
    }

    suspend fun replaceWithDrafts(drafts: List<ImportedRecordDraft>): Int = withContext(Dispatchers.IO) {
        val defaultListId = ensureDefaultListId()
        val entities = draftsToUniqueEntities(drafts, listId = defaultListId)
        val count = dao.replaceAllRecords(entities)
        listDao.touchUpdatedAt(defaultListId)
        count
    }

    suspend fun replaceWithRecords(records: List<PostalRecord>): Int = withContext(Dispatchers.IO) {
        val defaultListId = ensureDefaultListId()
        val entities = recordsToUniqueEntities(records, listId = defaultListId)
        val count = dao.replaceAllRecords(entities)
        listDao.touchUpdatedAt(defaultListId)
        count
    }

    suspend fun mergeDrafts(drafts: List<ImportedRecordDraft>): MergeSaveSummary = withContext(Dispatchers.IO) {
        val defaultListId = ensureDefaultListId()
        mergeDraftsIntoList(defaultListId, drafts)
    }

    suspend fun mergeRecords(records: List<PostalRecord>): MergeSaveSummary = withContext(Dispatchers.IO) {
        val defaultListId = ensureDefaultListId()
        mergeRecordsIntoList(defaultListId, records)
    }

    suspend fun mergeRecordsIntoList(listId: Long, records: List<PostalRecord>): MergeSaveSummary = withContext(Dispatchers.IO) {
        val existingKeys = getExistingDedupKeysForList(listId).toMutableSet()
        val toInsert = mutableListOf<PostalRecordEntity>()
        var skippedDuplicates = 0

        for (raw in records) {
            val entity = PostalRecordEntity.fromDomain(raw, listIdOverride = listId)
            val key = entity.toDedupKey()
            if (key in existingKeys) {
                skippedDuplicates++
            } else {
                existingKeys.add(key)
                toInsert.add(entity)
            }
        }

        val insertedCount = if (toInsert.isNotEmpty()) {
            var count = 0
            for (chunk in toInsert.chunked(500)) {
                val results = dao.insertAllIgnore(chunk)
                count += results.count { it > 0L }
            }
            count
        } else {
            0
        }

        listDao.touchUpdatedAt(listId)
        val listTotal = dao.getCountByList(listId)
        MergeSaveSummary(
            addedCount = insertedCount,
            skippedDuplicateCount = skippedDuplicates + (toInsert.size - insertedCount),
            totalInDatabase = listTotal
        )
    }

    suspend fun mergeListGroups(groups: List<RestoredSortingListGroup>): MergeSaveSummary =
        withContext(Dispatchers.IO) {
            var totalAdded = 0
            var totalSkipped = 0
            for (group in groups) {
                if (group.records.isEmpty()) continue
                val cleanName = PostalNormalizer.cleanDisplayText(group.listName)
                    .ifBlank { "Restored Sorting List" }
                val targetListId = listDao.findByNameIgnoreCase(cleanName)?.id
                    ?: createSortingList(cleanName).getOrThrow()
                val summary = mergeRecordsIntoList(targetListId, group.records)
                totalAdded += summary.addedCount
                totalSkipped += summary.skippedDuplicateCount
            }
            MergeSaveSummary(
                addedCount = totalAdded,
                skippedDuplicateCount = totalSkipped,
                totalInDatabase = dao.getCount()
            )
        }

    suspend fun replaceWithListGroups(groups: List<RestoredSortingListGroup>): Pair<Int, Int> =
        withContext(Dispatchers.IO) {
            dao.deleteAll()
            listDao.deleteAll()

            val groupedByName = LinkedHashMap<String, Pair<String, MutableList<PostalRecord>>>()
            for (group in groups) {
                if (group.records.isEmpty()) continue
                val cleanName = PostalNormalizer.cleanDisplayText(group.listName)
                    .ifBlank { "Restored Sorting List" }
                val key = cleanName.lowercase()
                val bucket = groupedByName.getOrPut(key) { cleanName to mutableListOf() }
                bucket.second.addAll(group.records)
            }

            var listCount = 0
            var totalInserted = 0
            val now = System.currentTimeMillis()
            for ((displayName, records) in groupedByName.values) {
                val newListId = listDao.insert(
                    SortingListEntity(
                        name = displayName,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                val entities = recordsToUniqueEntities(records, listId = newListId)
                var insertedForList = 0
                for (chunk in entities.chunked(500)) {
                    insertedForList += dao.insertAllIgnore(chunk).count { it > 0L }
                }
                listCount++
                totalInserted += insertedForList
            }
            listCount to totalInserted
        }

    private suspend fun ensureDefaultListId(): Long {
        val first = listDao.getFirstList()
        if (first != null) return first.id
        val now = System.currentTimeMillis()
        val existingNamed = listDao.findByNameIgnoreCase("General Sorting List")
        if (existingNamed != null) return existingNamed.id
        return listDao.insertIgnore(
            SortingListEntity(
                name = "General Sorting List",
                createdAt = now,
                updatedAt = now
            )
        ).let { inserted ->
            if (inserted > 0L) inserted else (listDao.getFirstList()?.id ?: 1L)
        }
    }

    private fun draftsToUniqueEntities(
        drafts: List<ImportedRecordDraft>,
        listId: Long
    ): List<PostalRecordEntity> {
        val seen = HashSet<DedupKey>()
        val result = ArrayList<PostalRecordEntity>(drafts.size)
        for (draft in drafts) {
            val entity = PostalRecordEntity.fromDomain(
                PostalRecord(
                    listId = listId,
                    villageName = draft.villageName,
                    deliveryPostOffice = draft.deliveryPostOffice,
                    accountOffice = draft.accountOffice,
                    district = draft.district,
                    pinCode = draft.pinCode
                ),
                listIdOverride = listId
            )
            if (seen.add(entity.toDedupKey())) {
                result.add(entity)
            }
        }
        return result
    }

    private fun recordsToUniqueEntities(
        records: List<PostalRecord>,
        listId: Long
    ): List<PostalRecordEntity> {
        val seen = HashSet<DedupKey>()
        val result = ArrayList<PostalRecordEntity>(records.size)
        for (record in records) {
            val entity = PostalRecordEntity.fromDomain(record, listIdOverride = listId)
            if (seen.add(entity.toDedupKey())) {
                result.add(entity)
            }
        }
        return result
    }
}
