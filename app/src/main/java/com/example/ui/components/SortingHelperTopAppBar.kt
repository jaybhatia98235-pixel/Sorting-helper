package com.example.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.example.ui.theme.SortingHelperThemeTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SortingHelperTopAppBar(
    title: @Composable () -> Unit,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {}
) {
    val themeColors = SortingHelperThemeTokens.colors
    val containerColor = if (themeColors.isDark) {
        themeColors.mainBackground
    } else {
        MaterialTheme.colorScheme.primary
    }
    val contentColor = themeColors.headerContentColor

    Column {
        TopAppBar(
            title = title,
            navigationIcon = navigationIcon,
            actions = actions,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = containerColor,
                scrolledContainerColor = containerColor,
                titleContentColor = contentColor,
                navigationIconContentColor = contentColor,
                actionIconContentColor = contentColor
            )
        )
        if (themeColors.isDark) {
            HorizontalDivider(thickness = 1.dp, color = themeColors.border)
        }
    }
}
