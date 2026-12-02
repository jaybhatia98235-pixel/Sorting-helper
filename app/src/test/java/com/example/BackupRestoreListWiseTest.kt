package com.example

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.importexport.BackupRestoreManager
import com.example.data.local.SortingDatabase
import com.example.data.repository.PostalRepository
import com.example.domain.model.BackupFormat
import com.example.domain.model.BackupPayload
import com.example.domain.model.ImportedRecordDraft
import com.example.domain.model.PostalRecord
import com.example.domain.model.RestorePreview
import com.example.domain.model.RestoredSortingListGroup
import com.example.domain.model.SortingList
import com.example.domain.search.UniversalSearchEngine
import com.example.ui.screens.BackupRestoreScreen
import com.example.ui.theme.SortingHelperTheme
import com.example.ui.viewmodel.BackupRestoreUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupRestoreListWiseTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var context: Context
    private lateinit var db: SortingDatabase
    private lateinit var repository: PostalRepository
    private lateinit var manager: BackupRestoreManager
    private lateinit var tempDir: File

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SortingDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PostalRepository(
            db.postalRecordDao(),
            db.sortingListDao(),
            UniversalSearchEngine(db.postalRecordDao())
        )
        manager = BackupRestoreManager(context)
        tempDir = File(context.cacheDir, "backup_test_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        db.close()
        tempDir.deleteRecursively()
    }

    @Test
    fun exportAndRestoreJson_preservesEachUploadedSortingListSeparately() = runBlocking {
        val (ratlamId, _) = repository.saveDraftsAsNewList(
            "Ratlam District List",
            listOf(
                ImportedRecordDraft(1L, "Alot", "Alot SO", "Ratlam HO", "Ratlam", "457114"),
                ImportedRecordDraft(2L, "Jaora", "Jaora SO", "Ratlam HO", "Ratlam", "457226")
            )
        ).getOrThrow()
        val (indoreId, _) = repository.saveDraftsAsNewList(
            "Indore District List",
            listOf(
                ImportedRecordDraft(3L, "Mhow", "Mhow SO", "Indore HO", "Indore", "453441")
            )
        ).getOrThrow()

        val allSnapshot = repository.getSortingListsBackupSnapshot(null)
        assertEquals(2, allSnapshot.size)

        val backupFile = File(tempDir, "list_wise_backup.json")
        val backupUri = Uri.fromFile(backupFile)
        val (listCount, recordCount) = manager.exportJson(backupUri, allSnapshot).getOrThrow()
        assertEquals(2, listCount)
        assertEquals(3, recordCount)

        val rawJson = backupFile.readText()
        val parsedPayload = testJson.decodeFromString<BackupPayload>(rawJson)
        assertEquals(2, parsedPayload.schemaVersion)
        assertEquals(2, parsedPayload.sortingLists.size)
        assertTrue("Expected top-level consolidated records to be empty in v2", parsedPayload.records.isEmpty())
        assertEquals(setOf("Ratlam District List", "Indore District List"), parsedPayload.sortingLists.map { it.name }.toSet())

        // Single-list snapshot exports only the selected list
        val singleSnapshot = repository.getSortingListsBackupSnapshot(ratlamId)
        assertEquals(1, singleSnapshot.size)
        assertEquals("Ratlam District List", singleSnapshot[0].list.name)
        assertEquals(2, singleSnapshot[0].records.size)

        // Wipe database and restore from the list-wise JSON backup
        repository.deleteSortingList(ratlamId)
        repository.deleteSortingList(indoreId)
        assertEquals(0, repository.recordCount.first())

        val preview = manager.inspectBackupFile(
            uri = backupUri,
            fileName = backupFile.name,
            existingKeysByListName = repository.getExistingDedupKeysByListName()
        ).getOrThrow()
        assertEquals(2, preview.listGroups.size)
        assertEquals(3, preview.parsedRecords.size)
        assertEquals(3, preview.uniqueNewCount)

        val (restoredLists, restoredRecords) = repository.replaceWithListGroups(preview.listGroups)
        assertEquals(2, restoredLists)
        assertEquals(3, restoredRecords)

        val listsAfterRestore = repository.sortingLists.first()
        assertEquals(2, listsAfterRestore.size)
        val restoredRatlam = listsAfterRestore.first { it.name == "Ratlam District List" }
        val restoredIndore = listsAfterRestore.first { it.name == "Indore District List" }
        assertEquals(2, restoredRatlam.recordCount)
        assertEquals(1, restoredIndore.recordCount)

        // Search remains isolated per restored list
        assertEquals(1, repository.search("Alot", listId = restoredRatlam.id).results.size)
        assertEquals(0, repository.search("Mhow", listId = restoredRatlam.id).results.size)
        assertEquals(1, repository.search("Mhow", listId = restoredIndore.id).results.size)
    }

    @Test
    fun exportAndRestoreCsv_preservesSortingListColumnAndSupportsMergeAndLegacyBackups() = runBlocking {
        repository.saveDraftsAsNewList(
            "Ratlam List",
            listOf(ImportedRecordDraft(1L, "Sailana", "Sailana SO", "Ratlam HO", "Ratlam", "457550"))
        ).getOrThrow()
        repository.saveDraftsAsNewList(
            "Ujjain List",
            listOf(ImportedRecordDraft(2L, "Nagda", "Nagda SO", "Ujjain HO", "Ujjain", "456335"))
        ).getOrThrow()

        val csvFile = File(tempDir, "lists_backup.csv")
        val csvUri = Uri.fromFile(csvFile)
        val (listsExported, rowsExported) = manager.exportCsv(
            csvUri,
            repository.getSortingListsBackupSnapshot(null)
        ).getOrThrow()
        assertEquals(2, listsExported)
        assertEquals(2, rowsExported)

        val csvLines = csvFile.readLines()
        assertEquals("Sorting List,Village Name,Delivery Post Office,Account Office,District,PIN Code", csvLines.first())
        assertTrue(csvLines.any { it.startsWith("Ratlam List,Sailana,") })
        assertTrue(csvLines.any { it.startsWith("Ujjain List,Nagda,") })

        // Verify inspectBackupFile detects 2 duplicates inside matching lists
        val previewWithExisting = manager.inspectBackupFile(
            uri = csvUri,
            fileName = csvFile.name,
            existingKeysByListName = repository.getExistingDedupKeysByListName()
        ).getOrThrow()
        assertEquals(2, previewWithExisting.listGroups.size)
        assertEquals(0, previewWithExisting.uniqueNewCount)
        assertEquals(2, previewWithExisting.duplicateInDbCount)

        // Legacy v1 JSON backup (consolidated records array without sortingLists) still parses cleanly
        val legacyJsonFile = File(tempDir, "Old_District_Data.json")
        legacyJsonFile.writeText(
            """
            {
              "app": "Sorting Helper",
              "schemaVersion": 1,
              "exportedAtEpochMs": 1700000000000,
              "recordCount": 1,
              "records": [
                {
                  "villageName": "Badnagar",
                  "deliveryPostOffice": "Badnagar SO",
                  "accountOffice": "Ujjain HO",
                  "district": "Ujjain",
                  "pinCode": "456771"
                }
              ]
            }
            """.trimIndent()
        )
        val legacyPreview = manager.inspectBackupFile(
            uri = Uri.fromFile(legacyJsonFile),
            fileName = legacyJsonFile.name,
            existingKeysByListName = repository.getExistingDedupKeysByListName()
        ).getOrThrow()
        assertEquals(1, legacyPreview.listGroups.size)
        assertEquals("Old District Data", legacyPreview.listGroups.first().listName)
        val mergeSummary = repository.mergeListGroups(legacyPreview.listGroups)
        assertEquals(1, mergeSummary.addedCount)
        assertTrue(repository.sortingLists.first().any { it.name == "Old District Data" })
    }

    @Test
    fun backupRestoreScreen_showsListScopeSelectorAndListWiseRestorePreview() {
        val ratlam = SortingList(id = 1L, name = "Ratlam List", recordCount = 120)
        val indore = SortingList(id = 2L, name = "Indore List", recordCount = 85)
        var selectedScopeId: Long? = null

        val preview = RestorePreview(
            fileName = "sorting_helper_lists_backup.json",
            format = BackupFormat.JSON,
            listGroups = listOf(
                RestoredSortingListGroup(
                    listName = "Ratlam List",
                    records = listOf(
                        PostalRecord(
                            villageName = "Alot",
                            deliveryPostOffice = "Alot SO",
                            accountOffice = "Ratlam HO",
                            district = "Ratlam",
                            pinCode = "457114"
                        )
                    ),
                    newCount = 1,
                    duplicateInDbCount = 0
                ),
                RestoredSortingListGroup(
                    listName = "Indore List",
                    records = listOf(
                        PostalRecord(
                            villageName = "Mhow",
                            deliveryPostOffice = "Mhow SO",
                            accountOffice = "Indore HO",
                            district = "Indore",
                            pinCode = "453441"
                        )
                    ),
                    newCount = 1,
                    duplicateInDbCount = 0
                )
            ),
            parsedRecords = listOf(
                PostalRecord(villageName = "Alot", deliveryPostOffice = "Alot SO", accountOffice = "Ratlam HO", district = "Ratlam", pinCode = "457114"),
                PostalRecord(villageName = "Mhow", deliveryPostOffice = "Mhow SO", accountOffice = "Indore HO", district = "Indore", pinCode = "453441")
            ),
            uniqueNewCount = 2,
            duplicateInDbCount = 0,
            duplicateInFileCount = 0,
            invalidRowsSkipped = 0
        )

        composeRule.setContent {
            SortingHelperTheme {
                BackupRestoreScreen(
                    recordCount = 205,
                    sortingLists = listOf(ratlam, indore),
                    uiState = BackupRestoreUiState(restorePreview = preview),
                    onSelectExportList = { selectedScopeId = it },
                    onExportJson = {},
                    onExportCsv = {},
                    onSelectRestoreFile = {},
                    onConfirmRestoreMerge = {},
                    onConfirmRestoreReplace = {},
                    onDismissRestorePreview = {},
                    onClearStatusMessage = {},
                    onNavigateBack = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("restore_preview_card").assertIsDisplayed()
        composeRule.onNodeWithText("Sorting Lists in File").assertIsDisplayed()
        composeRule.onNodeWithText("Included Sorting Lists:").assertIsDisplayed()
        composeRule.onNodeWithText("• Ratlam List").assertIsDisplayed()
        composeRule.onNodeWithText("• Indore List").assertIsDisplayed()

        composeRule.onNodeWithTag("backup_scope_all").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("backup_scope_list_1").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1L, selectedScopeId)
        composeRule.onNodeWithTag("backup_scope_list_2").performScrollTo().assertIsDisplayed()
    }

    companion object {
        private val testJson = Json { ignoreUnknownKeys = true }
    }
}
