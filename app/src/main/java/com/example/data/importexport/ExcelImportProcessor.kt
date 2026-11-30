package com.example.data.importexport

import android.content.Context
import android.net.Uri
import android.util.Xml
import com.example.data.importexport.PostalTextRecordParser.TargetColumn
import com.example.domain.model.ImportExtractionResult
import com.example.domain.model.ImportProgress
import com.example.domain.model.ImportSourceType
import com.example.domain.model.ImportedRecordDraft
import com.example.domain.normalizer.PostalNormalizer
import jxl.Workbook
import jxl.WorkbookSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.math.BigDecimal
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipFile

class ExcelImportProcessor(private val context: Context) {

    suspend fun processExcel(
        uri: Uri,
        fileName: String,
        onProgress: (ImportProgress) -> Unit
    ): Result<ImportExtractionResult> = withContext(Dispatchers.IO) {
        val tempFile = File(context.cacheDir, "import_excel_${System.currentTimeMillis()}.tmp")
        try {
            onProgress(ImportProgress("Processing Excel…", "Reading spreadsheet file…"))

            val inputStream = context.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(IllegalArgumentException("Unable to open selected Excel file."))

            inputStream.use { input ->
                tempFile.outputStream().use { out ->
                    input.copyTo(out, bufferSize = 65536)
                }
            }

            if (tempFile.length() == 0L) {
                return@withContext Result.failure(IllegalArgumentException("The selected Excel file is empty."))
            }

            val magic = ByteArray(8)
            tempFile.inputStream().use { it.read(magic) }

            val isZipXlsx = magic[0] == 0x50.toByte() && magic[1] == 0x4B.toByte() // PK..
            val isOleXls = magic[0] == 0xD0.toByte() && magic[1] == 0xCF.toByte() // OLE2 BIFF

            val rows: List<List<String>>
            val sourceType: ImportSourceType

            when {
                isZipXlsx -> {
                    sourceType = ImportSourceType.EXCEL_XLSX
                    rows = parseXlsxFile(tempFile, onProgress)
                }
                isOleXls -> {
                    sourceType = ImportSourceType.EXCEL_XLS
                    rows = parseXlsFile(tempFile, onProgress)
                }
                else -> {
                    // Graceful fallback for disguised text/TSV/CSV `.xls` portal exports
                    val textFallback = tryParseDisguisedTextTable(tempFile)
                    if (textFallback != null) {
                        sourceType = ImportSourceType.EXCEL_XLS
                        rows = textFallback
                    } else {
                        return@withContext Result.failure(
                            IllegalArgumentException("Unsupported or corrupted Excel file. Please choose a valid .xlsx or .xls workbook.")
                        )
                    }
                }
            }

            if (rows.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("The Excel worksheet contains no rows."))
            }

            onProgress(ImportProgress("Processing Excel…", "Detecting header columns and normalizing records…"))

            // Scan first 15 rows to locate the header row dynamically (ignoring fixed column positions)
            var headerRowIdx = -1
            var columnMap: Map<Int, TargetColumn>? = null
            val searchLimit = minOf(15, rows.size)
            for (i in 0 until searchLimit) {
                val detected = PostalTextRecordParser.detectHeaderMapping(rows[i])
                if (detected != null && (columnMap == null || detected.size > columnMap.size)) {
                    headerRowIdx = i
                    columnMap = detected
                }
            }

            if (columnMap == null || headerRowIdx < 0) {
                val sampleHeaders = rows.firstOrNull { row -> row.any { it.isNotBlank() } }
                    ?.take(6)
                    ?.joinToString(", ")
                    .orEmpty()
                return@withContext Result.failure(
                    IllegalStateException(
                        "Required postal columns could not be detected. Found columns: [$sampleHeaders]. " +
                            "Expected headers like Village Name, Delivery Post Office, Account Office, District, and PIN Code."
                    )
                )
            }

            val idCounter = AtomicLong(0L)
            val drafts = mutableListOf<ImportedRecordDraft>()
            var skippedRows = 0

            val dataRows = rows.drop(headerRowIdx + 1)
            val totalDataRows = dataRows.size.coerceAtLeast(1)

            dataRows.forEachIndexed { idx, row ->
                if (idx % 200 == 0) {
                    currentCoroutineContext().ensureActive()
                    onProgress(
                        ImportProgress(
                            stageTitle = "Processing Excel…",
                            detail = "Normalizing row ${idx + 1} of $totalDataRows…",
                            currentStep = idx + 1,
                            totalSteps = totalDataRows
                        )
                    )
                }

                if (row.all { it.isBlank() }) return@forEachIndexed

                var village = ""
                var deliveryPo = ""
                var accountOffice = ""
                var district = ""
                var pinCode = ""

                columnMap.forEach { (colIdx, target) ->
                    val cellVal = row.getOrNull(colIdx).orEmpty()
                    when (target) {
                        TargetColumn.VILLAGE -> village = cellVal
                        TargetColumn.DELIVERY_PO -> deliveryPo = cellVal
                        TargetColumn.ACCOUNT_OFFICE -> accountOffice = cellVal
                        TargetColumn.DISTRICT -> district = cellVal
                        TargetColumn.PIN_CODE -> pinCode = cellVal
                        TargetColumn.IGNORE -> Unit
                    }
                }

                if (listOf(village, deliveryPo, accountOffice, district, pinCode).all { it.isBlank() }) {
                    skippedRows++
                    return@forEachIndexed
                }

                drafts.add(
                    PostalNormalizer.assessDraftQuality(
                        draftId = idCounter.incrementAndGet(),
                        village = village,
                        deliveryPo = deliveryPo,
                        accountOffice = accountOffice,
                        district = district,
                        pinCode = pinCode,
                        fromOcr = false
                    )
                )
            }

            if (drafts.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("Headers were matched, but no data rows were found below them.")
                )
            }

