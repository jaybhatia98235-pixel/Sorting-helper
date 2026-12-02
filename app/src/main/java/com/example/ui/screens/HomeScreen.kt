package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.domain.model.SortingList
import com.example.ui.components.PostalRecordListItem
import com.example.ui.components.UniversalSearchBar
import com.example.ui.components.VoiceSearchDialog
import com.example.ui.components.rememberVoicePermissionLauncher
import com.example.ui.theme.IndiaPostYellow
import com.example.ui.theme.SortingHelperThemeTokens
import com.example.ui.viewmodel.SearchUiState
import com.example.voice.VoiceSearchState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    searchUiState: SearchUiState,
    sortingLists: List<SortingList> = emptyList(),
    isDarkMode: Boolean = false,
    onToggleTheme: () -> Unit = {},
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onStartVoiceSearch: () -> Unit,
    onStopVoiceSearch: () -> Unit,
    onDismissVoiceOverlay: () -> Unit,
    onMicPermissionDenied: (Boolean) -> Unit,
    onDismissMicMessage: () -> Unit,
    onOpenSearchScreen: () -> Unit,
    onOpenSortingListSearch: (SortingList) -> Unit = {},
    onOpenImportScreen: () -> Unit,
    onOpenManageDataScreen: () -> Unit,
    onOpenBackupRestoreScreen: () -> Unit
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val isImeVisible = WindowInsets.isImeVisible
    var showAppInfoDialog by remember { mutableStateOf(false) }
    val themeColors = SortingHelperThemeTokens.colors

    // On Home, Back first dismisses keyboard; if inline search results are showing, Back clears search back to Home dashboard; otherwise system exits.
    BackHandler(enabled = isImeVisible || searchUiState.query.isNotBlank()) {
        if (isImeVisible) {
            keyboardController?.hide()
            focusManager.clearFocus()
        } else if (searchUiState.query.isNotBlank()) {
            focusManager.clearFocus()
            onClearQuery()
        }
    }

    val requestMicAndListen = rememberVoicePermissionLauncher(
        onPermissionGranted = onStartVoiceSearch,
        onPermissionDenied = onMicPermissionDenied
    )

    VoiceSearchDialog(
        voiceState = searchUiState.voiceState,
        onStopListening = onStopVoiceSearch,
        onRetry = requestMicAndListen,
        onDismiss = onDismissVoiceOverlay
    )

    if (showAppInfoDialog) {
        AlertDialog(
            onDismissRequest = { showAppInfoDialog = false },
            containerColor = themeColors.cardBackground,
            modifier = Modifier.testTag("app_info_dialog"),
            title = {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.app_info_developed_by),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.app_info_developer_name),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.app_info_developer_role),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    HorizontalDivider(color = themeColors.border)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.app_info_version_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(
                            R.string.app_info_version_value,
                            BuildConfig.VERSION_NAME,
                            BuildConfig.VERSION_CODE
                        ),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("app_info_version_details")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showAppInfoDialog = false },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = if (themeColors.isDark) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    ),
                    modifier = Modifier.testTag("close_app_info_button")
                ) {
                    Text("Close")
                }
            }
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_bottom_search_bar_container"),
                color = themeColors.bottomBarBackground,
                tonalElevation = 0.dp,
                shadowElevation = themeColors.barElevation
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                            )
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    HorizontalDivider(
                        color = themeColors.border
                    )
                    Column(
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .fillMaxWidth()
                            .padding(
                                start = 16.dp,
                                end = 16.dp,
                                top = 12.dp,
                                bottom = if (isImeVisible) 10.dp else 32.dp
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        UniversalSearchBar(
                            query = searchUiState.query,
                            onQueryChange = onQueryChange,
                            onSearchSubmit = onOpenSearchScreen,
                            onClear = onClearQuery,
                            onVoiceClick = requestMicAndListen,
                            isListening = searchUiState.voiceState is VoiceSearchState.Listening,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header Band extends cleanly behind the status bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_header_band")
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(themeColors.headerTopColor, themeColors.headerBottomColor)
                        )
                    )
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                        )
                    )
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineMedium,
                                color = themeColors.headerContentColor
                            )
                            Text(
                                text = stringResource(R.string.app_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = themeColors.headerSubtitleColor
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = if (themeColors.isDark) themeColors.secondarySurface else IndiaPostYellow,
                                border = if (themeColors.isDark) BorderStroke(1.dp, IndiaPostYellow.copy(alpha = 0.65f)) else null
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CloudOff,
                                        contentDescription = null,
                                        tint = if (themeColors.isDark) IndiaPostYellow else MaterialTheme.colorScheme.onSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "${searchUiState.totalRecordsInDb} Records",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (themeColors.isDark) IndiaPostYellow else MaterialTheme.colorScheme.onSecondary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(6.dp))

                            AppInfoHeaderButton(
                                onClick = { showAppInfoDialog = true }
                            )
                        }
                    }
                }
            }

            if (themeColors.isDark) {
                HorizontalDivider(thickness = 1.dp, color = themeColors.headerDividerColor)
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Friendly Microphone Permission Banner (does not block typed search)
                if (searchUiState.micPermissionMessage != null) {
                    Surface(
                        color = themeColors.cardBackground,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = searchUiState.micPermissionMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onDismissMicMessage) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Dismiss message",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (searchUiState.isSearching) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = themeColors.secondarySurface
                    )
                }

                // If user typed or spoke into the Universal Search Bar on Home, display live ranked results immediately
                if (searchUiState.query.isNotBlank()) {
                    val summary = searchUiState.summary
                    Row(
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (summary != null) {
                                "${summary.results.size} result(s) • Exact ${summary.exactCount}, Partial ${summary.partialCount}, Similar ${summary.fuzzyCount}"
                            } else {
                                "Searching…"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = onOpenSearchScreen,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = if (themeColors.isDark) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        ) {
                            Text("Full Screen")
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }

                    if (summary != null && summary.results.isEmpty() && !searchUiState.isSearching) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "No matching postal records found",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Try searching by Village Name.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        val listState = remember(summary, searchUiState.searchRevision) {
                            LazyListState(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 0)
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .weight(1f)
                                .widthIn(max = 680.dp)
                                .fillMaxWidth()
                                .testTag("home_search_results_list"),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            items(
                                items = summary?.results.orEmpty(),
                                key = { it.record.id }
                            ) { item ->
                                PostalRecordListItem(
                                    item = item,
                                    highlightQuery = searchUiState.query
                                )
                            }
                        }
                    }
                } else {
                    // Default Home Dashboard: Quick Actions Header + Theme Toggle, 4 Main Actions, Uploaded Lists & Ready Offline Card
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(max = 680.dp)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp)
                                .testTag("quick_actions_header_row"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Quick Actions",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .testTag("quick_actions_heading")
                            )

                            Spacer(modifier = Modifier.width(8.dp))

                            ThemeTogglePillButton(
                                isDarkMode = isDarkMode,
                                onToggle = onToggleTheme
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HomeActionTile(
                                title = stringResource(R.string.action_search_records),
                                subtitle = "Search by village",
                                icon = Icons.Filled.Search,
                                accentPrimary = true,
                                onClick = onOpenSearchScreen,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_action_search")
                            )
                            HomeActionTile(
                                title = stringResource(R.string.action_import_file),
                                subtitle = "PDF, OCR & Excel",
                                icon = Icons.Filled.UploadFile,
                                accentPrimary = false,
                                onClick = onOpenImportScreen,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_action_import")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HomeActionTile(
                                title = stringResource(R.string.action_manage_data),
                                subtitle = "View, edit & delete",
                                icon = Icons.Filled.EditNote,
                                accentPrimary = false,
                                onClick = onOpenManageDataScreen,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_action_manage")
                            )
                            HomeActionTile(
                                title = stringResource(R.string.action_backup_restore),
                                subtitle = "Offline JSON & CSV",
                                icon = Icons.Filled.SettingsBackupRestore,
                                accentPrimary = true,
                                onClick = onOpenBackupRestoreScreen,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_action_backup")
                            )
                        }

                        if (sortingLists.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Uploaded Sorting Lists",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )

                            sortingLists.chunked(2).forEachIndexed { rowIndex, rowLists ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    rowLists.forEachIndexed { colIndex, list ->
                                        HomeActionTile(
                                            title = list.name,
                                            subtitle = "${list.recordCount} records • Search",
                                            icon = Icons.AutoMirrored.Filled.List,
                                            accentPrimary = (rowIndex + colIndex) % 2 == 0,
                                            onClick = { onOpenSortingListSearch(list) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("home_list_tile_${list.id}")
                                        )
                                    }
                                    if (rowLists.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        if (searchUiState.totalRecordsInDb > 0) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (themeColors.isDark) {
                                        themeColors.cardBackground
                                    } else {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    }
                                ),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (themeColors.isDark) {
                                        themeColors.border
                                    } else {
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                                    }
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (themeColors.isDark) {
                                            themeColors.secondarySurface
                                        } else {
                                            MaterialTheme.colorScheme.secondary
                                        },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Filled.Search,
                                                contentDescription = null,
                                                tint = if (themeColors.isDark) {
                                                    MaterialTheme.colorScheme.secondary
                                                } else {
                                                    MaterialTheme.colorScheme.onSecondary
                                                }
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${searchUiState.totalRecordsInDb} Postal Records Ready Offline",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (themeColors.isDark) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            }
                                        )
                                        Text(
                                            text = "Type or tap the mic to search by Village Name.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (themeColors.isDark) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeTogglePillButton(
    isDarkMode: Boolean,
    onToggle: () -> Unit
) {
    val themeColors = SortingHelperThemeTokens.colors
    val labelText = if (isDarkMode) {
        stringResource(R.string.theme_toggle_light_mode)
    } else {
        stringResource(R.string.theme_toggle_dark_mode)
    }
    val actionDescription = if (isDarkMode) {
        stringResource(R.string.cd_switch_to_light_mode)
    } else {
        stringResource(R.string.cd_switch_to_dark_mode)
    }

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { contentDescription = actionDescription }
            .testTag("theme_toggle_button"),
        contentAlignment = Alignment.CenterEnd
    ) {
        Surface(
            shape = CircleShape,
            color = themeColors.themeToggleBg,
            border = BorderStroke(1.dp, themeColors.themeToggleBorder),
            shadowElevation = 0.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (isDarkMode) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                    contentDescription = null,
                    tint = themeColors.themeToggleIconTint,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = labelText,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = themeColors.themeToggleText,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun HomeActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentPrimary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val themeColors = SortingHelperThemeTokens.colors
    Card(
        onClick = onClick,
        modifier = modifier.height(112.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = themeColors.cardBackground),
        elevation = CardDefaults.cardElevation(defaultElevation = themeColors.cardElevation),
        border = BorderStroke(1.dp, themeColors.border)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (accentPrimary) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                },
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (accentPrimary) {
                            if (themeColors.isDark) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
                        } else {
                            if (themeColors.isDark) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AppInfoHeaderButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val buttonShape = RoundedCornerShape(8.dp)
    val labelText = stringResource(R.string.action_app_info)
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .testTag("home_app_info_button"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = buttonShape,
            color = IndiaPostYellow,
            border = BorderStroke(1.25.dp, Color.Black),
            shadowElevation = 3.dp,
            tonalElevation = 0.dp
        ) {
            Row(
                modifier = Modifier
                    .indication(
                        interactionSource = interactionSource,
                        indication = ripple(color = Color.Black)
                    )
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                AppInfoCircleIcon(modifier = Modifier.size(16.dp))
                Text(
                    text = labelText,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.Black,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun AppInfoCircleIcon(modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .clip(CircleShape)
            .background(Color.Black)
    ) {
        val centerX = size.width * 0.5f
        val minDim = size.minDimension

        // Dot of lowercase "i"
        drawCircle(
            color = Color.White,
            radius = minDim * 0.095f,
            center = Offset(x = centerX, y = size.height * 0.27f)
        )

        // Stem of lowercase "i"
        val stemWidth = minDim * 0.165f
        val stemTop = size.height * 0.42f
        val stemBottom = size.height * 0.77f
        val corner = CornerRadius(stemWidth * 0.45f, stemWidth * 0.45f)
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(x = centerX - stemWidth / 2f, y = stemTop),
            size = Size(width = stemWidth, height = stemBottom - stemTop),
            cornerRadius = corner
        )
    }
}
