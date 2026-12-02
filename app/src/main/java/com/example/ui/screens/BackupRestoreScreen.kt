package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.SortingList
import com.example.ui.components.SortingHelperTopAppBar
import com.example.ui.theme.SortingHelperThemeTokens
import com.example.ui.viewmodel.BackupRestoreUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BackupRestoreScreen(
    recordCount: Int,
    sortingLists: List<SortingList> = emptyList(),
    uiState: BackupRestoreUiState,
    onSelectExportList: (Long?) -> Unit = {},
    onExportJson: (Uri) -> Unit,
    onExportCsv: (Uri) -> Unit,
    onSelectRestoreFile: (Uri) -> Unit,
    onConfirmRestoreMerge: () -> Unit,
    onConfirmRestoreReplace: () -> Unit,
    onDismissRestorePreview: () -> Unit,
    onClearStatusMessage: () -> Unit,
    onNavigateBack: () -> Unit
) {
    var showReplaceDialog by remember { mutableStateOf(false) }

    val jsonExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportJson(uri)
    }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) onExportCsv(uri)
    }

    val restoreFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onSelectRestoreFile(uri)
    }

    val timestamp = remember {
        SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
    }

    val selectedList = remember(sortingLists, uiState.selectedExportListId) {
        uiState.selectedExportListId?.let { id -> sortingLists.firstOrNull { it.id == id } }
    }
    val effectiveExportCount = selectedList?.recordCount ?: recordCount
    val suggestedBaseName = remember(selectedList, timestamp) {
        if (selectedList != null) {
            val safe = selectedList.name
                .replace(Regex("""[^A-Za-z0-9._-]+"""), "_")
                .trim('_')
                .ifBlank { "sorting_list" }
            "${safe}_backup_$timestamp"
        } else {
            "sorting_helper_lists_backup_$timestamp"
        }
    }

    val themeColors = SortingHelperThemeTokens.colors
    val preview = uiState.restorePreview
    if (showReplaceDialog && preview != null) {
        AlertDialog(
            onDismissRequest = { showReplaceDialog = false },
            containerColor = themeColors.cardBackground,
            title = { Text("Replace Existing Database?") },
            text = {
                Text(
                    "This will permanently delete all $recordCount existing record(s) and replace them with ${preview.parsedRecords.size} record(s) across ${preview.listGroups.size} sorting list(s) from \"${preview.fileName}\"."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showReplaceDialog = false
                        onConfirmRestoreReplace()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Replace All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReplaceDialog = false }) {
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
                title = { Text("Backup & Restore", color = themeColors.headerContentColor) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = themeColors.headerContentColor
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (uiState.isBusy) {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(uiState.busyMessage, style = MaterialTheme.typography.titleSmall)
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = themeColors.secondarySurface
                            )
                        }
                    }
                }

                if (uiState.statusMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (uiState.isError) MaterialTheme.colorScheme.primaryContainer else themeColors.statusGreenBg,
                        border = BorderStroke(
                            1.dp,
                            if (uiState.isError) MaterialTheme.colorScheme.primary else themeColors.statusGreenFg
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (uiState.isError) Icons.Filled.ErrorOutline else Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = if (uiState.isError) MaterialTheme.colorScheme.primary else themeColors.statusGreenFg
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = uiState.statusMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (uiState.isError) MaterialTheme.colorScheme.onPrimaryContainer else themeColors.statusGreenFg,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onClearStatusMessage) {
                                Text("OK")
                            }
                        }
                    }
                }

                // Restore Preview Card (shown after selecting & validating a backup file)
                if (preview != null) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (themeColors.isDark) {
                                themeColors.cardBackground
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            }
                        ),
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary),
                        modifier = Modifier.testTag("restore_preview_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Restore Preview (${preview.format.name})",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (themeColors.isDark) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                }
                            )
                            Text(
                                text = "File: ${preview.fileName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (themeColors.isDark) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                            PreviewStatRow("Sorting Lists in File", "${preview.listGroups.size}")
                            PreviewStatRow("Valid Records in File", "${preview.parsedRecords.size}")
                            PreviewStatRow("New Unique Records", "${preview.uniqueNewCount}")
                            PreviewStatRow("Duplicates in Matching Lists", "${preview.duplicateInDbCount}")
                            if (preview.duplicateInFileCount > 0) {
                                PreviewStatRow("Duplicates Inside File", "${preview.duplicateInFileCount}")
                            }
                            if (preview.invalidRowsSkipped > 0) {
                                PreviewStatRow("Invalid Rows Skipped", "${preview.invalidRowsSkipped}")
                            }
                            if (preview.listGroups.isNotEmpty()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                                Text(
                                    text = "Included Sorting Lists:",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (themeColors.isDark) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    }
                                )
                                preview.listGroups.forEach { group ->
                                    PreviewStatRow(
                                        label = "• ${group.listName}",
                                        value = "${group.records.size} (${group.newCount} new)"
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showReplaceDialog = true },
                                    enabled = !uiState.isBusy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("restore_replace_all_button")
                                ) {
                                    Text("Replace All")
                                }
                                Button(
                                    onClick = onConfirmRestoreMerge,
                                    enabled = !uiState.isBusy,
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("restore_merge_new_button")
                                ) {
                                    Text("Merge New")
                                }
                            }
                            TextButton(
                                onClick = onDismissRestorePreview,
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("Cancel Restore")
                            }
                        }
                    }
                }

                // Export / Backup Card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Export Offline Backup",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (sortingLists.isNotEmpty()) {
                                        "$recordCount local record(s) across ${sortingLists.size} sorting list(s)"
                                    } else {
                                        "$recordCount local postal record(s) ready to export"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (sortingLists.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Select Sorting List to Back Up",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = selectedList == null,
                                        onClick = { onSelectExportList(null) },
                                        label = {
                                            Text(
                                                text = "All Lists (${sortingLists.size})",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ),
                                        modifier = Modifier.testTag("backup_scope_all")
                                    )
                                    sortingLists.forEach { list ->
                                        FilterChip(
                                            selected = selectedList?.id == list.id,
                                            onClick = { onSelectExportList(list.id) },
                                            label = {
                                                Text(
                                                    text = "${list.name} (${list.recordCount})",
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                            ),
                                            modifier = Modifier.testTag("backup_scope_list_${list.id}")
                                        )
                                    }
                                }
                                Text(
                                    text = if (selectedList == null) {
                                        "Each uploaded sorting list is backed up separately inside the file instead of merging into one list."
                                    } else {
                                        "Backs up only records belonging to \"${selectedList.name}\" (${selectedList.recordCount} records)."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { jsonExportLauncher.launch("$suggestedBaseName.json") },
                                enabled = !uiState.isBusy && effectiveExportCount > 0,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("export_json_button")
                            ) {
                                Text("Export JSON")
                            }
                            OutlinedButton(
                                onClick = { csvExportLauncher.launch("$suggestedBaseName.csv") },
                                enabled = !uiState.isBusy && effectiveExportCount > 0,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("export_csv_button")
                            ) {
                                Text("Export CSV")
                            }
                        }
                    }
                }

                // Restore Card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Restore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Restore From Backup",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Restores sorting lists and records from JSON or CSV files with duplicate detection.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Button(
                            onClick = {
                                restoreFilePicker.launch(
                                    arrayOf(
                                        "application/json",
                                        "text/csv",
                                        "text/comma-separated-values",
                                        "text/plain",
                                        "*/*"
                                    )
                                )
                            },
                            enabled = !uiState.isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("select_restore_file_button")
                        ) {
                            Text("Select JSON or CSV Backup")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewStatRow(label: String, value: String) {
    val themeColors = SortingHelperThemeTokens.colors
    val rowColor = if (themeColors.isDark) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = rowColor,
            modifier = Modifier.weight(1f, fill = false),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = rowColor
        )
    }
}
