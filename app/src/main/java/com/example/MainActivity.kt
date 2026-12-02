package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.navigation.SortingHelperNavHost
import com.example.ui.theme.SortingHelperTheme
import com.example.ui.viewmodel.ThemeViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val appContainer = (application as SortingHelperApp).container
        val persistedDarkMode = runBlocking {
            appContainer.themePreferencesRepository.isDarkMode.first()
        }
        val themeViewModel = ViewModelProvider(
            this,
            appContainer.viewModelFactory
        )[ThemeViewModel::class.java]
        themeViewModel.setDarkMode(persistedDarkMode)

        applySystemBarAppearance(isDarkMode = persistedDarkMode)

        setContent {
            val isDarkMode by themeViewModel.isDarkMode.collectAsStateWithLifecycle()

            LaunchedEffect(isDarkMode) {
                applySystemBarAppearance(isDarkMode = isDarkMode)
            }

            SortingHelperTheme(darkTheme = isDarkMode) {
                SortingHelperNavHost(
                    viewModelFactory = appContainer.viewModelFactory,
                    themeViewModel = themeViewModel
                )
            }
        }
    }

    private fun applySystemBarAppearance(isDarkMode: Boolean) {
        if (isDarkMode) {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(Color.BLACK),
                navigationBarStyle = SystemBarStyle.dark(Color.BLACK)
            )
        } else {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.light(
                    Color.TRANSPARENT,
                    Color.argb(0x80, 0x1B, 0x1B, 0x1B)
                )
            )
        }
    }
}
