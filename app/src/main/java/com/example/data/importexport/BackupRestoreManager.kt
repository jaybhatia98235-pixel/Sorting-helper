package com.example.data.importexport

import android.content.Context
import android.net.Uri
import com.example.domain.model.BackupFormat
import com.example.domain.model.BackupPayload
import com.example.domain.model.BackupRecordDto
import com.example.domain.model.PostalRecord
import com.example.domain.model.RestorePreview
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

    suspend fun exportJson(uri: Uri, records: List<PostalRecord>): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val payload = BackupPayload(
                exportedAtEpochMs = System.currentTimeMillis(),
                recordCount = records.size,
                records = records.map {
                    BackupRecordDto(
                        villageName = it.villageName,
                        deliveryPostOffice = it.deliveryPostOffice,
                        accountOffice = it.accountOffice,
                        district = it.district,
                        pinCode = it.pinCode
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
            Result.success(records.size)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("JSON backup failed: ${e.localizedMessage ?: "Unknown error"}"))
        }
    }

    suspend fun exportCsv(uri: Uri, records: List<PostalRecord>): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val outputStream = context.contentResolver.openOutputStream(uri)
                ?: return@withContext Result.failure(IllegalStateException("Unable to open destination file for CSV export."))
            outputStream.use { out ->
                BufferedWriter(OutputStreamWriter(out, StandardCharsets.UTF_8)).use { writer ->
                    writer.write("Village Name,Delivery Post Office,Account Office,District,PIN Code")
                    writer.newLine()
                    for (record in records) {
                        val row = listOf(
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
            Result.success(records.size)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("CSV backup failed: ${e.localizedMessage ?: "Unknown error"}"))
        }
    }

    suspend fun inspectBackupFile(
        uri: Uri,
        fileName: String,
        existingDbKeys: Set<DedupKey>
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

            val (rawRecords, skippedInvalid) = if (format == BackupFormat.JSON) {
                parseJsonBackup(rawContent)
            } else {
                parseCsvBackup(rawContent)
            }

            if (rawRecords.isEmpty()) {
                return@withContext Result.failure(
                    IllegalArgumentException("No valid postal records found in this ${format.name} backup.")
                )
            }

            val seenInFile = HashSet<DedupKey>()
            val uniqueParsed = mutableListOf<PostalRecord>()
            var duplicateInFile = 0
            var duplicateInDb = 0

            for (record in rawRecords) {
                val normalized = PostalNormalizer.normalizeRecord(record)
                val key = PostalNormalizer.dedupKey(normalized)
                if (!seenInFile.add(key)) {
                    duplicateInFile++
                } else {
                    uniqueParsed.add(normalized)
                    if (key in existingDbKeys) {
                        duplicateInDb++
                    }
                }
            }

            Result.success(
                RestorePreview(
                    fileName = fileName,
                    format = format,
                    parsedRecords = uniqueParsed,
                    uniqueNewCount = uniqueParsed.size - duplicateInDb,
                    duplicateInDbCount = duplicateInDb,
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

    private fun parseJsonBackup(content: String): Pair<List<PostalRecord>, Int> {
        val dtos = if (content.startsWith("[")) {
            json.decodeFromString<List<BackupRecordDto>>(content)
        } else {
            json.decodeFromString<BackupPayload>(content).records
        }

        val valid = mutableListOf<PostalRecord>()
        var invalid = 0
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
                invalid++
            }
        }
        return valid to invalid
    }

    private fun parseCsvBackup(content: String): Pair<List<PostalRecord>, Int> {
        val lines = parseCsvRecords(content)
        if (lines.isEmpty()) return emptyList<PostalRecord>() to 0

        val headerMap = PostalTextRecordParser.detectHeaderMapping(lines.first())
            ?: throw IllegalArgumentException(
                "Invalid CSV header. Expected columns: Village Name, Delivery Post Office, Account Office, District, PIN Code."
            )

        val valid = mutableListOf<PostalRecord>()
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
                valid.add(record)
            } else {
                invalid++
            }
        }
        return valid to invalid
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
