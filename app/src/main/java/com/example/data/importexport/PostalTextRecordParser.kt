package com.example.data.importexport

import com.example.domain.model.ImportedRecordDraft
import com.example.domain.normalizer.PostalNormalizer
import com.google.mlkit.vision.text.Text
import java.util.concurrent.atomic.AtomicLong

object PostalTextRecordParser {

    enum class TargetColumn {
        VILLAGE,
        DELIVERY_PO,
        ACCOUNT_OFFICE,
        DISTRICT,
        PIN_CODE,
        IGNORE
    }

    private val pinRegex = Regex("""(?<!\d)([1-9०-९](?:\s?\d|\s?[०-९]){5})(?!\d)""")
    private val leadingSerialRegex = Regex("""^\s*\d{1,5}\s*[.):\-|]?\s+(?=[^\d])""")
    private val pageFooterRegex = Regex("""^\s*(page\s+\d+(\s+of\s+\d+)?|printed\s+on|india\s+post|sorting\s+list)\s*$""", RegexOption.IGNORE_CASE)

    /**
     * Reconstructs horizontal table rows from ML Kit spatial line bounding boxes so
     * multi-column scanned PDFs don't get scrambled column-by-column.
     */
    fun reconstructLinesFromVisionText(visionText: Text): List<String> {
        val allLines = visionText.textBlocks.flatMap { it.lines }
        if (allLines.isEmpty()) return emptyList()

        val sortedByY = allLines
            .filter { it.text.isNotBlank() }
            .sortedBy { it.boundingBox?.centerY() ?: 0 }

        val rowGroups = mutableListOf<MutableList<Text.Line>>()
        for (line in sortedByY) {
            val box = line.boundingBox
            if (box == null) {
                rowGroups.add(mutableListOf(line))
                continue
            }
            val lineCenterY = box.centerY()
            val lineHeight = box.height().coerceAtLeast(16)
            val matchingRow = rowGroups.lastOrNull()?.let { prevGroup ->
                val prevCenterY = prevGroup.mapNotNull { it.boundingBox?.centerY() }.average()
                val tolerance = (lineHeight * 0.65).coerceAtLeast(12.0)
                if (kotlin.math.abs(lineCenterY - prevCenterY) <= tolerance) prevGroup else null
            }
            if (matchingRow != null) {
                matchingRow.add(line)
            } else {
                rowGroups.add(mutableListOf(line))
            }
        }

        return rowGroups.map { row ->
            row.sortedBy { it.boundingBox?.left ?: 0 }
                .joinToString("  |  ") { it.text.trim() }
        }
    }

    data class ParseBatchResult(
        val drafts: List<ImportedRecordDraft>,
        val skippedLines: Int
    )

    fun parseLines(
        lines: List<String>,
        fromOcr: Boolean,
        idCounter: AtomicLong
    ): ParseBatchResult {
        val drafts = mutableListOf<ImportedRecordDraft>()
        var skipped = 0
        var detectedColumnMap: Map<Int, TargetColumn>? = null

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.length < 4) continue
            if (pageFooterRegex.matches(line)) continue

            val cells = splitIntoCells(line)
            if (cells.isEmpty()) continue

            // Check if this line is a table header row
            val candidateMap = detectHeaderMapping(cells)
            if (candidateMap != null && candidateMap.values.count { it != TargetColumn.IGNORE } >= 3) {
                detectedColumnMap = candidateMap
                continue
            }

            val draft = if (detectedColumnMap != null && cells.size >= 3) {
                parseWithHeaderMap(cells, detectedColumnMap, fromOcr, idCounter)
            } else {
                parseHeuristicRow(line, cells, fromOcr, idCounter)
            }

