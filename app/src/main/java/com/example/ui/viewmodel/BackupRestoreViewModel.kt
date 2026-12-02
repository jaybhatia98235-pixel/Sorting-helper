package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.importexport.BackupRestoreManager
import com.example.data.repository.PostalRepository
import com.example.domain.model.BackupFormat
import com.example.domain.model.RestorePreview
import com.example.domain.model.SortingList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BackupRestoreUiState(
    val selectedExportListId: Long? = null,
    val isBusy: Boolean = false,
    val busyMessage: String = "",
    val restorePreview: RestorePreview? = null,
    val statusMessage: String? = null,
    val isError: Boolean = false
)

class BackupRestoreViewModel(
    private val appContext: Context,
    private val repository: PostalRepository,
    private val backupRestoreManager: BackupRestoreManager
) : ViewModel() {

    val recordCount: StateFlow<Int> = repository.recordCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val sortingLists: StateFlow<List<SortingList>> = repository.sortingLists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(BackupRestoreUiState())
    val uiState: StateFlow<BackupRestoreUiState> = _uiState.asStateFlow()

    fun selectExportList(listId: Long?) {
        _uiState.update {
            it.copy(
                selectedExportListId = listId,
                statusMessage = null,
                isError = false
            )
        }
    }

    fun exportBackup(
        uri: Uri,
        format: BackupFormat,
        listId: Long? = _uiState.value.selectedExportListId
    ) {
        viewModelScope.launch {
            val selectedScopeId = listId
            _uiState.update {
                it.copy(
                    isBusy = true,
                    busyMessage = "Exporting ${format.name} backup…",
                    statusMessage = null,
                    isError = false
                )
            }
            val listGroups = repository.getSortingListsBackupSnapshot(selectedScopeId)
            if (listGroups.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = "",
                        statusMessage = if (selectedScopeId != null) {
                            "Selected sorting list has no records to export."
                        } else {
                            "Database is empty. Add or import records before exporting."
                        },
                        isError = true
                    )
                }
                return@launch
            }

            val result = when (format) {
                BackupFormat.JSON -> backupRestoreManager.exportJson(uri, listGroups)
                BackupFormat.CSV -> backupRestoreManager.exportCsv(uri, listGroups)
            }

            result.fold(
                onSuccess = { (exportedListCount, exportedRecordCount) ->
                    val message = if (exportedListCount == 1) {
                        "Successfully exported $exportedRecordCount records from \"${listGroups.first().list.name}\" to ${format.name}."
                    } else {
                        "Successfully exported $exportedRecordCount records across $exportedListCount sorting lists to ${format.name}."
                    }
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyMessage = "",
                            statusMessage = message,
                            isError = false
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyMessage = "",
                            statusMessage = error.localizedMessage ?: "Export failed.",
                            isError = true
                        )
                    }
                }
            )
        }
    }

    fun inspectRestoreUri(uri: Uri) {
        val fileName = resolveFileName(uri)
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    busyMessage = "Validating \"$fileName\"…",
                    statusMessage = null,
                    isError = false
                )
            }
            val existingKeysByListName = repository.getExistingDedupKeysByListName()
            val result = backupRestoreManager.inspectBackupFile(uri, fileName, existingKeysByListName)

            result.fold(
                onSuccess = { preview ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyMessage = "",
                            restorePreview = preview,
                            statusMessage = null,
                            isError = false
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyMessage = "",
                            statusMessage = error.localizedMessage ?: "Invalid backup file.",
                            isError = true
                        )
                    }
                }
            )
        }
    }

    fun confirmRestoreMerge() {
        val preview = _uiState.value.restorePreview ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Merging list-wise backup records…") }
            try {
                val summary = repository.mergeListGroups(preview.listGroups)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = "",
                        restorePreview = null,
                        statusMessage = "Restore complete: added ${summary.addedCount} new records across ${preview.listGroups.size} sorting list(s), skipped ${summary.skippedDuplicateCount} duplicates.",
                        isError = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = "",
                        restorePreview = preview,
                        statusMessage = "Restore failed: ${e.localizedMessage ?: "Database error"}",
                        isError = true
                    )
                }
            }
        }
    }

    fun confirmRestoreReplace() {
        val preview = _uiState.value.restorePreview ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Restoring sorting lists…") }
            try {
                val (listCount, recordCount) = repository.replaceWithListGroups(preview.listGroups)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = "",
                        restorePreview = null,
                        statusMessage = "Database restored with $recordCount records across $listCount sorting list(s) from \"${preview.fileName}\".",
                        isError = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = "",
                        restorePreview = preview,
                        statusMessage = "Restore failed: ${e.localizedMessage ?: "Database error"}",
                        isError = true
                    )
                }
            }
        }
    }

    fun dismissRestorePreview() {
        _uiState.update { it.copy(restorePreview = null) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null, isError = false) }
    }

    private fun resolveFileName(uri: Uri): String {
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "backup_file"
    }
}
