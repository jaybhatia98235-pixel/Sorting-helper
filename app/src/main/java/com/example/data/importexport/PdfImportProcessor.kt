package com.example.data.importexport

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.domain.model.ImportExtractionResult
import com.example.domain.model.ImportProgress
import com.example.domain.model.ImportSourceType
import com.example.domain.model.ImportedRecordDraft
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicLong

enum class PdfOcrLanguageMode(val label: String) {
    AUTO_ENGLISH_HINDI("Auto (English + Hindi)"),
    ENGLISH_ONLY("English (Latin)"),
    HINDI_DEVANAGARI("Hindi (Devanagari)")
}

private class TableAwarePdfTextStripper : PDFTextStripper() {
    private val lineBuilder = StringBuilder()
    private val allLines = mutableListOf<String>()
    private var lastEndX = -1f

    init {
        sortByPosition = true
    }

    override fun writeWordSeparator() {
        // Column vs word spacing is computed from exact TextPosition coordinates in writeString
    }

    override fun writeLineSeparator() {
        val line = lineBuilder.toString().trim()
        if (line.isNotEmpty()) {
            allLines.add(line)
        }
        lineBuilder.setLength(0)
        lastEndX = -1f
    }

    override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
        if (textPositions.isEmpty()) return
        val first = textPositions.first()
        val last = textPositions.last()
        if (lastEndX >= 0f) {
            val gap = first.xDirAdj - lastEndX
            val spaceWidth = first.widthOfSpace.takeIf { it > 0.5f } ?: 3.5f
            when {
                gap > spaceWidth * 2.1f -> lineBuilder.append("  |  ")
                gap > 0.4f -> lineBuilder.append(' ')
            }
        }
        lineBuilder.append(text)
        lastEndX = last.endX
    }

    fun extractStructuredLines(document: PDDocument, pageNumber: Int): List<String> {
        lineBuilder.setLength(0)
        allLines.clear()
        lastEndX = -1f
        startPage = pageNumber
        endPage = pageNumber
        getText(document)
        val remaining = lineBuilder.toString().trim()
        if (remaining.isNotEmpty()) {
            allLines.add(remaining)
        }
        return allLines.toList()
    }
}

class PdfImportProcessor(private val context: Context) {

    @Volatile
    private var pdfBoxInitialized = false

    private fun ensurePdfBoxInit() {
        if (!pdfBoxInitialized) {
            PDFBoxResourceLoader.init(context.applicationContext)
            pdfBoxInitialized = true
        }
    }

    suspend fun processPdf(
        uri: Uri,
        fileName: String,
        ocrLanguageMode: PdfOcrLanguageMode,
        onProgress: (ImportProgress) -> Unit
    ): Result<ImportExtractionResult> = withContext(Dispatchers.IO) {
        val tempFile = File(context.cacheDir, "import_${System.currentTimeMillis()}.pdf")
        var pdDocument: PDDocument? = null
        var pfd: ParcelFileDescriptor? = null
        var pdfRenderer: PdfRenderer? = null
        var latinRecognizer: TextRecognizer? = null
        var devanagariRecognizer: TextRecognizer? = null

        try {
            onProgress(ImportProgress("Processing PDF…", "Copying file to secure local workspace…"))

            val inputStream = context.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(IllegalArgumentException("Unable to open the selected PDF file."))

            inputStream.use { input ->
                tempFile.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 65536)
                }
            }

            if (tempFile.length() == 0L) {
                return@withContext Result.failure(IllegalArgumentException("The selected PDF file is empty."))
            }

            ensurePdfBoxInit()

            pdDocument = try {
                PDDocument.load(tempFile, MemoryUsageSetting.setupTempFileOnly())
            } catch (e: Exception) {
                return@withContext Result.failure(
                    IllegalArgumentException("Invalid or corrupted PDF file: ${e.localizedMessage ?: "cannot read PDF structure."}")
                )
            }

            if (pdDocument.isEncrypted) {
                return@withContext Result.failure(
                    IllegalArgumentException("This PDF is password-protected. Please unlock it before importing.")
                )
            }

            val totalPages = pdDocument.numberOfPages
            if (totalPages <= 0) {
                return@withContext Result.failure(IllegalArgumentException("The PDF has no readable pages."))
            }

            val idCounter = AtomicLong(0L)
            val allDrafts = mutableListOf<ImportedRecordDraft>()
            var totalSkipped = 0
            var textPages = 0
            var ocrPages = 0
            val warnings = mutableListOf<String>()
            var activeColumnMap: Map<Int, PostalTextRecordParser.TargetColumn>? = null

            val stripper = TableAwarePdfTextStripper()