            if (draft != null) {
                drafts.add(draft)
            } else {
                skipped++
            }
        }

        return ParseBatchResult(drafts = drafts, skippedLines = skipped)
    }

    fun mapHeaderName(rawHeader: String): TargetColumn? {
        val norm = PostalNormalizer.cleanDisplayText(rawHeader)
            .lowercase()
            .replace(Regex("""[^a-z0-9]"""), "")

        if (norm.isEmpty()) return null

        return when {
            norm in setOf("srno", "sno", "slno", "serial", "serialno", "serialnumber", "rownumber", "rowno", "id", "no") -> TargetColumn.IGNORE
            norm in setOf("village", "villagename", "gram", "locality", "placename", "branchname", "vill") || norm.contains("village") -> TargetColumn.VILLAGE
            norm in setOf("deliverypostoffice", "deliverypo", "deliveryoffice", "dpo", "postoffice", "po", "delivery") ||
                (norm.contains("delivery") && (norm.contains("po") || norm.contains("office"))) -> TargetColumn.DELIVERY_PO
            norm in setOf("accountoffice", "accountpo", "ao", "headoffice", "ho", "account") ||
                norm.contains("account") -> TargetColumn.ACCOUNT_OFFICE
            norm in setOf("district", "dist", "distt", "districtname", "zilla") || norm.contains("district") -> TargetColumn.DISTRICT
            norm in setOf("pin", "pincode", "postalcode", "zip", "zipcode") || norm.contains("pincode") -> TargetColumn.PIN_CODE
            else -> null
        }
    }

    fun detectHeaderMapping(cells: List<String>): Map<Int, TargetColumn>? {
        val map = mutableMapOf<Int, TargetColumn>()
        var postalMatches = 0
        cells.forEachIndexed { idx, cell ->
            val mapped = mapHeaderName(cell)
            if (mapped != null) {
                map[idx] = mapped
                if (mapped != TargetColumn.IGNORE) postalMatches++
            }
        }
        return if (postalMatches >= 3) map else null
    }

    private fun splitIntoCells(line: String): List<String> {
        val delimiterSplit = when {
            line.contains("|") -> line.split("|")
            line.contains("\t") -> line.split("\t")
            Regex("""\s{2,}""").containsMatchIn(line) -> line.split(Regex("""\s{2,}"""))
            line.count { it == ',' } >= 3 -> splitCsvLine(line)
            else -> listOf(line)
        }
        return delimiterSplit.map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun parseWithHeaderMap(
        cells: List<String>,
        map: Map<Int, TargetColumn>,
        fromOcr: Boolean,
        idCounter: AtomicLong
    ): ImportedRecordDraft? {
        // Handle leading serial column that wasn't part of header or shifted by 1
        val adjustedCells = if (cells.size == map.size + 1 && cells.first().all { it.isDigit() } && !map.containsValue(TargetColumn.IGNORE)) {
            cells.drop(1)
        } else {
            cells
        }

        var village = ""
        var deliveryPo = ""
        var accountOffice = ""
        var district = ""
        var pinCode = ""

        map.forEach { (idx, target) ->
            val value = adjustedCells.getOrNull(idx).orEmpty()
            when (target) {
                TargetColumn.VILLAGE -> village = value
                TargetColumn.DELIVERY_PO -> deliveryPo = value
                TargetColumn.ACCOUNT_OFFICE -> accountOffice = value
                TargetColumn.DISTRICT -> district = value
                TargetColumn.PIN_CODE -> pinCode = value
                TargetColumn.IGNORE -> Unit
            }
        }

        if (pinCode.isBlank()) {
            val pinMatch = pinRegex.find(adjustedCells.joinToString(" "))
            if (pinMatch != null) pinCode = pinMatch.groupValues[1]
        }

        val hasAnyData = listOf(village, deliveryPo, accountOffice, district, pinCode).count { it.isNotBlank() } >= 2
        if (!hasAnyData) return null

        return PostalNormalizer.assessDraftQuality(
            draftId = idCounter.incrementAndGet(),
            village = village,
            deliveryPo = deliveryPo,
            accountOffice = accountOffice,
            district = district,
            pinCode = pinCode,
            fromOcr = fromOcr
        )
    }

    private fun parseHeuristicRow(
        rawLine: String,
        initialCells: List<String>,
        fromOcr: Boolean,
        idCounter: AtomicLong
    ): ImportedRecordDraft? {
        val pinMatch = pinRegex.find(rawLine)
        // Require a PIN-like pattern or >= 4 structured cells so prose paragraphs aren't falsely imported
        if (pinMatch == null && initialCells.size < 4) return null

        val cleanedCells = initialCells.toMutableList()
        if (cleanedCells.isNotEmpty() && cleanedCells.first().replace(".", "").replace(")", "").all { it.isDigit() } && cleanedCells.first().length <= 5) {
            cleanedCells.removeAt(0)
        }

        var pinCode = ""
        val remaining = mutableListOf<String>()

        if (cleanedCells.size >= 4) {
            for (cell in cleanedCells) {
                val cellPin = pinRegex.find(cell)
                if (pinCode.isEmpty() && cellPin != null && cell.replace(" ", "").length <= 8) {
                    pinCode = cellPin.groupValues[1]
                } else if (cellPin != null && cell.length > 8) {
                    pinCode = cellPin.groupValues[1]
                    val stripped = cell.replace(cellPin.value, "").trim(' ', '-', ',', '|')
                    if (stripped.isNotEmpty()) remaining.add(stripped)
                } else {
                    remaining.add(cell)
                }
            }
        } else {
            // Single-line text fallback when spaces are single-spaced around PIN
            val withoutSerial = rawLine.replace(leadingSerialRegex, "").trim()
            val m = pinRegex.find(withoutSerial)
            if (m != null) {
                pinCode = m.groupValues[1]
                val beforePin = withoutSerial.substring(0, m.range.first).trim(' ', '-', '|', ',')
                val afterPin = withoutSerial.substring(m.range.last + 1).trim(' ', '-', '|', ',')
                val combined = listOf(beforePin, afterPin).filter { it.isNotEmpty() }.joinToString("  ")
                val parts = splitIntoCells(combined)
                if (parts.size >= 2) {
                    remaining.addAll(parts)
                } else {
                    // Split on commas or whitespace chunks if needed
                    val words = beforePin.split(Regex("""\s{2,}|,""")).map { it.trim() }.filter { it.isNotEmpty() }
                    remaining.addAll(words)
                }
            }
        }

        if (remaining.isEmpty() && pinCode.isBlank()) return null

        val village = remaining.getOrElse(0) { "" }
        val deliveryPo = remaining.getOrElse(1) { "" }
        val accountOffice = remaining.getOrElse(2) { "" }
        val district = remaining.getOrElse(3) { "" }

        // Avoid importing pure headers or non-record junk lines
        if (village.isBlank() && deliveryPo.isBlank() && accountOffice.isBlank()) return null

        return PostalNormalizer.assessDraftQuality(
            draftId = idCounter.incrementAndGet(),
            village = village,
            deliveryPo = deliveryPo,
            accountOffice = accountOffice,
            district = district,
            pinCode = pinCode,
            fromOcr = fromOcr
        )
    }

    fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current.setLength(0)
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString())
        return result
    }
}
