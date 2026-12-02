package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.WarningAmber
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.ImportSourceType
import com.example.domain.model.ImportedRecordDraft
import com.example.domain.model.SortingList
import com.example.ui.components.SortingHelperTopAppBar
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.SortingHelperThemeTokens
import com.example.ui.viewmodel.ImportTargetMode
import com.example.ui.viewmodel.ImportUiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ImportPreviewScreen(
    uiState: ImportUiState,
    availableLists: List<SortingList>,
    existingDbCount: Int,
    onSetTargetMode: (ImportTargetMode) -> Unit,
    onNewListNameChange: (String) -> Unit,
    onSelectExistingList: (Long) -> Unit,
    onToggleNeedsReviewFilter: () -> Unit,
    onUpdateDraft: (Long, String, String, String, String, String) -> Unit,
    onDeleteDraft: (Long) -> Unit,
    onSaveAsNewList: () -> Unit,
    onReplaceExistingData: () -> Unit,
    onMergeWithExistingData: () -> Unit,
    onDoneToHome: () -> Unit,
    onOpenSearch: (Long?) -> Unit,
    onNavigateBack: () -> Unit
) {
    var editingDraft by remember { mutableStateOf<ImportedRecordDraft?>(null) }
    var showReplaceConfirmDialog by remember { mutableStateOf(false) }
    val themeColors = SortingHelperThemeTokens.colors

    editingDraft?.let { draft ->
        EditDraftDialog(
            draft = draft,
            onDismiss = { editingDraft = null },
            onSave = { v, dpo, ao, dist, pin ->
                onUpdateDraft(draft.draftId, v, dpo, ao, dist, pin)
                editingDraft = null
            }
        )
    }

    if (showReplaceConfirmDialog && uiState is ImportUiState.PreviewReady) {
        val targetList = availableLists.firstOrNull { it.id == uiState.selectedListId }
        val targetListName = targetList?.name ?: "Selected List"
        val targetListCount = targetList?.recordCount ?: existingDbCount
        AlertDialog(
            onDismissRequest = { showReplaceConfirmDialog = false },
            containerColor = themeColors.cardBackground,
            title = { Text("Replace List Data?") },
            text = {
                Text(
                    "This will replace all $targetListCount existing record(s) in \"$targetListName\" with ${uiState.drafts.size} record(s) from this import. Other sorting lists will not be affected."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showReplaceConfirmDialog = false
                        onReplaceExistingData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Replace List")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReplaceConfirmDialog = false }) {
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
                title = { Text("Import Preview", color = themeColors.headerContentColor) },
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
        },
        bottomBar = {
            if (uiState is ImportUiState.PreviewReady) {
                Surface(
                    shadowElevation = themeColors.barElevation,
                    color = themeColors.bottomBarBackground,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        HorizontalDivider(color = themeColors.border)
                        Spacer(modifier = Modifier.height(10.dp))
                        if (uiState.targetMode == ImportTargetMode.CREATE_NEW) {
                            Text(
                                text = "Save ${uiState.drafts.size} record(s) as a separate sorting list",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = onSaveAsNewList,
                                enabled = !uiState.isSaving && uiState.drafts.isNotEmpty() && uiState.newListName.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .widthIn(max = 680.dp)
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("save_new_list_button")
                            ) {
                                Text("Save as New List")
                            }
                        } else {
                            val selectedName = availableLists.firstOrNull { it.id == uiState.selectedListId }?.name ?: "Selected List"
                            Text(
                                text = "Update \"$selectedName\" with ${uiState.drafts.size} record(s)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .widthIn(max = 680.dp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showReplaceConfirmDialog = true },
                                    enabled = !uiState.isSaving && uiState.drafts.isNotEmpty() && uiState.selectedListId != null,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("replace_existing_button")
                                ) {
                                    Text("Replace List")
                                }
                                Button(
                                    onClick = onMergeWithExistingData,
                                    enabled = !uiState.isSaving && uiState.drafts.isNotEmpty() && uiState.selectedListId != null,
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("merge_existing_button")
                                ) {
                                    Text("Merge Into List")
                                }
                            }
                        }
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
            when (uiState) {
                is ImportUiState.PreviewReady -> {
                    val displayedDrafts = if (uiState.showOnlyNeedsReview) {
                        uiState.drafts.filter { it.isSuspicious }
                    } else {
                        uiState.drafts
                    }

                    if (uiState.isSaving) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = themeColors.secondarySurface
                        )
                    }

                    // Summary Header
                    Surface(
                        color = themeColors.secondarySurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 680.dp)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = uiState.fileName,
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.secondary
                                ) {
                                    Text(
                                        text = sourceTypeLabel(uiState.sourceType),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSecondary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Extracted: ${uiState.drafts.size} • Clean: ${uiState.cleanCount} • Review: ${uiState.suspiciousCount}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (uiState.suspiciousCount > 0) {
                                    FilterChip(
                                        selected = uiState.showOnlyNeedsReview,
                                        onClick = onToggleNeedsReviewFilter,
                                        label = { Text("Needs Review (${uiState.suspiciousCount})") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = themeColors.statusAmberBg,
                                            selectedLabelColor = themeColors.statusAmberFg
                                        )
                                    )
                                }
                            }

                            if (uiState.errorMessage != null) {
                                Text(
                                    text = uiState.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    // Destination Sorting List Selector
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Destination Sorting List",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FilterChip(
                                    selected = uiState.targetMode == ImportTargetMode.CREATE_NEW,
                                    onClick = { onSetTargetMode(ImportTargetMode.CREATE_NEW) },
                                    label = { Text("Create New List") },
                                    modifier = Modifier.testTag("target_mode_new_list")
                                )
                                FilterChip(
                                    selected = uiState.targetMode == ImportTargetMode.EXISTING_LIST,
                                    onClick = { onSetTargetMode(ImportTargetMode.EXISTING_LIST) },
                                    enabled = availableLists.isNotEmpty(),
                                    label = { Text("Add / Replace Existing List") },
                                    modifier = Modifier.testTag("target_mode_existing_list")
                                )
                            }

                            if (uiState.targetMode == ImportTargetMode.CREATE_NEW) {
                                OutlinedTextField(
                                    value = uiState.newListName,
                                    onValueChange = onNewListNameChange,
                                    label = { Text("New List Name (e.g. Ratlam District)") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("new_list_name_input")
                                )
                            } else if (availableLists.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    availableLists.forEach { list ->
                                        FilterChip(
                                            selected = uiState.selectedListId == list.id,
                                            onClick = { onSelectExistingList(list.id) },
                                            label = { Text("${list.name} (${list.recordCount})") },
                                            modifier = Modifier.testTag("select_existing_list_${list.id}")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (displayedDrafts.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = if (uiState.drafts.isEmpty()) {
                                    "All preview records were removed."
                                } else {
                                    "No records need review!"
                                },
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .widthIn(max = 680.dp)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(vertical = 8.dp)
                        ) {
                            items(
                                items = displayedDrafts,
                                key = { it.draftId }
                            ) { draft ->
                                ImportPreviewRow(
                                    draft = draft,
                                    onEdit = { editingDraft = draft },
                                    onDelete = { onDeleteDraft(draft.draftId) }
                                )
                            }
                        }
                    }
                }

                is ImportUiState.Completed -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(max = 600.dp)
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = themeColors.statusGreenBg,
                            modifier = Modifier.size(72.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = themeColors.statusGreenFg,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = uiState.title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = uiState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Button(
                            onClick = { onOpenSearch(uiState.savedListId) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("completed_open_search_button")
                        ) {
                            Text(
                                if (uiState.savedListName.isNotBlank()) {
                                    "Search \"${uiState.savedListName}\""
                                } else {
                                    "Search Records Now"
                                }
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onDoneToHome,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text("Back to Home")
                        }
                    }
                }

                else -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("No active import preview.", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = onNavigateBack) {
                            Text("Go to Import")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportPreviewRow(
    draft: ImportedRecordDraft,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val themeColors = SortingHelperThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (draft.isSuspicious) themeColors.statusAmberBg else themeColors.cardBackground
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            border = BorderStroke(
                width = 1.dp,
                color = if (draft.isSuspicious) themeColors.statusAmberFg else themeColors.border
            )
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (draft.isSuspicious && !draft.issueNote.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = themeColors.statusAmberFg,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = draft.issueNote,
                            style = MaterialTheme.typography.labelMedium,
                            color = themeColors.statusAmberFg
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = draft.villageName.ifBlank { "(Missing Village)" },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = draft.pinCode.ifBlank { "NO PIN" },
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Delivery PO: ${draft.deliveryPostOffice.ifBlank { "—" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Account Office: ${draft.accountOffice.ifBlank { "—" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "District: ${draft.district.ifBlank { "—" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onEdit,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Edit")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Delete")
                    }
                }
            }
        }
    }
}

@Composable
private fun EditDraftDialog(
    draft: ImportedRecordDraft,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String) -> Unit
) {
    var village by remember(draft.draftId) { mutableStateOf(draft.villageName) }
    var deliveryPo by remember(draft.draftId) { mutableStateOf(draft.deliveryPostOffice) }
    var accountOffice by remember(draft.draftId) { mutableStateOf(draft.accountOffice) }
    var district by remember(draft.draftId) { mutableStateOf(draft.district) }
    var pinCode by remember(draft.draftId) { mutableStateOf(draft.pinCode) }

    val themeColors = SortingHelperThemeTokens.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = themeColors.cardBackground,
        title = { Text("Edit Extracted Record") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = village,
                    onValueChange = { village = it },
                    label = { Text("Village Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = deliveryPo,
                    onValueChange = { deliveryPo = it },
                    label = { Text("Delivery Post Office") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = accountOffice,
                    onValueChange = { accountOffice = it },
                    label = { Text("Account Office") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = district,
                    onValueChange = { district = it },
                    label = { Text("District") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pinCode,
                    onValueChange = { pinCode = it },
                    label = { Text("PIN Code") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(village, deliveryPo, accountOffice, district, pinCode) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun sourceTypeLabel(sourceType: ImportSourceType): String = when (sourceType) {
    ImportSourceType.PDF_TEXT -> "PDF Text"
    ImportSourceType.PDF_OCR -> "PDF OCR"
    ImportSourceType.PDF_HYBRID -> "PDF Hybrid"
    ImportSourceType.EXCEL_XLSX -> "Excel .xlsx"
    ImportSourceType.EXCEL_XLS -> "Excel .xls"
}