            for (pageIndex in 0 until totalPages) {
                currentCoroutineContext().ensureActive()

                val pageNum = pageIndex + 1
                onProgress(
                    ImportProgress(
                        stageTitle = "Processing PDF…",
                        detail = "Reading page $pageNum of $totalPages…",
                        currentStep = pageNum,
                        totalSteps = totalPages
                    )
                )

                val extractedLines = try {
                    stripper.extractStructuredLines(pdDocument, pageNum)
                } catch (_: Exception) {
                    emptyList()
                }
                val extractedText = extractedLines.joinToString("\n")

                val hasUsableText = isUsableExtractedText(extractedText)
                if (hasUsableText) {
                    textPages++
                    val parsed = PostalTextRecordParser.parseLines(
                        lines = extractedLines,
                        fromOcr = false,
                        idCounter = idCounter,
                        initialColumnMap = activeColumnMap
                    )
                    activeColumnMap = parsed.detectedColumnMap
                    allDrafts.addAll(parsed.drafts)
                    totalSkipped += parsed.skippedLines
                } else {
                    // Type 2: Scanned / Image PDF page -> render to Bitmap and run offline ML Kit OCR
                    ocrPages++
                    onProgress(
                        ImportProgress(
                            stageTitle = "Running OCR…",
                            detail = "Scanning page $pageNum of $totalPages…",
                            currentStep = pageNum,
                            totalSteps = totalPages
                        )
                    )

                    if (pdfRenderer == null) {
                        pfd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
                        pdfRenderer = PdfRenderer(pfd)
                    }
                    if (latinRecognizer == null && ocrLanguageMode != PdfOcrLanguageMode.HINDI_DEVANAGARI) {
                        latinRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                    }
                    if (devanagariRecognizer == null && ocrLanguageMode != PdfOcrLanguageMode.ENGLISH_ONLY) {
                        devanagariRecognizer = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
                    }

                    val ocrLines = runOcrForPage(
                        renderer = pdfRenderer,
                        pageIndex = pageIndex,
                        mode = ocrLanguageMode,
                        latinRecognizer = latinRecognizer,
                        devanagariRecognizer = devanagariRecognizer
                    )

                    if (ocrLines.isEmpty()) {
                        warnings.add("Page $pageNum yielded no recognizable text during OCR.")
                    } else {
                        val parsed = PostalTextRecordParser.parseLines(
                            lines = ocrLines,
                            fromOcr = true,
                            idCounter = idCounter,
                            initialColumnMap = activeColumnMap
                        )
                        activeColumnMap = parsed.detectedColumnMap
                        allDrafts.addAll(parsed.drafts)
                        totalSkipped += parsed.skippedLines
                    }
                }
            }

            if (allDrafts.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException(
                        "No postal records were detected in \"$fileName\". Ensure the PDF contains tabular village/post office/PIN code rows."
                    )
                )
            }

            val sourceType = when {
                ocrPages == 0 -> ImportSourceType.PDF_TEXT
                textPages == 0 -> ImportSourceType.PDF_OCR
                else -> ImportSourceType.PDF_HYBRID
            }

            Result.success(
                ImportExtractionResult(
                    fileName = fileName,
                    sourceType = sourceType,
                    records = allDrafts,
                    pagesProcessed = totalPages,
                    ocrPagesCount = ocrPages,
                    skippedLinesCount = totalSkipped,
                    warnings = warnings.take(5)
                )
            )
        } catch (e: SecurityException) {
            Result.failure(IllegalStateException("Permission denied while reading PDF file."))
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Failed to process PDF: ${e.localizedMessage ?: "Unknown error"}"))
        } finally {
            try { latinRecognizer?.close() } catch (_: Exception) {}
            try { devanagariRecognizer?.close() } catch (_: Exception) {}
            try { pdfRenderer?.close() } catch (_: Exception) {}
            try { pfd?.close() } catch (_: Exception) {}
            try { pdDocument?.close() } catch (_: Exception) {}
            try { tempFile.delete() } catch (_: Exception) {}
        }
    }

    private fun isUsableExtractedText(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.length < 24) return false
        val meaningfulChars = trimmed.count { it.isLetterOrDigit() }
        return meaningfulChars >= 16
    }

    private suspend fun runOcrForPage(
        renderer: PdfRenderer,
        pageIndex: Int,
        mode: PdfOcrLanguageMode,
        latinRecognizer: TextRecognizer?,
        devanagariRecognizer: TextRecognizer?
    ): List<String> {
        if (pageIndex >= renderer.pageCount) return emptyList()

        val page = renderer.openPage(pageIndex)
        var bitmap: Bitmap? = null
        return try {
            val targetWidth = (page.width * 2).coerceIn(1200, 2200)
            val scale = targetWidth.toFloat() / page.width.coerceAtLeast(1)
            val targetHeight = (page.height * scale).toInt().coerceIn(800, 3200)

            bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

            val image = InputImage.fromBitmap(bitmap, 0)

            when (mode) {
                PdfOcrLanguageMode.ENGLISH_ONLY -> {
                    val result = latinRecognizer?.process(image)?.await()
                    result?.let { PostalTextRecordParser.reconstructLinesFromVisionText(it) } ?: emptyList()
                }
                PdfOcrLanguageMode.HINDI_DEVANAGARI -> {
                    val result = devanagariRecognizer?.process(image)?.await()
                    result?.let { PostalTextRecordParser.reconstructLinesFromVisionText(it) } ?: emptyList()
                }
                PdfOcrLanguageMode.AUTO_ENGLISH_HINDI -> {
                    val latinResult = latinRecognizer?.process(image)?.await()
                    val latinLines = latinResult?.let { PostalTextRecordParser.reconstructLinesFromVisionText(it) } ?: emptyList()
                    val latinCharCount = latinLines.sumOf { line -> line.count { it.isLetterOrDigit() } }

                    if (latinCharCount < 40 && devanagariRecognizer != null) {
                        val devResult = devanagariRecognizer.process(image).await()
                        val devLines = PostalTextRecordParser.reconstructLinesFromVisionText(devResult)
                        val devCharCount = devLines.sumOf { line -> line.count { it.isLetterOrDigit() } }
                        if (devCharCount > latinCharCount) devLines else latinLines
                    } else {
                        latinLines
                    }
                }
            }
        } finally {
            try { bitmap?.recycle() } catch (_: Exception) {}
            try { page.close() } catch (_: Exception) {}
        }
    }
}
