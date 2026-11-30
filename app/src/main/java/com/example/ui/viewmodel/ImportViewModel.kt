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
import com.example.domain.normalizer.PostalNormalizer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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
        val message: String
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

    val existingDbCount: StateFlow<Int> = repository.recordCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private var activeImportJob: Job? = null

    fun setOcrLanguageMode(mode: PdfOcrLanguageMode) {
        _ocrLanguageMode.value = mode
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
                    _uiState.value = ImportUiState.PreviewReady(
                        fileName = extraction.fileName,
                        sourceType = extraction.sourceType,
                        pagesProcessed = extraction.pagesProcessed,
                        ocrPagesCount = extraction.ocrPagesCount,
                        skippedLinesCount = extraction.skippedLinesCount,
                        warnings = extraction.warnings,
                        drafts = extraction.records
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

    fun replaceExistingData() {
        val current = _uiState.value as? ImportUiState.PreviewReady ?: return
        if (current.drafts.isEmpty()) {
            _uiState.value = current.copy(errorMessage = "No records left in preview to save.")
            return
        }
        viewModelScope.launch {
            _uiState.value = current.copy(isSaving = true, errorMessage = null)
            try {
                val savedCount = repository.replaceWithDrafts(current.drafts)
                _uiState.value = ImportUiState.Completed(
                    title = "Database Replaced",
                    message = "Saved $savedCount unique postal records from \"${current.fileName}\"."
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
        viewModelScope.launch {
            _uiState.value = current.copy(isSaving = true, errorMessage = null)
            try {
                val summary = repository.mergeDrafts(current.drafts)
                _uiState.value = ImportUiState.Completed(
                    title = "Records Merged",
                    message = "Added ${summary.addedCount} new records and skipped ${summary.skippedDuplicateCount} exact duplicates. Total records: ${summary.totalInDatabase}."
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
