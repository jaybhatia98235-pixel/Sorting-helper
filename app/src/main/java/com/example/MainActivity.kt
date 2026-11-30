package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.ui.navigation.SortingHelperNavHost
import com.example.ui.theme.SortingHelperTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContainer = (application as SortingHelperApp).container

        setContent {
            SortingHelperTheme {
                SortingHelperNavHost(
                    viewModelFactory = appContainer.viewModelFactory
                )
            }
        }
    }
}
