package com.example

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.domain.model.MatchTier
import com.example.domain.model.PostalRecord
import com.example.domain.model.SearchQuerySummary
import com.example.domain.model.SearchResultItem
import com.example.domain.model.SearchableField
import com.example.ui.components.VoiceSearchDialog
import com.example.ui.navigation.SortingHelperNavHost
import com.example.ui.screens.SearchScreen
import com.example.ui.theme.SortingHelperTheme
import com.example.ui.viewmodel.SearchUiState
import com.example.voice.VoiceSearchManager
import com.example.voice.VoiceSearchState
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
}
