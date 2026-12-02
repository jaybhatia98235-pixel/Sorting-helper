package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.PostalRecordListItem
import com.example.ui.components.SortingHelperTopAppBar
import com.example.ui.components.UniversalSearchBar
import com.example.ui.components.VoiceSearchDialog
import com.example.ui.components.rememberVoicePermissionLauncher
import com.example.ui.theme.SortingHelperThemeTokens
import com.example.ui.viewmodel.SearchUiState
import com.example.voice.VoiceSearchState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ListSearchScreen(
    listName: String,
    searchUiState: SearchUiState,
    onQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onClearQuery: () -> Unit,
    onStartVoiceSearch: () -> Unit,
    onStopVoiceSearch: () -> Unit,
    onDismissVoiceOverlay: () -> Unit,
    onMicPermissionDenied: (Boolean) -> Unit,
    onDismissMicMessage: () -> Unit,
    onRenameList: ((String) -> Unit)? = null,
    onUpdateListData: (() -> Unit)? = null,
    onDeleteList: (() -> Unit)? = null,
    onNavigateBack: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val isImeVisible = WindowInsets.isImeVisible
    var hasNavigatedBack by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val themeColors = SortingHelperThemeTokens.colors

    val navigateBackSafely = remember(onNavigateBack, keyboardController, focusManager) {
        {
            if (!hasNavigatedBack) {
                hasNavigatedBack = true
                keyboardController?.hide()
                focusManager.clearFocus()
                onNavigateBack()
            }
        }
    }

    BackHandler(enabled = !hasNavigatedBack) {
        if (isImeVisible) {
            keyboardController?.hide()
            focusManager.clearFocus()
        } else {
            navigateBackSafely()
        }
    }

    val requestMicAndListen = rememberVoicePermissionLauncher(
        onPermissionGranted = onStartVoiceSearch,
        onPermissionDenied = onMicPermissionDenied
    )

    LaunchedEffect(Unit) {
        if (searchUiState.query.isBlank()) {
            try {
                focusRequester.requestFocus()
            } catch (_: Exception) {
            }
        }
    }

    VoiceSearchDialog(
        voiceState = searchUiState.voiceState,
        onStopListening = onStopVoiceSearch,
        onRetry = requestMicAndListen,
        onDismiss = onDismissVoiceOverlay
    )

    if (showRenameDialog && onRenameList != null) {
        var editedName by remember(listName) { mutableStateOf(listName) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = themeColors.cardBackground,
            title = { Text("Rename Sorting List") },
            text = {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = { editedName = it },
                    label = { Text("List Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_list_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameList(editedName)
                        showRenameDialog = false
                    },
                    enabled = editedName.isNotBlank()
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteConfirm && onDeleteList != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = themeColors.cardBackground,
            title = { Text("Delete Sorting List?") },
            text = {
                Text(
                    "This will permanently delete \"$listName\" and all ${searchUiState.totalRecordsInDb} record(s) belonging to it."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteList()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_list_button")
                ) {
                    Text("Delete List")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SortingHelperTopAppBar(
                title = {
                    Column {
                        Text(
                            text = listName.ifBlank { "List Search" },
                            style = MaterialTheme.typography.titleLarge,
                            color = themeColors.headerContentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${searchUiState.totalRecordsInDb} records in this list",
                            style = MaterialTheme.typography.bodySmall,
                            color = themeColors.headerSubtitleColor
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = navigateBackSafely,
                        modifier = Modifier.testTag("list_search_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = themeColors.headerContentColor
                        )
                    }
                },
                actions = {
                    if (onRenameList != null || onUpdateListData != null || onDeleteList != null) {
                        Box {
                            IconButton(
                                onClick = { showMenu = true },
                                modifier = Modifier.testTag("list_search_options_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = "List options",
                                    tint = themeColors.headerContentColor
                                )
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                                containerColor = themeColors.cardBackground
                            ) {
                                if (onRenameList != null) {
                                    DropdownMenuItem(
                                        text = { Text("Rename List") },
                                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                        onClick = {
                                            showMenu = false
                                            showRenameDialog = true
                                        }
                                    )
                                }
                                if (onUpdateListData != null) {
                                    DropdownMenuItem(
                                        text = { Text("Update / Replace File") },
                                        leadingIcon = { Icon(Icons.Filled.UploadFile, contentDescription = null) },
                                        onClick = {
                                            showMenu = false
                                            onUpdateListData()
                                        }
                                    )
                                }
                                if (onDeleteList != null) {
                                    DropdownMenuItem(
                                        text = { Text("Delete List", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Filled.Delete,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        onClick = {
                                            showMenu = false
                                            showDeleteConfirm = true
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("list_bottom_search_bar_container"),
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
                                bottom = if (isImeVisible) 10.dp else 28.dp
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        UniversalSearchBar(
                            query = searchUiState.query,
                            onQueryChange = onQueryChange,
                            onSearchSubmit = onSearchSubmit,
                            onClear = onClearQuery,
                            onVoiceClick = requestMicAndListen,
                            focusRequester = focusRequester,
                            isListening = searchUiState.voiceState is VoiceSearchState.Listening,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = "Searching Village Name inside \"$listName\"",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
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
            if (searchUiState.micPermissionMessage != null) {
                Surface(
                    color = themeColors.cardBackground,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Info,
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
                            Icon(Icons.Filled.Close, contentDescription = "Dismiss")
                        }
                    }
                }
            }

            if (searchUiState.isSearching) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = themeColors.secondarySurface
                )
            }

            if (searchUiState.query.isBlank()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        Text(
                            text = "Search within ${listName.ifBlank { "this list" }}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Exact matches appear first, followed by partial and similar spelling matches. Results come only from this list.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                val summary = searchUiState.summary
                if (summary != null) {
                    Surface(
                        color = themeColors.secondarySurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .widthIn(max = 680.dp)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${summary.results.size} match(es) found",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Exact: ${summary.exactCount} • Partial: ${summary.partialCount} • Similar: ${summary.fuzzyCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (summary.results.isEmpty() && !searchUiState.isSearching) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .widthIn(max = 680.dp)
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "No results in \"$listName\" for \"${searchUiState.query}\"",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Check spelling or try another Village Name.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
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
                                .testTag("list_search_results_list"),
                            contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp)
                        ) {
                            items(
                                items = summary.results,
                                key = { it.record.id }
                            ) { item ->
                                PostalRecordListItem(
                                    item = item,
                                    highlightQuery = searchUiState.query
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
