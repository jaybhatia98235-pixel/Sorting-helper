package com.example

import android.content.Context
import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.ThemePreferencesRepository
import com.example.ui.navigation.SortingHelperNavHost
import com.example.ui.theme.SortingHelperTheme
import com.example.ui.theme.SortingHelperThemeTokens
import com.example.ui.viewmodel.ThemeViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ThemeFeatureTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var context: Context
    private lateinit var appContainer: com.example.di.AppContainer

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        appContainer = (context as SortingHelperApp).container
        runBlocking {
            appContainer.themePreferencesRepository.setDarkMode(false)
        }
    }

    @Test
    fun themePreferences_defaultsToLightAndPersistsAmoledDarkMode() = runBlocking {
        val repo = appContainer.themePreferencesRepository
        assertFalse("Expected first-time default theme to be Light Mode", repo.isDarkMode.first())

        repo.setDarkMode(true)
        assertTrue(repo.isDarkMode.first())

        // Verify another ThemePreferencesRepository instance on the same context reads persisted true
        val freshRepo = ThemePreferencesRepository(context)
        assertTrue(freshRepo.isDarkMode.first())

        repo.setDarkMode(false)
        assertFalse(freshRepo.isDarkMode.first())
    }

    @Test
    fun homeScreen_placesThemeTogglePillOnQuickActionsRowExtremeRight_outsideHeaderAndBottomBar() {
        composeRule.setContent {
            val viewModel = remember { ThemeViewModel(appContainer.themePreferencesRepository) }
            val isDark by viewModel.isDarkMode.collectAsStateWithLifecycle()
            SortingHelperTheme(darkTheme = isDark) {
                SortingHelperNavHost(
                    viewModelFactory = appContainer.viewModelFactory,
                    themeViewModel = viewModel
                )
            }
        }

        composeRule.waitForIdle()

        val headerBounds = composeRule.onNodeWithTag("home_header_band").getBoundsInRoot()
        val quickActionsRowBounds = composeRule.onNodeWithTag("quick_actions_header_row").getBoundsInRoot()
        val headingBounds = composeRule.onNodeWithTag("quick_actions_heading").getBoundsInRoot()
        val toggleBounds = composeRule.onNodeWithTag("theme_toggle_button").getBoundsInRoot()
        val bottomBarBounds = composeRule.onNodeWithTag("home_bottom_search_bar_container").getBoundsInRoot()

        composeRule.onNodeWithText("Dark Mode").assertIsDisplayed()

        // Same horizontal row as "Quick Actions" heading, aligned to the right
        assertTrue(
            "Expected theme toggle button (${toggleBounds.left}) to be to the right of Quick Actions heading (${headingBounds.right})",
            toggleBounds.left >= headingBounds.right
        )
        assertTrue(
            "Expected theme toggle button to vertically overlap Quick Actions row",
            toggleBounds.top >= quickActionsRowBounds.top - androidx.compose.ui.unit.Dp(1f) &&
                toggleBounds.bottom <= quickActionsRowBounds.bottom + androidx.compose.ui.unit.Dp(1f)
        )
        // Not in header, not in bottom bar
        assertTrue(toggleBounds.top >= headerBounds.bottom)
        assertTrue(toggleBounds.bottom <= bottomBarBounds.top)
    }

    @Test
    fun homeScreen_tappingThemeToggleAppliesAmoledPaletteAndSwitchesLabel() {
        var observedBackground = Color.Unspecified
        var observedCard = Color.Unspecified
        var observedSearchBg = Color.Unspecified
        var observedBorder = Color.Unspecified

        composeRule.setContent {
            val viewModel = remember { ThemeViewModel(appContainer.themePreferencesRepository) }
            val isDark by viewModel.isDarkMode.collectAsStateWithLifecycle()
            SortingHelperTheme(darkTheme = isDark) {
                observedBackground = MaterialTheme.colorScheme.background
                observedCard = SortingHelperThemeTokens.colors.cardBackground
                observedSearchBg = SortingHelperThemeTokens.colors.searchInputBackground
                observedBorder = SortingHelperThemeTokens.colors.border
                SortingHelperNavHost(
                    viewModelFactory = appContainer.viewModelFactory,
                    themeViewModel = viewModel
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Dark Mode").assertIsDisplayed()
        assertEquals(Color(0xFFFFFFFF), observedBackground)
        assertEquals(Color(0xFFFFFFFF), observedCard)
        assertEquals(Color(0xFFE5E5E5), observedBorder)

        composeRule.onNodeWithTag("theme_toggle_button").performClick()
        composeRule.mainClock.advanceTimeBy(300)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Light Mode").assertIsDisplayed()
        assertEquals(Color(0xFF000000), observedBackground)
        assertEquals(Color(0xFF101010), observedCard)
        assertEquals(Color(0xFF101010), observedSearchBg)
        assertEquals(Color(0xFF333333), observedBorder)

        composeRule.onNodeWithTag("theme_toggle_button").performClick()
        composeRule.mainClock.advanceTimeBy(300)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Dark Mode").assertIsDisplayed()
        assertEquals(Color(0xFFFFFFFF), observedBackground)
    }

    @Test
    fun mainActivity_persistsAmoledDarkModeAcrossRestart_andAppliesDarkModeSystemBarIcons() {
        runBlocking {
            appContainer.themePreferencesRepository.setDarkMode(true)
        }

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                assertFalse(controller.isAppearanceLightStatusBars)
                assertFalse(controller.isAppearanceLightNavigationBars)
            }
        }
    }
}
