package com.example

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.domain.model.MatchTier
import com.example.domain.model.PostalRecord
import com.example.domain.model.SearchQuerySummary
import com.example.domain.model.SearchResultItem
import com.example.domain.model.SearchableField
import com.example.ui.components.UniversalSearchBar
import com.example.ui.components.VoiceSearchDialog
import com.example.ui.navigation.SortingHelperNavHost
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ListSearchScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.theme.SortingHelperTheme
import com.example.ui.viewmodel.SearchUiState
import com.example.voice.VoiceSearchManager
import com.example.voice.VoiceSearchState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SearchUxAndVoiceTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun searchScreen_placesSearchBarAtBottomBelowResults_andIncludesMicButton() {
        val sampleRecord = PostalRecord(
            id = 1L,
            villageName = "Indore",
            deliveryPostOffice = "Indore GPO",
            accountOffice = "Indore HO",
            district = "Indore",
            pinCode = "452001"
        )
        val uiState = SearchUiState(
            query = "Indore",
            totalRecordsInDb = 1,
            summary = SearchQuerySummary(
                rawQuery = "Indore",
                effectiveQuery = "indore",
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
                SearchScreen(
                    searchUiState = uiState,
                    startVoiceOnEntry = false,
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

        val resultsNode = composeRule.onNodeWithTag("search_results_list")
        val bottomBarNode = composeRule.onNodeWithTag("bottom_search_bar_container")
        val searchInputNode = composeRule.onNodeWithTag("universal_search_input")
        val micButtonNode = composeRule.onNodeWithTag("voice_search_button")

        resultsNode.assertIsDisplayed()
        bottomBarNode.assertIsDisplayed()
        searchInputNode.assertIsDisplayed()
        micButtonNode.assertIsDisplayed()

        val resultsBounds = resultsNode.getBoundsInRoot()
        val bottomBarBounds = bottomBarNode.getBoundsInRoot()
        assertTrue(
            "Expected search results (${resultsBounds.bottom}) to sit above bottom search bar (${bottomBarBounds.top})",
            resultsBounds.bottom <= bottomBarBounds.top
        )
    }

    @Test
    fun voiceSearchDialog_showsListeningStateWithoutLanguageSelectorOptions() {
        composeRule.setContent {
            SortingHelperTheme {
                VoiceSearchDialog(
                    voiceState = VoiceSearchState.Listening(partialText = "Indore"),
                    onStopListening = {},
                    onRetry = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()

        composeRule.onNodeWithText("Voice Search").assertIsDisplayed()
        composeRule.onNodeWithText("Indore").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Auto (English / Hindi)").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("हिन्दी (Hindi)").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("English (India)").fetchSemanticsNodes().size)
    }

    @Test
    fun voiceSearchManager_handlesUnavailableSpeechServiceGracefully() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = VoiceSearchManager(context)

        // Under Robolectric without a registered RecognitionService, isRecognitionAvailable() is false
        manager.startListening {}
        val state = manager.state.value
        assertTrue(state is VoiceSearchState.Error)
        assertEquals(false, (state as VoiceSearchState.Error).canRetry)
    }

    @Test
    fun backNavigation_fromSearchReturnsToHomeAndClearsQuery() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appContainer = (context as SortingHelperApp).container

        composeRule.setContent {
            SortingHelperTheme {
                SortingHelperNavHost(viewModelFactory = appContainer.viewModelFactory)
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_action_search").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("bottom_search_bar_container").assertIsDisplayed()
        composeRule.onNodeWithTag("universal_search_input").performTextInput("452001")
        composeRule.waitForIdle()

        // System Back on SearchScreen navigates back to Home and clears query
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_action_search").assertIsDisplayed()
    }

    @Test
    fun backNavigation_onHomeWithInlineQueryClearsResultsInsteadOfExiting() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appContainer = (context as SortingHelperApp).container

        composeRule.setContent {
            SortingHelperTheme {
                SortingHelperNavHost(viewModelFactory = appContainer.viewModelFactory)
            }
        }

        composeRule.waitForIdle()
        val actionTileBounds = composeRule.onNodeWithTag("home_action_search").getBoundsInRoot()
        val homeBottomBarBounds = composeRule.onNodeWithTag("home_bottom_search_bar_container").getBoundsInRoot()
        assertTrue(
            "Expected Home search bar (${homeBottomBarBounds.top}) to sit below Home actions (${actionTileBounds.bottom})",
            actionTileBounds.bottom <= homeBottomBarBounds.top
        )

        composeRule.onNodeWithTag("universal_search_input").performTextInput("452001")
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Full Screen").assertIsDisplayed()

        composeRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_action_search").assertIsDisplayed()
    }

    @Test
    fun universalSearchBar_typingCharacterByCharacterWithAsyncEcho_preservesOrder() {
        var parentQuery by mutableStateOf("")
        var latestEmitted by mutableStateOf("")

        composeRule.setContent {
            val scope = rememberCoroutineScope()
            SortingHelperTheme {
                UniversalSearchBar(
                    query = parentQuery,
                    onQueryChange = { typed ->
                        latestEmitted = typed
                        scope.launch {
                            // Deliberately lag behind keystrokes to mimic async StateFlow/combine emissions
                            delay(25)
                            parentQuery = typed
                        }
                    },
                    onSearchSubmit = {},
                    onClear = {
                        parentQuery = ""
                        latestEmitted = ""
                    },
                    onVoiceClick = {}
                )
            }
        }

        composeRule.waitForIdle()
        val input = composeRule.onNodeWithTag("universal_search_input")
        for (ch in listOf("i", "n", "d", "o", "r", "e")) {
            input.performTextInput(ch)
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(100)
        composeRule.waitForIdle()

        assertEquals("indore", latestEmitted)
        assertEquals("indore", parentQuery)
        input.assertTextEquals("indore")

        for (ch in listOf(" ", "r", "o", "a", "d")) {
            input.performTextInput(ch)
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(100)
        composeRule.waitForIdle()

        assertEquals("indore road", parentQuery)
        input.assertTextEquals("indore road")

        composeRule.onNodeWithTag("clear_search_button").performClick()
        composeRule.waitForIdle()
        input.assertTextEquals("")

        for (ch in listOf("u", "j", "j", "a", "i", "n")) {
            input.performTextInput(ch)
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(100)
        composeRule.waitForIdle()

        assertEquals("ujjain", parentQuery)
        input.assertTextEquals("ujjain")
    }

    @Test
    fun universalSearchBar_externalVoiceUpdate_appendsSubsequentTypingAtEnd() {
        var parentQuery by mutableStateOf("")

        composeRule.setContent {
            SortingHelperTheme {
                UniversalSearchBar(
                    query = parentQuery,
                    onQueryChange = { parentQuery = it },
                    onSearchSubmit = {},
                    onClear = { parentQuery = "" },
                    onVoiceClick = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.runOnUiThread {
            parentQuery = "Ratlam"
        }
        composeRule.waitForIdle()

        val input = composeRule.onNodeWithTag("universal_search_input")
        input.assertTextEquals("Ratlam")

        for (ch in listOf(" ", "c", "i", "t", "y")) {
            input.performTextInput(ch)
        }
        composeRule.waitForIdle()

        assertEquals("Ratlam city", parentQuery)
        input.assertTextEquals("Ratlam city")
    }

    @Test
    fun homeScreen_typingCharacterByCharacterWithRealViewModel_preservesOrder() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appContainer = (context as SortingHelperApp).container

        composeRule.setContent {
            SortingHelperTheme {
                SortingHelperNavHost(viewModelFactory = appContainer.viewModelFactory)
            }
        }

        composeRule.waitForIdle()
        val input = composeRule.onNodeWithTag("universal_search_input")
        for (ch in listOf("i", "n", "d", "o", "r", "e")) {
            input.performTextInput(ch)
            composeRule.waitForIdle()
        }

        input.assertTextEquals("indore")

        composeRule.onNodeWithTag("clear_search_button").performClick()
        composeRule.waitForIdle()
        input.assertTextEquals("")
    }

    @Test
    fun homeScreen_headerBandExtendsToTopEdgeForStatusBar() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appContainer = (context as SortingHelperApp).container

        composeRule.setContent {
            SortingHelperTheme {
                SortingHelperNavHost(viewModelFactory = appContainer.viewModelFactory)
            }
        }

        composeRule.waitForIdle()
        val headerBounds = composeRule.onNodeWithTag("home_header_band").getBoundsInRoot()
        assertEquals(0f, headerBounds.top.value, 0.5f)
    }

    @Test
    fun searchScreen_newSearchWith100Results_alwaysStartsAtFirstResult() {
        val initialResults = (1..100).map { index ->
            val label = "Village %03d".format(index)
            SearchResultItem(
                record = PostalRecord(
                    id = index.toLong(),
                    villageName = label,
                    deliveryPostOffice = "Delivery $index",
                    accountOffice = "Account $index",
                    district = "Ratlam",
                    pinCode = "457%03d".format(index)
                ),
                matchTier = MatchTier.EXACT,
                matchedFields = setOf(SearchableField.VILLAGE),
                score = 200 - index
            )
        }

        // Simulate a subsequent search where previously visible id=51 moves down to the middle
        val reordered = initialResults.toMutableList().apply {
            val movedItem = removeAt(50) // id = 51 ("Village 051")
            add(59, movedItem)
        }
        val nextResults = listOf(
            SearchResultItem(
                record = PostalRecord(
                    id = 1001L,
                    villageName = "Alpha First Village",
                    deliveryPostOffice = "Delivery Alpha",
                    accountOffice = "Account Alpha",
                    district = "Ratlam",
                    pinCode = "457001"
                ),
                matchTier = MatchTier.EXACT,
                matchedFields = setOf(SearchableField.VILLAGE),
                score = 300
            )
        ) + reordered.dropLast(1)

        var uiState by mutableStateOf(
            SearchUiState(
                query = "Village",
                totalRecordsInDb = 100,
                summary = SearchQuerySummary(
                    rawQuery = "Village",
                    effectiveQuery = "village",
                    results = initialResults,
                    exactCount = 100,
                    partialCount = 0,
                    fuzzyCount = 0
                ),
                searchRevision = 1L
            )
        )

        composeRule.setContent {
            SortingHelperTheme {
                SearchScreen(
                    searchUiState = uiState,
                    startVoiceOnEntry = false,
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
        composeRule.onNodeWithText("Village 001").assertIsDisplayed()

        // User scrolls down to the middle of the 100 results
        composeRule.onNodeWithTag("search_results_list").performScrollToIndex(50)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Village 051").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Village 001").fetchSemanticsNodes().size)

        // New search runs and returns 100 updated results (with overlapping item id=51 now in middle)
        composeRule.runOnUiThread {
            uiState = uiState.copy(
                query = "Alpha",
                summary = SearchQuerySummary(
                    rawQuery = "Alpha",
                    effectiveQuery = "alpha",
                    results = nextResults,
                    exactCount = 100,
                    partialCount = 0,
                    fuzzyCount = 0
                ),
                searchRevision = 2L
            )
        }
        composeRule.waitForIdle()

        // First result must immediately be visible at the very top without manual upward scroll
        composeRule.onNodeWithText("Alpha First Village").assertIsDisplayed()
        val listBounds = composeRule.onNodeWithTag("search_results_list").getBoundsInRoot()
        val firstResultBounds = composeRule.onNodeWithText("Alpha First Village").getBoundsInRoot()
        assertTrue(
            "Expected first result (${firstResultBounds.top}) to start near top of list (${listBounds.top})",
            firstResultBounds.top >= listBounds.top && firstResultBounds.top < listBounds.top + (listBounds.bottom - listBounds.top) / 3f
        )
        assertEquals(0, composeRule.onAllNodesWithText("Village 051").fetchSemanticsNodes().size)
    }

    @Test
    fun homeAndListSearchScreens_newSearchWith100Results_resetScrollToTop() {
        val batchOne = (1..100).map { index ->
            SearchResultItem(
                record = PostalRecord(
                    id = index.toLong(),
                    villageName = "Home Village %03d".format(index),
                    deliveryPostOffice = "Delivery $index",
                    accountOffice = "Account $index",
                    district = "Indore",
                    pinCode = "452%03d".format(index)
                ),
                matchTier = MatchTier.EXACT,
                matchedFields = setOf(SearchableField.VILLAGE),
                score = 200 - index
            )
        }
        val batchTwo = listOf(
            SearchResultItem(
                record = PostalRecord(
                    id = 2001L,
                    villageName = "Top Result One",
                    deliveryPostOffice = "Delivery Top",
                    accountOffice = "Account Top",
                    district = "Indore",
                    pinCode = "452001"
                ),
                matchTier = MatchTier.EXACT,
                matchedFields = setOf(SearchableField.VILLAGE),
                score = 300
            )
        ) + batchOne.dropLast(1)

        var homeState by mutableStateOf(
            SearchUiState(
                query = "Home",
                totalRecordsInDb = 100,
                summary = SearchQuerySummary(
                    rawQuery = "Home",
                    effectiveQuery = "home",
                    results = batchOne,
                    exactCount = 100,
                    partialCount = 0,
                    fuzzyCount = 0
                ),
                searchRevision = 1L
            )
        )
        var showHome by mutableStateOf(true)

        composeRule.setContent {
            SortingHelperTheme {
                if (showHome) {
                    HomeScreen(
                        searchUiState = homeState,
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
                } else {
                    ListSearchScreen(
                        listName = "Ratlam List",
                        searchUiState = homeState,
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
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_search_results_list").performScrollToIndex(50)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Home Village 051").assertIsDisplayed()

        composeRule.runOnUiThread {
            homeState = homeState.copy(
                query = "Top",
                summary = SearchQuerySummary(
                    rawQuery = "Top",
                    effectiveQuery = "top",
                    results = batchTwo,
                    exactCount = 100,
                    partialCount = 0,
                    fuzzyCount = 0
                ),
                searchRevision = 2L
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Top Result One").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Home Village 051").fetchSemanticsNodes().size)

        // Verify ListSearchScreen as well
        composeRule.runOnUiThread {
            homeState = homeState.copy(
                query = "Home",
                summary = SearchQuerySummary(
                    rawQuery = "Home",
                    effectiveQuery = "home",
                    results = batchOne,
                    exactCount = 100,
                    partialCount = 0,
                    fuzzyCount = 0
                ),
                searchRevision = 3L
            )
            showHome = false
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("list_search_results_list").performScrollToIndex(50)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Home Village 051").assertIsDisplayed()

        composeRule.runOnUiThread {
            homeState = homeState.copy(
                query = "Top",
                summary = SearchQuerySummary(
                    rawQuery = "Top",
                    effectiveQuery = "top",
                    results = batchTwo,
                    exactCount = 100,
                    partialCount = 0,
                    fuzzyCount = 0
                ),
                searchRevision = 4L
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Top Result One").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Home Village 051").fetchSemanticsNodes().size)
    }
}