            Result.success(
                ImportExtractionResult(
                    fileName = fileName,
                    sourceType = sourceType,
                    records = drafts,
                    pagesProcessed = 1,
                    skippedLinesCount = skippedRows
                )
            )
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException("Failed to read Excel file: ${e.localizedMessage ?: "Invalid workbook format"}")
            )
        } finally {
            try { tempFile.delete() } catch (_: Exception) {}
        }
    }

    private suspend fun parseXlsxFile(
        file: File,
        onProgress: (ImportProgress) -> Unit
    ): List<List<String>> {
        ZipFile(file).use { zip ->
            val sharedStringsEntry = zip.getEntry("xl/sharedStrings.xml")
            val sharedStrings = if (sharedStringsEntry != null) {
                onProgress(ImportProgress("Processing Excel…", "Reading shared strings table…"))
                zip.getInputStream(sharedStringsEntry).use { parseSharedStrings(it) }
            } else {
                emptyList()
            }

            val sheetEntries = zip.entries().asSequence()
                .filter { !it.isDirectory && it.name.startsWith("xl/worksheets/sheet") && it.name.endsWith(".xml") }
                .sortedBy { entry ->
                    entry.name.removePrefix("xl/worksheets/sheet").removeSuffix(".xml").toIntOrNull() ?: Int.MAX_VALUE
                }
                .toList()

            if (sheetEntries.isEmpty()) {
                throw IllegalArgumentException("No worksheets found inside .xlsx archive.")
            }

            for (entry in sheetEntries) {
                currentCoroutineContext().ensureActive()
                onProgress(ImportProgress("Processing Excel…", "Parsing ${entry.name.substringAfterLast('/')}…"))
                val sheetRows = zip.getInputStream(entry).use { parseWorksheetXml(it, sharedStrings) }
                if (sheetRows.any { row -> row.any { it.isNotBlank() } }) {
                    return sheetRows
                }
            }
            return emptyList()
        }
    }

    private fun parseSharedStrings(inputStream: InputStream): List<String> {
        val strings = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(BufferedInputStream(inputStream), "UTF-8")

        var inSi = false
        var inT = false
        var inPhonetic = false
        val currentText = StringBuilder()

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "si" -> {
                            inSi = true
                            currentText.setLength(0)
                        }
                        "rPh" -> inPhonetic = true
                        "t" -> if (inSi && !inPhonetic) inT = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inSi && inT && !inPhonetic) {
                        currentText.append(parser.text)
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "t" -> inT = false
                        "rPh" -> inPhonetic = false
                        "si" -> {
                            inSi = false
                            strings.add(currentText.toString())
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        return strings
    }

    private fun parseWorksheetXml(inputStream: InputStream, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser()
        parser.setInput(BufferedInputStream(inputStream), "UTF-8")

        var currentRow = mutableListOf<String>()
        var currentColIdx = -1
        var cellType: String? = null
        var inValue = false
        var inInlineText = false
        val valueBuilder = StringBuilder()

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> {
                            currentRow = mutableListOf()
                        }
                        "c" -> {
                            val cellRef = parser.getAttributeValue(null, "r")
                            currentColIdx = if (cellRef != null) columnIndexFromRef(cellRef) else currentRow.size
                            cellType = parser.getAttributeValue(null, "t")
                            valueBuilder.setLength(0)
                        }
                        "v" -> inValue = true
                        "t" -> if (cellType == "inlineStr") inInlineText = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inValue || inInlineText) {
                        valueBuilder.append(parser.text)
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "v" -> inValue = false
                        "t" -> inInlineText = false
                        "c" -> {
                            val raw = valueBuilder.toString()
                            val decoded = when (cellType) {
                                "s" -> {
                                    val idx = raw.trim().toIntOrNull()
                                    if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
                                }
                                "inlineStr", "str", "e" -> raw
                                "b" -> if (raw == "1") "TRUE" else "FALSE"
                                else -> formatExcelNumeric(raw)
                            }
                            if (currentColIdx >= 0) {
                                while (currentRow.size <= currentColIdx) {
                                    currentRow.add("")
                                }
                                currentRow[currentColIdx] = decoded
                            }
                            cellType = null
                        }
                        "row" -> {
                            if (currentRow.any { it.isNotBlank() }) {
                                rows.add(currentRow)
                            }
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        return rows
    }

    private fun columnIndexFromRef(cellRef: String): Int {
        var col = 0
        for (ch in cellRef) {
            if (ch in 'A'..'Z') {
                col = col * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                col = col * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return (col - 1).coerceAtLeast(0)
    }

    private fun formatExcelNumeric(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return try {
            if (trimmed.contains('E', ignoreCase = true) || trimmed.endsWith(".0")) {
                BigDecimal(trimmed).stripTrailingZeros().toPlainString()
            } else {
                trimmed
            }
        } catch (_: Exception) {
            trimmed
        }
    }

    private suspend fun parseXlsFile(
        file: File,
        onProgress: (ImportProgress) -> Unit
    ): List<List<String>> {
        val settings = WorkbookSettings().apply {
            setSuppressWarnings(true)
            encoding = "Cp1252"
        }
        val workbook = Workbook.getWorkbook(file, settings)
        return try {
            val sheets = workbook.sheets
            if (sheets.isEmpty()) return emptyList()
            for (sheet in sheets) {
                currentCoroutineContext().ensureActive()
                onProgress(ImportProgress("Processing Excel…", "Reading sheet ${sheet.name}…"))
                val rowCount = sheet.rows
                val colCount = sheet.columns
                if (rowCount == 0 || colCount == 0) continue
                val result = ArrayList<List<String>>(rowCount)
                for (r in 0 until rowCount) {
                    val row = ArrayList<String>(colCount)
                    for (c in 0 until colCount) {
                        row.add(sheet.getCell(c, r).contents.orEmpty().trim())
                    }
                    if (row.any { it.isNotBlank() }) {
                        result.add(row)
                    }
                }
                if (result.isNotEmpty()) return result
            }
            emptyList()
        } finally {
            try { workbook.close() } catch (_: Exception) {}
        }
    }

    private fun tryParseDisguisedTextTable(file: File): List<List<String>>? {
        val sample = file.bufferedReader().useLines { lines -> lines.take(200).toList() }
        if (sample.isEmpty()) return null
        val firstNonBlank = sample.firstOrNull { it.isNotBlank() } ?: return null
        return when {
            firstNonBlank.contains('\t') -> sample.map { it.split('\t').map { c -> c.trim() } }
            firstNonBlank.count { it == ',' } >= 3 -> sample.map { PostalTextRecordParser.splitCsvLine(it) }
            else -> null
        }
    }
}
