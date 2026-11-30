package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.importexport.ExcelImportProcessor
import com.example.data.importexport.PdfImportProcessor
import com.example.data.importexport.PdfOcrLanguageMode
import com.example.data.repository.PostalRepository
import com.example.domain.model.ImportExtractionResult
import com.example.domain.model.ImportProgress
import com.example.domain.model.ImportSourceType
import com.example.domain.model.ImportedRecordDraft
import com.example.domain.model.SortingList
import com.example.domain.normalizer.PostalNormalizer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class ImportTargetMode {
    CREATE_NEW,
    EXISTING_LIST
}

sealed interface ImportUiState {
    data object Idle : ImportUiState

    data class Processing(
        val fileName: String,
        val progress: ImportProgress
    ) : ImportUiState

    data class PreviewReady(
        val fileName: String,
        val sourceType: ImportSourceType,
        val pagesProcessed: Int,
        val ocrPagesCount: Int,
        val skippedLinesCount: Int,
        val warnings: List<String>,
        val drafts: List<ImportedRecordDraft>,
        val targetMode: ImportTargetMode = ImportTargetMode.CREATE_NEW,
        val newListName: String = "",
        val selectedListId: Long? = null,
        val showOnlyNeedsReview: Boolean = false,
        val isSaving: Boolean = false,
        val errorMessage: String? = null
    ) : ImportUiState {
        val suspiciousCount: Int get() = drafts.count { it.isSuspicious }
        val cleanCount: Int get() = drafts.size - suspiciousCount
    }

    data class Error(
        val fileName: String,
        val message: String
    ) : ImportUiState

    data class Completed(
        val title: String,
        val message: String,
        val savedListId: Long? = null,
        val savedListName: String = ""
    ) : ImportUiState
}

