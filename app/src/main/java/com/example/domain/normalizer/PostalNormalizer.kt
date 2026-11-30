package com.example.domain.normalizer

import com.example.domain.model.ImportedRecordDraft
import com.example.domain.model.PostalRecord
import java.util.Locale

data class DedupKey(
    val villageNorm: String,
    val deliveryPoNorm: String,
    val accountOfficeNorm: String,
    val districtNorm: String,
    val pinCodeNorm: String
)

object PostalNormalizer {

    private val multipleWhitespaceRegex = Regex("""[\s\u00A0]+""")
    private val nonDigitOrSpaceRegex = Regex("""[^\d]""")
    private val validPinRegex = Regex("""^[1-9]\d{5}$""")
    private val suspiciousCharsRegex = Regex("""[~`^<>{}\[\]\\|_=+*]{2,}""")

    /**
     * Converts Devanagari / full-width digits to standard ASCII 0-9 digits.
     */
    fun normalizeDigits(input: String): String {
        if (input.isEmpty()) return input
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '०'..'९' -> sb.append(('0'.code + (ch.code - '०'.code)).toChar())
                in '０'..'９' -> sb.append(('0'.code + (ch.code - '０'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Cleans display text without altering valid user casing unnecessarily:
     * - normalizes unicode NBSP and line breaks
     * - collapses multiple spaces
     * - trims leading/trailing spaces
     */
    fun cleanDisplayText(raw: String): String {
        if (raw.isBlank()) return ""
        return raw
            .replace('\u00A0', ' ')
            .replace('\r', ' ')
            .replace('\n', ' ')
            .replace('\t', ' ')
            .replace(multipleWhitespaceRegex, " ")
            .trim()
    }

    /**
     * Cleans common OCR spacing glitches gently (e.g. space before punctuation, multiple spaces).
     */
    fun cleanOcrText(raw: String): String {
        return cleanDisplayText(raw)
            .replace(Regex("""\s+([,.)/])"""), "$1")
            .replace(Regex("""([(])\s+"""), "$1")
            .trim()
    }

    /**
     * Normalizes PIN code formatting:
     * - converts Devanagari/full-width digits
     * - handles Excel numeric strings like "452001.0"
     * - removes spaces/hyphens inside PIN (e.g. "452 001" -> "452001")
     */
    fun normalizePinCode(raw: String): String {
        val trimmed = normalizeDigits(cleanDisplayText(raw))
        if (trimmed.isEmpty()) return ""
        val withoutDecimal = if (trimmed.endsWith(".0") && trimmed.dropLast(2).all { it.isDigit() }) {
            trimmed.dropLast(2)
        } else {
            trimmed
        }
        val digitsOnly = withoutDecimal.replace(nonDigitOrSpaceRegex, "")
        return if (digitsOnly.length == 6) digitsOnly else withoutDecimal.replace(" ", "")
    }

    fun isValidPinCode(pinCode: String): Boolean {
        return validPinRegex.matches(pinCode)
    }

    /**
     * Normalizes a field value for case-insensitive indexed lookup & exact duplicate comparison.
     */
    fun normalizeKey(value: String): String {
        return normalizeDigits(cleanDisplayText(value)).lowercase(Locale.ROOT)
    }

    fun dedupKey(record: PostalRecord): DedupKey {
        return DedupKey(
            villageNorm = normalizeKey(record.villageName),
            deliveryPoNorm = normalizeKey(record.deliveryPostOffice),
            accountOfficeNorm = normalizeKey(record.accountOffice),
            districtNorm = normalizeKey(record.district),
            pinCodeNorm = normalizeKey(normalizePinCode(record.pinCode))
        )
    }

    fun dedupKey(draft: ImportedRecordDraft): DedupKey {
        return DedupKey(
            villageNorm = normalizeKey(draft.villageName),
            deliveryPoNorm = normalizeKey(draft.deliveryPostOffice),
            accountOfficeNorm = normalizeKey(draft.accountOffice),
            districtNorm = normalizeKey(draft.district),
            pinCodeNorm = normalizeKey(normalizePinCode(draft.pinCode))
        )
    }

    fun normalizeRecord(record: PostalRecord): PostalRecord {
        return record.copy(
            villageName = cleanDisplayText(record.villageName),
            deliveryPostOffice = cleanDisplayText(record.deliveryPostOffice),
            accountOffice = cleanDisplayText(record.accountOffice),
            district = cleanDisplayText(record.district),
            pinCode = normalizePinCode(record.pinCode)
        )
    }

    fun assessDraftQuality(
        draftId: Long,
        village: String,
        deliveryPo: String,
        accountOffice: String,
        district: String,
        pinCode: String,
        fromOcr: Boolean = false
    ): ImportedRecordDraft {
        val v = if (fromOcr) cleanOcrText(village) else cleanDisplayText(village)
        val dpo = if (fromOcr) cleanOcrText(deliveryPo) else cleanDisplayText(deliveryPo)
        val ao = if (fromOcr) cleanOcrText(accountOffice) else cleanDisplayText(accountOffice)
        val dist = if (fromOcr) cleanOcrText(district) else cleanDisplayText(district)
        val pin = normalizePinCode(pinCode)

        val issues = mutableListOf<String>()
        if (v.isBlank()) issues += "Missing Village"
        if (dpo.isBlank()) issues += "Missing Delivery PO"
        if (ao.isBlank()) issues += "Missing Account Office"
        if (dist.isBlank()) issues += "Missing District"
        if (pin.isBlank()) {
            issues += "Missing PIN Code"
        } else if (!isValidPinCode(pin)) {
            issues += "Invalid PIN ($pin)"
        }
        if (fromOcr && listOf(v, dpo, ao, dist).any { suspiciousCharsRegex.containsMatchIn(it) }) {
            issues += "Check OCR characters"
        }

        return ImportedRecordDraft(
            draftId = draftId,
            villageName = v,
            deliveryPostOffice = dpo,
            accountOffice = ao,
            district = dist,
            pinCode = pin,
            isSuspicious = issues.isNotEmpty(),
            issueNote = if (issues.isEmpty()) null else issues.joinToString(" • ")
        )
    }
}
