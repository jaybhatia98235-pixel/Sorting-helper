package com.example

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.example.domain.model.MatchTier
import com.example.domain.model.PostalRecord
import com.example.domain.model.SearchQuerySummary
import com.example.domain.model.SearchResultItem
import com.example.domain.model.SearchableField
import com.example.domain.model.SortingList
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ListSearchScreen
import com.example.ui.screens.SeparateListsScreen
import com.example.ui.theme.SortingHelperTheme
import com.example.ui.viewmodel.SearchUiState
import com.example.ui.viewmodel.SeparateListsUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SeparateListsUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun homeScreen_hidesSeparateListsAndEmptyPrompt_showsUploadedListTilesAndElevatedSearchBar() {
        var clickedList: SortingList? = null
        val ratlam = SortingList(id = 1L, name = "Ratlam Sorting List", recordCount = 120)
        val indore = SortingList(id = 2L, name = "Indore Sorting List", recordCount = 85)

        composeRule.setContent {
            SortingHelperTheme {
                HomeScreen(
                    searchUiState = SearchUiState(totalRecordsInDb = 0),
                    sortingLists = listOf(ratlam, indore),
                    onQueryChange = {},
                    onClearQuery = {},
                    onStartVoiceSearch = {},
                    onStopVoiceSearch = {},
                    onDismissVoiceOverlay = {},
                    onMicPermissionDenied = {},
                    onDismissMicMessage = {},
                    onOpenSearchScreen = {},
                    onOpenSortingListSearch = { clickedList = it },
                    onOpenImportScreen = {},
                    onOpenManageDataScreen = {},
                    onOpenBackupRestoreScreen = {}
                )
            }
        }

        composeRule.waitForIdle()

        // Separate Lists button and "No Postal Records Loaded Yet" card must be removed
        assertEquals(0, composeRule.onAllNodesWithTag("home_action_separate_lists").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("No Postal Records Loaded Yet").fetchSemanticsNodes().size)

        // Search bar sits slightly elevated above bottom edge for convenient tapping
        val bottomContainerBounds = composeRule.onNodeWithTag("home_bottom_search_bar_container").getBoundsInRoot()
        val searchInputBounds = composeRule.onNodeWithTag("universal_search_input").getBoundsInRoot()
        val bottomClearance = bottomContainerBounds.bottom - searchInputBounds.bottom
        assertTrue(
            "Expected bottom clearance ($bottomClearance) >= 24.dp for convenient tapping",
            bottomClearance >= 24.dp
        )

        // Uploaded sorting list buttons appear with file/list name and open list search on click
        composeRule.onNodeWithTag("home_list_tile_1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Ratlam Sorting List").assertIsDisplayed()
        composeRule.onNodeWithTag("home_list_tile_2").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Indore Sorting List").assertIsDisplayed()
        composeRule.onNodeWithTag("home_list_tile_1").performClick()
        assertEquals(ratlam, clickedList)

        // Verify updated App Info button stays in header to the right of Records badge and opens dialog
        val headerBounds = composeRule.onNodeWithTag("home_header_band").getBoundsInRoot()
        val recordsBounds = composeRule.onNodeWithText("0 Records").getBoundsInRoot()
        val appInfoNode = composeRule.onNodeWithTag("home_app_info_button").assertIsDisplayed()
        val appInfoBounds = appInfoNode.getBoundsInRoot()
        composeRule.onNodeWithText("App Info").assertIsDisplayed()
        assertTrue(
            "Expected App Info button (${appInfoBounds.left}) to stay right of Records badge (${recordsBounds.right})",
            appInfoBounds.left >= recordsBounds.right
        )
        assertTrue(
            "Expected App Info button to remain inside the Home header band",
            appInfoBounds.top >= headerBounds.top && appInfoBounds.bottom <= headerBounds.bottom
        )

        appInfoNode.performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("app_info_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("App Developed By").assertIsDisplayed()
        composeRule.onNodeWithText("Nitin Medla").assertIsDisplayed()
        composeRule.onNodeWithText("SA, SRO Ratlam").assertIsDisplayed()
        composeRule.onNodeWithText("App Version").assertIsDisplayed()
        composeRule.onNodeWithText("${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})").assertIsDisplayed()

        // Close returns cleanly to Home
        composeRule.onNodeWithTag("close_app_info_button").performClick()
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("app_info_dialog").fetchSemanticsNodes().size)
    }

    @Test
    fun homeScreen_darkTheme_appInfoButtonRemainsVisibleAndOpensDialog() {
        composeRule.setContent {
            SortingHelperTheme(darkTheme = true) {
                HomeScreen(
                    searchUiState = SearchUiState(totalRecordsInDb = 42),
                    isDarkMode = true,
                    onQueryChange = {},
                    onClearQuery = {},
                    onStartVoiceSearch = {},
                    onStopVoiceSearch = {},
                    onDismissVoiceOverlay = {},
                    onMicPermissionDenied = {},
                    onDismissMicMessage = {},
                    onOpenSearchScreen = {},
                    onOpenImportScreen = {},
                    onOpenManageDataScreen = {},
                    onOpenBackupRestoreScreen = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("App Info").assertIsDisplayed()
        composeRule.onNodeWithTag("home_app_info_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_info_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Nitin Medla").assertIsDisplayed()
    }

    @Test
    fun separateListsScreen_requiresConfirmationBeforeDeletingList() {
        var deletedListId: Long? = null
        val ratlam = SortingList(id = 1L, name = "Ratlam District Sorting List", recordCount = 120)
        val indore = SortingList(id = 2L, name = "Indore District Sorting List", recordCount = 85)

        composeRule.setContent {
            SortingHelperTheme {
                SeparateListsScreen(
                    uiState = SeparateListsUiState(lists = listOf(ratlam, indore)),
                    onOpenListSearch = {},
                    onRenameList = { _, _ -> },
                    onUpdateListData = {},
                    onDeleteList = { deletedListId = it.id },
                    onImportNewList = {},
                    onClearStatusMessage = {},
                    onClearErrorMessage = {},
                    onNavigateBack = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ratlam District Sorting List").assertIsDisplayed()
        composeRule.onNodeWithText("Indore District Sorting List").assertIsDisplayed()

        // Clicking delete opens confirmation dialog first
        composeRule.onNodeWithTag("delete_list_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Delete Sorting List?").assertIsDisplayed()
        assertEquals(null, deletedListId)

        // Confirming delete invokes callback
        composeRule.onNodeWithTag("confirm_delete_list_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1L, deletedListId)
        assertEquals(0, composeRule.onAllNodesWithText("Delete Sorting List?").fetchSemanticsNodes().size)
    }

    @Test
    fun listSearchScreen_displaysCleanListViewAboveBottomSearchBar() {
        val sampleRecord = PostalRecord(
            id = 5L,
            listId = 1L,
            villageName = "Alot",
            deliveryPostOffice = "Alot SO",
            accountOffice = "Ratlam HO",
            district = "Ratlam",
            pinCode = "457114"
        )
        val uiState = SearchUiState(
            query = "Alot",
            totalRecordsInDb = 120,
            summary = SearchQuerySummary(
                rawQuery = "Alot",
                effectiveQuery = "alot",
                results = listOf(
                    SearchResultItem(
                        record = sampleRecord,
                        matchTier = MatchTier.EXACT,
                        matchedFields = setOf(SearchableField.VILLAGE),
                        score = 100
                    )
                ),
                exactCount = 1,
                partialCount = 0,
                fuzzyCount = 0
            )
        )

        composeRule.setContent {
            SortingHelperTheme {
                ListSearchScreen(
                    listName = "Ratlam District Sorting List",
                    searchUiState = uiState,
                    onQueryChange = {},
                    onSearchSubmit = {},
                    onClearQuery = {},
                    onStartVoiceSearch = {},
                    onStopVoiceSearch = {},
                    onDismissVoiceOverlay = {},
                    onMicPermissionDenied = {},
                    onDismissMicMessage = {},
                    onNavigateBack = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ratlam District Sorting List").assertIsDisplayed()
        val listNode = composeRule.onNodeWithTag("list_search_results_list")
        val bottomBarNode = composeRule.onNodeWithTag("list_bottom_search_bar_container")

        listNode.assertIsDisplayed()
        bottomBarNode.assertIsDisplayed()

        val listBounds = listNode.getBoundsInRoot()
        val bottomBarBounds = bottomBarNode.getBoundsInRoot()
        assertTrue(
            "Expected list results (${listBounds.bottom}) above bottom search bar (${bottomBarBounds.top})",
            listBounds.bottom <= bottomBarBounds.top
        )
    }
}
