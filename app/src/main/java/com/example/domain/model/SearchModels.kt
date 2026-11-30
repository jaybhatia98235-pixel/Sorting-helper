package com.example.domain.model

enum class MatchTier(val label: String) {
    EXACT("Exact Match"),
    PARTIAL("Partial Match"),
    FUZZY("Similar Match")
}

enum class SearchableField {
    VILLAGE,
    DELIVERY_PO,
    ACCOUNT_OFFICE,
    PIN_CODE
}

data class SearchResultItem(
    val record: PostalRecord,
    val matchTier: MatchTier,
    val matchedFields: Set<SearchableField>,
    val score: Int
)

data class SearchQuerySummary(
    val rawQuery: String,
    val effectiveQuery: String,
    val results: List<SearchResultItem>,
    val exactCount: Int,
    val partialCount: Int,
    val fuzzyCount: Int
)
