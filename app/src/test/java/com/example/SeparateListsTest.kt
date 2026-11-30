package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.SortingDatabase
import com.example.data.repository.PostalRepository
import com.example.domain.model.ImportedRecordDraft
import com.example.domain.model.MatchTier
import com.example.domain.model.PostalRecord
import com.example.domain.search.UniversalSearchEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SeparateListsTest {

    private lateinit var db: SortingDatabase
    private lateinit var repository: PostalRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SortingDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val searchEngine = UniversalSearchEngine(db.postalRecordDao())
        repository = PostalRepository(db.postalRecordDao(), db.sortingListDao(), searchEngine)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun separateLists_isolateSearchesPerList_whilePreservingGlobalSearchAndRanking() = runBlocking {
        val ratlamDrafts = listOf(
            ImportedRecordDraft(
                draftId = 1L,
                villageName = "Alot",
                deliveryPostOffice = "Alot SO",
                accountOffice = "Ratlam HO",
                district = "RatlamDistrictToken",
                pinCode = "457114"
            ),
            ImportedRecordDraft(
                draftId = 2L,
                villageName = "Alot Khurd",
                deliveryPostOffice = "Tal SO",
                accountOffice = "Ratlam HO",
                district = "Ratlam",
                pinCode = "457118"
            ),
            ImportedRecordDraft(
                draftId = 3L,
                villageName = "Jaora",
                deliveryPostOffice = "Jaora SO",
                accountOffice = "Ratlam HO",
                district = "Ratlam",
                pinCode = "457226"
            )
        )
        val indoreDrafts = listOf(
            ImportedRecordDraft(
                draftId = 10L,
                villageName = "Mhow",
                deliveryPostOffice = "Mhow SO",
                accountOffice = "Indore HO",
                district = "IndoreDistrictToken",
                pinCode = "453441"
            ),
            ImportedRecordDraft(
                draftId = 11L,
                villageName = "Alot",
                deliveryPostOffice = "Depalpur SO",
                accountOffice = "Indore HO",
                district = "Indore",
                pinCode = "453115"
            )
        )

        val (ratlamId, ratlamCount) = repository.saveDraftsAsNewList("Ratlam District Sorting List", ratlamDrafts).getOrThrow()
        val (indoreId, indoreCount) = repository.saveDraftsAsNewList("Indore District Sorting List", indoreDrafts).getOrThrow()

        assertEquals(3, ratlamCount)
        assertEquals(2, indoreCount)

        // Searching Ratlam list returns ONLY Ratlam records (never Indore's Mhow or Depalpur Alot)
        val ratlamAlotResults = repository.search("Alot", listId = ratlamId).results
        assertEquals(2, ratlamAlotResults.size)
        assertTrue(ratlamAlotResults.all { it.record.listId == ratlamId })
        assertEquals(MatchTier.EXACT, ratlamAlotResults[0].matchTier)
        assertEquals("Alot", ratlamAlotResults[0].record.villageName)
        assertEquals(MatchTier.PARTIAL, ratlamAlotResults[1].matchTier)
        assertEquals("Alot Khurd", ratlamAlotResults[1].record.villageName)

        // Fuzzy match works inside Ratlam list without returning Indore records
        val ratlamFuzzy = repository.search("Jaor", listId = ratlamId).results
        assertTrue(ratlamFuzzy.any { it.record.villageName == "Jaora" && it.record.listId == ratlamId })
        assertEquals(0, repository.search("Mhow", listId = ratlamId).results.size)

        // Searching Indore list returns ONLY Indore records
        val indoreResults = repository.search("Mhow", listId = indoreId).results
        assertEquals(1, indoreResults.size)
        assertEquals(indoreId, indoreResults[0].record.listId)
        assertEquals(0, repository.search("Jaora", listId = indoreId).results.size)

        // Only Village Name is searchable; Delivery PO, Account Office, PIN Code, and District remain display-only
        assertEquals(0, repository.search("Tal SO", listId = ratlamId).results.size)
        assertEquals(0, repository.search("Ratlam HO", listId = ratlamId).results.size)
        assertEquals(0, repository.search("457114", listId = ratlamId).results.size)
        assertEquals(0, repository.search("RatlamDistrictToken", listId = ratlamId).results.size)
        assertEquals(0, repository.search("IndoreDistrictToken", listId = indoreId).results.size)

        // Global universal search still returns records from BOTH lists
        val globalAlot = repository.search("Alot", listId = null).results
        assertEquals(3, globalAlot.size)
        assertTrue(globalAlot.any { it.record.listId == ratlamId })
        assertTrue(globalAlot.any { it.record.listId == indoreId })
    }

    @Test
    fun separateLists_renameReplaceMergeAndDelete_workScopedToSelectedList() = runBlocking {
        val (ratlamId, _) = repository.saveDraftsAsNewList(
            "Ratlam List",
            listOf(
                ImportedRecordDraft(1L, "Sailana", "Sailana SO", "Ratlam HO", "Ratlam", "457550")
            )
        ).getOrThrow()
        val (indoreId, _) = repository.saveDraftsAsNewList(
            "Indore List",
            listOf(
                ImportedRecordDraft(2L, "Sanwer", "Sanwer SO", "Indore HO", "Indore", "453551")
            )
        ).getOrThrow()

        // Rename
        assertTrue(repository.renameSortingList(ratlamId, "Ratlam District 2026").isSuccess)
        assertEquals("Ratlam District 2026", repository.getSortingListById(ratlamId)?.name)

        // Merge into Ratlam list deduplicates existing Sailana and adds Namli
        val mergeSummary = repository.mergeDraftsIntoList(
            ratlamId,
            listOf(
                ImportedRecordDraft(3L, "  sailana ", "SAILANA SO", "ratlam ho", "Ratlam", "457 550"),
                ImportedRecordDraft(4L, "Namli", "Namli SO", "Ratlam HO", "Ratlam", "457222")
            )
        )
        assertEquals(1, mergeSummary.addedCount)
        assertEquals(1, mergeSummary.skippedDuplicateCount)
        assertEquals(2, mergeSummary.totalInDatabase)

        // Replace Indore list does NOT touch Ratlam list
        val replacedCount = repository.replaceListWithDrafts(
            indoreId,
            listOf(
                ImportedRecordDraft(5L, "Hatod", "Hatod SO", "Indore HO", "Indore", "453111")
            )
        )
        assertEquals(1, replacedCount)
        assertEquals(2, repository.getSortingListById(ratlamId)?.recordCount)
        assertEquals(1, repository.getSortingListById(indoreId)?.recordCount)
        assertEquals(0, repository.search("Sanwer", listId = indoreId).results.size)
        assertEquals(1, repository.search("Hatod", listId = indoreId).results.size)

        // Deleting Ratlam list cascades its records without touching Indore list
        repository.deleteSortingList(ratlamId)
        assertNull(repository.getSortingListById(ratlamId))
        assertNotNull(repository.getSortingListById(indoreId))
        val remainingLists = repository.sortingLists.first()
        assertEquals(1, remainingLists.size)
        assertEquals("Indore List", remainingLists[0].name)
        assertFalse(repository.search("Sailana").results.any { it.record.listId == ratlamId })
    }
}
