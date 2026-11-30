package com.example.domain.model

import kotlinx.serialization.Serializable

data class ImportedRecordDraft(
    val draftId: Long,
    val villageName: String,
    val deliveryPostOffice: String,
    val accountOffice: String,
    val district: String,
    val pinCode: String,
    val isSuspicious: Boolean = false,
    val issueNote: String? = null
)

enum class ImportSourceType {
    PDF_TEXT,
    PDF_OCR,
    PDF_HYBRID,
    EXCEL_XLSX,
    EXCEL_XLS
}

data class ImportProgress(
    val stageTitle: String,
    val detail: String = "",
    val currentStep: Int = 0,
    val totalSteps: Int = 0
)

data class ImportExtractionResult(
    val fileName: String,
    val sourceType: ImportSourceType,
    val records: List<ImportedRecordDraft>,
    val pagesProcessed: Int = 0,
    val ocrPagesCount: Int = 0,
    val skippedLinesCount: Int = 0,
    val warnings: List<String> = emptyList()
)

data class MergeSaveSummary(
    val addedCount: Int,
    val skippedDuplicateCount: Int,
    val totalInDatabase: Int
)

@Serializable
data class BackupRecordDto(
    val villageName: String,
    val deliveryPostOffice: String,
    val accountOffice: String,
    val district: String,
    val pinCode: String
)

@Serializable
data class BackupPayload(
    val app: String = "Sorting Helper",
    val schemaVersion: Int = 1,
    val exportedAtEpochMs: Long,
    val recordCount: Int,
    val records: List<BackupRecordDto>
)

enum class BackupFormat {
    JSON,
    CSV
}

data class RestorePreview(
    val fileName: String,
    val format: BackupFormat,
    val parsedRecords: List<PostalRecord>,
    val uniqueNewCount: Int,
    val duplicateInDbCount: Int,
    val duplicateInFileCount: Int,
    val invalidRowsSkipped: Int
)
