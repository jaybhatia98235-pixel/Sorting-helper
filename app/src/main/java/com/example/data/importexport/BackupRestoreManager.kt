package com.example.data.importexport

import android.content.Context
import android.net.Uri
import com.example.data.repository.SortingListBackupData
import com.example.domain.model.BackupFormat
import com.example.domain.model.BackupPayload
import com.example.domain.model.BackupRecordDto
import com.example.domain.model.BackupSortingListDto
import com.example.domain.model.PostalRecord
import com.example.domain.model.RestorePreview
import com.example.domain.model.RestoredSortingListGroup
import com.example.domain.normalizer.DedupKey
import com.example.domain.normalizer.PostalNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets

class BackupRestoreManager(private val context: Context) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportJson(
        uri: Uri,
        listGroups: List<SortingListBackupData>
    ): Result<Pair<Int, Int>> = withContext(Dispatchers.IO) {
        try {
            val nonEmptyGroups = listGroups.filter { it.records.isNotEmpty() }
            val totalRecords = nonEmptyGroups.sumOf { it.records.size }
            val payload = BackupPayload(
                schemaVersion = 2,
                exportedAtEpochMs = System.currentTimeMillis(),
                listCount = nonEmptyGroups.size,
                recordCount = totalRecords,
                sortingLists = nonEmptyGroups.map { group ->
                    BackupSortingListDto(
                        name = group.list.name,
                        createdAtEpochMs = group.list.createdAt,
                        updatedAtEpochMs = group.list.updatedAt,
                        recordCount = group.records.size,
                        records = group.records.map {
                            BackupRecordDto(
                                villageName = it.villageName,
                                deliveryPostOffice = it.deliveryPostOffice,
                                accountOffice = it.accountOffice,
                                district = it.district,
                                pinCode = it.pinCode
                            )
                        }
                    )
                }
            )
            val outputStream = context.contentResolver.openOutputStream(uri)
                ?: return@withContext Result.failure(IllegalStateException("Unable to open destination file for JSON export."))
            outputStream.use { out ->
                BufferedWriter(OutputStreamWriter(out, StandardCharsets.UTF_8)).use { writer ->
                    writer.write(json.encodeToString(BackupPayload.serializer(), payload))
                }
            }
            Result.success(nonEmptyGroups.size to totalRecords)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("JSON backup failed: ${e.localizedMessage ?: "Unknown error"}"))
        }
    }

    suspend fun exportCsv(
        uri: Uri,
        listGroups: List<SortingListBackupData>
    ): Result<Pair<Int, Int>> = withContext(Dispatchers.IO) {
        try {
            val nonEmptyGroups = listGroups.filter { it.records.isNotEmpty() }
            val totalRecords = nonEmptyGroups.sumOf { it.records.size }
            val outputStream = context.contentResolver.openOutputStream(uri)
                ?: return@withContext Result.failure(IllegalStateException("Unable to open destination file for CSV export."))
            outputStream.use { out ->
                BufferedWriter(OutputStreamWriter(out, StandardCharsets.UTF_8)).use { writer ->
                    writer.write("Sorting List,Village Name,Delivery Post Office,Account Office,District,PIN Code")
                    writer.newLine()
                    for (group in nonEmptyGroups) {
                        for (record in group.records) {
                            val row = listOf(
                                csvEscape(group.list.name),
                                csvEscape(record.villageName),
                                csvEscape(record.deliveryPostOffice),
                                csvEscape(record.accountOffice),
                                csvEscape(record.district),
                                csvEscape(record.pinCode)
                            ).joinToString(",")
                            writer.write(row)
                            writer.newLine()
                        }
                    }
                }
            }
            Result.success(nonEmptyGroups.size to totalRecords)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("CSV backup failed: ${e.localizedMessage ?: "Unknown error"}"))
        }
    }

    suspend fun inspectBackupFile(
        uri: Uri,
        fileName: String,
        existingKeysByListName: Map<String, Set<DedupKey>>
    ): Result<RestorePreview> = withContext(Dispatchers.IO) {
        try {
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(IllegalArgumentException("Unable to open selected backup file."))

            val rawContent = inputStream.use { input ->
                BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8)).readText()
            }.removePrefix("\uFEFF").trim()

            if (rawContent.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("The selected backup file is empty."))
            }

            val isJson = fileName.endsWith(".json", ignoreCase = true) ||
                rawContent.startsWith("{") || rawContent.startsWith("[")

            val format = if (isJson) BackupFormat.JSON else BackupFormat.CSV
            val fallbackListName = deriveFallbackListName(fileName)

            val (rawGroups, skippedInvalid) = if (format == BackupFormat.JSON) {
                parseJsonBackup(rawContent, fallbackListName)
            } else {
                parseCsvBackup(rawContent, fallbackListName)
            }

            if (rawGroups.isEmpty() || rawGroups.all { it.second.isEmpty() }) {
                return@withContext Result.failure(
                    IllegalArgumentException("No valid postal records found in this ${format.name} backup.")
                )
            }

            // Merge duplicate list names case-insensitively while preserving order, and dedup records per list
            val normalizedGroups = LinkedHashMap<String, Pair<String, MutableList<PostalRecord>>>()
            val seenPerList = HashMap<String, HashSet<DedupKey>>()
            var duplicateInFile = 0

            for ((rawListName, records) in rawGroups) {
                val cleanListName = PostalNormalizer.cleanDisplayText(rawListName)
                    .ifBlank { fallbackListName }
                val listKey = cleanListName.lowercase()
                val bucket = normalizedGroups.getOrPut(listKey) { cleanListName to mutableListOf() }
                val seenInThisList = seenPerList.getOrPut(listKey) { HashSet() }

                for (record in records) {
                    val normalized = PostalNormalizer.normalizeRecord(record)
                    val dedupKey = PostalNormalizer.dedupKey(normalized)
                    if (!seenInThisList.add(dedupKey)) {
                        duplicateInFile++
                    } else {
                        bucket.second.add(normalized)
                    }
                }
            }

            val listGroups = mutableListOf<RestoredSortingListGroup>()
            val allUniqueParsed = mutableListOf<PostalRecord>()
            var totalDuplicateInDb = 0

            for ((listKey, pair) in normalizedGroups) {
                val (displayName, records) = pair
                if (records.isEmpty()) continue
                val existingInList = existingKeysByListName[listKey].orEmpty()
                var dupInListDb = 0
                for (record in records) {
                    if (PostalNormalizer.dedupKey(record) in existingInList) {
                        dupInListDb++
                    }
                }
                totalDuplicateInDb += dupInListDb
                allUniqueParsed.addAll(records)
                listGroups.add(
                    RestoredSortingListGroup(
                        listName = displayName,
                        records = records,
                        newCount = records.size - dupInListDb,
                        duplicateInDbCount = dupInListDb
                    )
                )
            }

            Result.success(
                RestorePreview(
                    fileName = fileName,
                    format = format,
                    listGroups = listGroups,
                    parsedRecords = allUniqueParsed,
                    uniqueNewCount = allUniqueParsed.size - totalDuplicateInDb,
                    duplicateInDbCount = totalDuplicateInDb,
                    duplicateInFileCount = duplicateInFile,
                    invalidRowsSkipped = skippedInvalid
                )
            )
        } catch (e: Exception) {
            Result.failure(
                IllegalArgumentException("Corrupted or invalid backup file: ${e.localizedMessage ?: "cannot parse data."}")
            )
        }
    }

    private fun parseJsonBackup(
        content: String,
        fallbackListName: String
    ): Pair<List<Pair<String, List<PostalRecord>>>, Int> {
        var invalid = 0

        if (content.startsWith("[")) {
            val dtos = json.decodeFromString<List<BackupRecordDto>>(content)
            val grouped = groupDtosByListName(dtos, fallbackListName) { invalid++ }
            return grouped to invalid
        }

        val payload = json.decodeFromString<BackupPayload>(content)
        if (payload.sortingLists.isNotEmpty()) {
            val groups = payload.sortingLists.mapNotNull { listDto ->
                val listName = PostalNormalizer.cleanDisplayText(listDto.name)
                    .ifBlank { fallbackListName }
                val valid = validateAndNormalizeDtos(listDto.records) { invalid++ }
                if (valid.isEmpty()) null else listName to valid
            }
            return groups to invalid
        }

        val grouped = groupDtosByListName(payload.records, fallbackListName) { invalid++ }
        return grouped to invalid
    }

    private fun groupDtosByListName(
        dtos: List<BackupRecordDto>,
        fallbackListName: String,
        onInvalid: () -> Unit
    ): List<Pair<String, List<PostalRecord>>> {
        val grouped = LinkedHashMap<String, Pair<String, MutableList<PostalRecord>>>()
        for (dto in dtos) {
            val normalized = PostalNormalizer.normalizeRecord(
                PostalRecord(
                    villageName = dto.villageName,
                    deliveryPostOffice = dto.deliveryPostOffice,
                    accountOffice = dto.accountOffice,
                    district = dto.district,
                    pinCode = dto.pinCode
                )
            )
            if (isMinimallyValid(normalized)) {
                val listName = PostalNormalizer.cleanDisplayText(dto.listName)
                    .ifBlank { fallbackListName }
                val bucket = grouped.getOrPut(listName.lowercase()) { listName to mutableListOf() }
                bucket.second.add(normalized)
            } else {
                onInvalid()
            }
        }
        return grouped.values.toList()
    }

    private fun validateAndNormalizeDtos(
        dtos: List<BackupRecordDto>,
        onInvalid: () -> Unit
    ): List<PostalRecord> {
        val valid = mutableListOf<PostalRecord>()
        for (dto in dtos) {
            val normalized = PostalNormalizer.normalizeRecord(
                PostalRecord(
                    villageName = dto.villageName,
                    deliveryPostOffice = dto.deliveryPostOffice,
                    accountOffice = dto.accountOffice,
                    district = dto.district,
                    pinCode = dto.pinCode
                )
            )
            if (isMinimallyValid(normalized)) {
                valid.add(normalized)
            } else {
                onInvalid()
            }
        }
        return valid
    }

    private fun parseCsvBackup(
        content: String,
        fallbackListName: String
    ): Pair<List<Pair<String, List<PostalRecord>>>, Int> {
        val lines = parseCsvRecords(content)
        if (lines.isEmpty()) return emptyList<Pair<String, List<PostalRecord>>>() to 0

        val headerCells = lines.first()
        val headerMap = PostalTextRecordParser.detectHeaderMapping(headerCells)
            ?: throw IllegalArgumentException(
                "Invalid CSV header. Expected columns: Village Name, Delivery Post Office, Account Office, District, PIN Code."
            )

        val listNameColIndex = headerCells.indexOfFirst { cell ->
            val norm = PostalNormalizer.cleanDisplayText(cell)
                .lowercase()
                .replace(Regex("""[^a-z0-9]"""), "")
            norm in setOf("sortinglist", "sortinglistname", "listname", "list")
        }.takeIf { it >= 0 }

        val grouped = LinkedHashMap<String, Pair<String, MutableList<PostalRecord>>>()
        var invalid = 0
        for (row in lines.drop(1)) {
            if (row.all { it.isBlank() }) continue
            var village = ""
            var deliveryPo = ""
            var accountOffice = ""
            var district = ""
            var pinCode = ""

            headerMap.forEach { (idx, col) ->
                val value = row.getOrNull(idx).orEmpty()
                when (col) {
                    PostalTextRecordParser.TargetColumn.VILLAGE -> village = value
                    PostalTextRecordParser.TargetColumn.DELIVERY_PO -> deliveryPo = value
                    PostalTextRecordParser.TargetColumn.ACCOUNT_OFFICE -> accountOffice = value
                    PostalTextRecordParser.TargetColumn.DISTRICT -> district = value
                    PostalTextRecordParser.TargetColumn.PIN_CODE -> pinCode = value
                    PostalTextRecordParser.TargetColumn.IGNORE -> Unit
                }
            }

            val record = PostalNormalizer.normalizeRecord(
                PostalRecord(
                    villageName = village,
                    deliveryPostOffice = deliveryPo,
                    accountOffice = accountOffice,
                    district = district,
                    pinCode = pinCode
                )
            )
            if (isMinimallyValid(record)) {
                val rawListName = listNameColIndex?.let { row.getOrNull(it) }.orEmpty()
                val listName = PostalNormalizer.cleanDisplayText(rawListName)
                    .ifBlank { fallbackListName }
                val bucket = grouped.getOrPut(listName.lowercase()) { listName to mutableListOf() }
                bucket.second.add(record)
            } else {
                invalid++
            }
        }
        return grouped.values.toList() to invalid
    }

    private fun deriveFallbackListName(fileName: String): String {
        val base = fileName.substringBeforeLast('.').trim()
        if (base.isBlank() || base.startsWith("sorting_helper", ignoreCase = true)) {
            return "Restored Sorting List"
        }
        val cleaned = base
            .replace(Regex("""_backup_\d{8}_\d{4}$""", RegexOption.IGNORE_CASE), "")
            .replace('_', ' ')
            .trim()
        return PostalNormalizer.cleanDisplayText(cleaned).ifBlank { "Restored Sorting List" }
    }

    private fun isMinimallyValid(record: PostalRecord): Boolean {
        return record.villageName.isNotBlank() ||
            record.deliveryPostOffice.isNotBlank() ||
            record.pinCode.isNotBlank()
    }

    private fun csvEscape(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuotes) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    private fun parseCsvRecords(content: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < content.length) {
            val ch = content[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < content.length && content[i + 1] == '"') {
                        currentField.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    currentRow.add(currentField.toString())
                    currentField.setLength(0)
                }
                (ch == '\n' || ch == '\r') && !inQuotes -> {
                    if (ch == '\r' && i + 1 < content.length && content[i + 1] == '\n') {
                        i++
                    }
                    currentRow.add(currentField.toString())
                    currentField.setLength(0)
                    if (currentRow.any { it.isNotBlank() }) {
                        rows.add(currentRow)
                    }
                    currentRow = mutableListOf()
                }
                else -> currentField.append(ch)
            }
            i++
        }
        currentRow.add(currentField.toString())
        if (currentRow.any { it.isNotBlank() }) {
            rows.add(currentRow)
        }
        return rows
    }
}