class ImportViewModel(
    private val appContext: Context,
    private val repository: PostalRepository,
    private val pdfProcessor: PdfImportProcessor,
    private val excelProcessor: ExcelImportProcessor
) : ViewModel() {

    private val _uiState = MutableStateFlow<ImportUiState>(ImportUiState.Idle)
    val uiState: StateFlow<ImportUiState> = _uiState.asStateFlow()

    private val _ocrLanguageMode = MutableStateFlow(PdfOcrLanguageMode.AUTO_ENGLISH_HINDI)
    val ocrLanguageMode: StateFlow<PdfOcrLanguageMode> = _ocrLanguageMode.asStateFlow()

    private val _preselectedTargetListId = MutableStateFlow<Long?>(null)
    val preselectedTargetListId: StateFlow<Long?> = _preselectedTargetListId.asStateFlow()

    val availableLists: StateFlow<List<SortingList>> = repository.sortingLists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val existingDbCount: StateFlow<Int> = repository.recordCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private var activeImportJob: Job? = null

    fun setOcrLanguageMode(mode: PdfOcrLanguageMode) {
        _ocrLanguageMode.value = mode
    }

    fun setPreselectedTargetListId(listId: Long?) {
        _preselectedTargetListId.value = listId
    }

    fun processSelectedFile(uri: Uri) {
        activeImportJob?.cancel()
        val fileName = resolveFileName(uri)
        val mimeType = appContext.contentResolver.getType(uri).orEmpty().lowercase()
        val lowerName = fileName.lowercase()

        val isPdf = lowerName.endsWith(".pdf") || mimeType.contains("pdf")
        val isExcel = lowerName.endsWith(".xlsx") || lowerName.endsWith(".xls") ||
            mimeType.contains("spreadsheet") || mimeType.contains("excel") ||
            mimeType.contains("ms-excel")

        if (!isPdf && !isExcel) {
            _uiState.value = ImportUiState.Error(
                fileName = fileName,
                message = "Unsupported file format. Please select a PDF (.pdf) or Excel (.xlsx, .xls) file."
            )
            return
        }

        activeImportJob = viewModelScope.launch {
            _uiState.value = ImportUiState.Processing(
                fileName = fileName,
                progress = ImportProgress(
                    stageTitle = if (isPdf) "Processing PDF…" else "Processing Excel…",
                    detail = "Preparing \"$fileName\"…"
                )
            )

            val result: Result<ImportExtractionResult> = if (isPdf) {
                pdfProcessor.processPdf(uri, fileName, _ocrLanguageMode.value) { progress ->
                    _uiState.value = ImportUiState.Processing(fileName = fileName, progress = progress)
                }
            } else {
                excelProcessor.processExcel(uri, fileName) { progress ->
                    _uiState.value = ImportUiState.Processing(fileName = fileName, progress = progress)
                }
            }

            result.fold(
                onSuccess = { extraction ->
                    val preselectedId = _preselectedTargetListId.value
                    val currentLists = availableLists.value
                    val matchedPreselected = preselectedId?.let { id -> currentLists.firstOrNull { it.id == id } }
                    val defaultMode = if (matchedPreselected != null) {
                        ImportTargetMode.EXISTING_LIST
                    } else {
                        ImportTargetMode.CREATE_NEW
                    }
                    _uiState.value = ImportUiState.PreviewReady(
                        fileName = extraction.fileName,
                        sourceType = extraction.sourceType,
                        pagesProcessed = extraction.pagesProcessed,
                        ocrPagesCount = extraction.ocrPagesCount,
                        skippedLinesCount = extraction.skippedLinesCount,
                        warnings = extraction.warnings,
                        drafts = extraction.records,
                        targetMode = defaultMode,
                        newListName = suggestUniqueListName(extraction.fileName, currentLists),
                        selectedListId = matchedPreselected?.id ?: currentLists.firstOrNull()?.id
                    )
                },
                onFailure = { error ->
                    _uiState.value = ImportUiState.Error(
                        fileName = fileName,
                        message = error.localizedMessage ?: "Unable to extract postal records from this file."
                    )
                }
            )
        }
    }

    fun cancelActiveImport() {
        activeImportJob?.cancel()
        activeImportJob = null
        _uiState.value = ImportUiState.Idle
    }

    fun setTargetMode(mode: ImportTargetMode) {
        val current = _uiState.value as? ImportUiState.PreviewReady ?: return
        val fallbackSelected = current.selectedListId ?: availableLists.value.firstOrNull()?.id
        _uiState.value = current.copy(
            targetMode = mode,
            selectedListId = fallbackSelected,
            errorMessage = null
        )
    }

    fun setNewListName(name: String) {
        val current = _uiState.value as? ImportUiState.PreviewReady ?: return
        _uiState.value = current.copy(newListName = name, errorMessage = null)
    }

    fun selectExistingList(listId: Long) {
        val current = _uiState.value as? ImportUiState.PreviewReady ?: return
        _uiState.value = current.copy(
            targetMode = ImportTargetMode.EXISTING_LIST,
            selectedListId = listId,
            errorMessage = null
        )
    }

    fun toggleNeedsReviewFilter() {
        val current = _uiState.value as? ImportUiState.PreviewReady ?: return
        _uiState.value = current.copy(showOnlyNeedsReview = !current.showOnlyNeedsReview)
    }

    fun updateDraft(
        draftId: Long,
        village: String,
        deliveryPo: String,
        accountOffice: String,
        district: String,
        pinCode: String
    ) {
        val current = _uiState.value as? ImportUiState.PreviewReady ?: return
        val updatedList = current.drafts.map { item ->
            if (item.draftId == draftId) {
                PostalNormalizer.assessDraftQuality(
                    draftId = draftId,
                    village = village,
                    deliveryPo = deliveryPo,
                    accountOffice = accountOffice,
                    district = district,
                    pinCode = pinCode,
                    fromOcr = false
                )
            } else {
                item
            }
        }
        _uiState.value = current.copy(drafts = updatedList, errorMessage = null)
    }

    fun deleteDraft(draftId: Long) {
        val current = _uiState.value as? ImportUiState.PreviewReady ?: return
        val remaining = current.drafts.filterNot { it.draftId == draftId }
        _uiState.value = current.copy(drafts = remaining, errorMessage = null)
    }

    fun saveAsNewList() {
        val current = _uiState.value as? ImportUiState.PreviewReady ?: return
        if (current.drafts.isEmpty()) {
            _uiState.value = current.copy(errorMessage = "No records left in preview to save.")
            return
        }
        val cleanName = PostalNormalizer.cleanDisplayText(current.newListName)
        if (cleanName.isBlank()) {
            _uiState.value = current.copy(errorMessage = "Please enter a name for the new sorting list.")
            return
        }
        viewModelScope.launch {
            _uiState.value = current.copy(isSaving = true, errorMessage = null)
            repository.saveDraftsAsNewList(cleanName, current.drafts).fold(
                onSuccess = { (listId, savedCount) ->
                    _preselectedTargetListId.value = null
                    _uiState.value = ImportUiState.Completed(
                        title = "New Sorting List Saved",
                        message = "Created \"$cleanName\" with $savedCount unique postal records from \"${current.fileName}\".",
                        savedListId = listId,
                        savedListName = cleanName
                    )
                },
                onFailure = { e ->
                    _uiState.value = current.copy(
                        isSaving = false,
                        errorMessage = e.localizedMessage ?: "Failed to create sorting list."
                    )
                }
            )
        }
    }

    fun replaceExistingData() {
        val current = _uiState.value as? ImportUiState.PreviewReady ?: return
        if (current.drafts.isEmpty()) {
            _uiState.value = current.copy(errorMessage = "No records left in preview to save.")
            return
        }
        val targetId = current.selectedListId
        if (targetId == null) {
            _uiState.value = current.copy(errorMessage = "Please select an existing list or create a new list.")
            return
        }
        val targetName = availableLists.value.firstOrNull { it.id == targetId }?.name ?: "Selected List"
        viewModelScope.launch {
            _uiState.value = current.copy(isSaving = true, errorMessage = null)
            try {
                val savedCount = repository.replaceListWithDrafts(targetId, current.drafts)
                _preselectedTargetListId.value = null
                _uiState.value = ImportUiState.Completed(
                    title = "List Data Replaced",
                    message = "Replaced \"$targetName\" with $savedCount unique postal records from \"${current.fileName}\".",
                    savedListId = targetId,
                    savedListName = targetName
                )
            } catch (e: Exception) {
                _uiState.value = current.copy(
                    isSaving = false,
                    errorMessage = "Failed to save records: ${e.localizedMessage ?: "Database error"}"
                )
            }
        }
    }

    fun mergeWithExistingData() {
        val current = _uiState.value as? ImportUiState.PreviewReady ?: return
        if (current.drafts.isEmpty()) {
            _uiState.value = current.copy(errorMessage = "No records left in preview to merge.")
            return
        }
        val targetId = current.selectedListId
        if (targetId == null) {
            _uiState.value = current.copy(errorMessage = "Please select an existing list or create a new list.")
            return
        }
        val targetName = availableLists.value.firstOrNull { it.id == targetId }?.name ?: "Selected List"
        viewModelScope.launch {
            _uiState.value = current.copy(isSaving = true, errorMessage = null)
            try {
                val summary = repository.mergeDraftsIntoList(targetId, current.drafts)
                _preselectedTargetListId.value = null
                _uiState.value = ImportUiState.Completed(
                    title = "Records Merged Into List",
                    message = "Added ${summary.addedCount} new records to \"$targetName\" and skipped ${summary.skippedDuplicateCount} exact duplicates. Total in list: ${summary.totalInDatabase}.",
                    savedListId = targetId,
                    savedListName = targetName
                )
            } catch (e: Exception) {
                _uiState.value = current.copy(
                    isSaving = false,
                    errorMessage = "Failed to merge records: ${e.localizedMessage ?: "Database error"}"
                )
            }
        }
    }

    fun resetToIdle() {
        _uiState.value = ImportUiState.Idle
    }

    private fun suggestUniqueListName(fileName: String, existing: List<SortingList>): String {
        val base = fileName
            .substringBeforeLast('.')
            .replace('_', ' ')
            .replace('-', ' ')
            .let { PostalNormalizer.cleanDisplayText(it) }
            .ifBlank { "Sorting List" }
        val existingNames = existing.map { it.name.lowercase() }.toSet()
        if (base.lowercase() !in existingNames) return base
        var idx = 2
        while ("$base ($idx)".lowercase() in existingNames) {
            idx++
        }
        return "$base ($idx)"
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
        return uri.lastPathSegment?.substringAfterLast('/') ?: "selected_file"
    }
}
