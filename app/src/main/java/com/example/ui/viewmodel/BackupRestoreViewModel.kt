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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BackupRestoreUiState(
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

    private val _uiState = MutableStateFlow(BackupRestoreUiState())
    val uiState: StateFlow<BackupRestoreUiState> = _uiState.asStateFlow()

    fun exportBackup(uri: Uri, format: BackupFormat) {
        viewModelScope.launch {
            _uiState.value = BackupRestoreUiState(
                isBusy = true,
                busyMessage = "Exporting ${format.name} backup…"
            )
            val records = repository.getAllRecordsSnapshot()
            if (records.isEmpty()) {
                _uiState.value = BackupRestoreUiState(
                    statusMessage = "Database is empty. Add or import records before exporting.",
                    isError = true
                )
                return@launch
            }

            val result = when (format) {
                BackupFormat.JSON -> backupRestoreManager.exportJson(uri, records)
                BackupFormat.CSV -> backupRestoreManager.exportCsv(uri, records)
            }

            result.fold(
                onSuccess = { count ->
                    _uiState.value = BackupRestoreUiState(
                        statusMessage = "Successfully exported $count records to ${format.name}.",
                        isError = false
                    )
                },
                onFailure = { error ->
                    _uiState.value = BackupRestoreUiState(
                        statusMessage = error.localizedMessage ?: "Export failed.",
                        isError = true
                    )
                }
            )
        }
    }

    fun inspectRestoreUri(uri: Uri) {
        val fileName = resolveFileName(uri)
        viewModelScope.launch {
            _uiState.value = BackupRestoreUiState(
                isBusy = true,
                busyMessage = "Validating \"$fileName\"…"
            )
            val existingKeys = repository.getExistingDedupKeys()
            val result = backupRestoreManager.inspectBackupFile(uri, fileName, existingKeys)

            result.fold(
                onSuccess = { preview ->
                    _uiState.value = BackupRestoreUiState(restorePreview = preview)
                },
                onFailure = { error ->
                    _uiState.value = BackupRestoreUiState(
                        statusMessage = error.localizedMessage ?: "Invalid backup file.",
                        isError = true
                    )
                }
            )
        }
    }

    fun confirmRestoreMerge() {
        val preview = _uiState.value.restorePreview ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true, busyMessage = "Merging backup records…")
            try {
                val summary = repository.mergeRecords(preview.parsedRecords)
                _uiState.value = BackupRestoreUiState(
                    statusMessage = "Restore complete: added ${summary.addedCount} new records, skipped ${summary.skippedDuplicateCount} duplicates.",
                    isError = false
                )
            } catch (e: Exception) {
                _uiState.value = BackupRestoreUiState(
                    restorePreview = preview,
                    statusMessage = "Restore failed: ${e.localizedMessage ?: "Database error"}",
                    isError = true
                )
            }
        }
    }

    fun confirmRestoreReplace() {
        val preview = _uiState.value.restorePreview ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true, busyMessage = "Replacing existing database…")
            try {
                val count = repository.replaceWithRecords(preview.parsedRecords)
                _uiState.value = BackupRestoreUiState(
                    statusMessage = "Database restored with $count records from \"${preview.fileName}\".",
                    isError = false
                )
            } catch (e: Exception) {
                _uiState.value = BackupRestoreUiState(
                    restorePreview = preview,
                    statusMessage = "Restore failed: ${e.localizedMessage ?: "Database error"}",
                    isError = true
                )
            }
        }
    }

    fun dismissRestorePreview() {
        _uiState.value = _uiState.value.copy(restorePreview = null)
    }

    fun clearStatusMessage() {
        _uiState.value = _uiState.value.copy(statusMessage = null, isError = false)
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
