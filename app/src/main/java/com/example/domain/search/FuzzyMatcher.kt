package com.example.domain.search

import com.example.domain.normalizer.PostalNormalizer
import kotlin.math.max
import kotlin.math.min

object FuzzyMatcher {

    private val postalNoiseWords = setOf(
        "post", "office", "po", "p.o", "p.o.", "bo", "b.o", "so", "s.o", "ho", "h.o", "gpo",
        "village", "gram", "pin", "pincode", "code", "dakghar", "डाकघर", "पोस्ट", "ऑफिस", "गांव", "ग्राम"
    )

    /**
     * Extracts a cleaned query when voice or user includes descriptive words like
     * "Indore Post Office" or "इंदौर पोस्ट ऑफिस", while preserving the original if all words are noise.
     */
    fun extractCorePostalQuery(normalizedQuery: String): String {
        val tokens = normalizedQuery.split(" ").filter { it.isNotBlank() }
        if (tokens.size <= 1) return normalizedQuery
        val filtered = tokens.filterNot { it in postalNoiseWords }
        return if (filtered.isNotEmpty()) filtered.joinToString(" ") else normalizedQuery
    }

    fun tokenize(normalizedQuery: String): List<String> {
        return normalizedQuery
            .split(" ")
            .map { it.trim() }
            .filter { it.isNotEmpty() && it !in postalNoiseWords }
            .ifEmpty { normalizedQuery.split(" ").filter { it.isNotBlank() } }
    }

    /**
     * Optimal String Alignment / Damerau-Levenshtein distance (treats adjacent transpositions as cost 1).
     */
    fun damerauLevenshtein(a: String, b: String): Int {
        if (a == b) return 0
        val n = a.length
        val m = b.length
        if (n == 0) return m
        if (m == 0) return n
        if (kotlin.math.abs(n - m) > 4) return kotlin.math.abs(n - m) + 4

        val d = Array(n + 1) { IntArray(m + 1) }
        for (i in 0..n) d[i][0] = i
        for (j in 0..m) d[0][j] = j

        for (i in 1..n) {
            for (j in 1..m) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var best = min(
                    min(d[i - 1][j] + 1, d[i][j - 1] + 1),
                    d[i - 1][j - 1] + cost
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    best = min(best, d[i - 2][j - 2] + cost)
                }
                d[i][j] = best
            }
        }
        return d[n][m]
    }

    /**
     * Returns similarity score in [0.0, 1.0] or 0.0 if strings are too dissimilar.
     * Checks whole field and individual words inside the field (e.g. "Indore GPO" vs "Indor").
     */
    fun bestTokenSimilarity(query: String, candidateField: String): Float {
        if (query.isBlank() || candidateField.isBlank()) return 0f
        if (query == candidateField) return 1f

        val isNumericQuery = query.all { it.isDigit() }
        val maxLen = max(query.length, candidateField.length)
        if (isNumericQuery) {
            // Strict PIN fuzzy check: only allow edit distance 1 on 5-6 digit queries
            if (query.length < 5) return 0f
            val dist = damerauLevenshtein(query, candidateField)
            return if (dist <= 1) 1f - (dist.toFloat() / maxLen.toFloat()) else 0f
        }

        // Compare against full field and individual words in the field
        val words = candidateField.split(" ", "-", "/", ",").filter { it.length >= 2 }
        val targets = (listOf(candidateField) + words).distinct()

        var bestSim = 0f
        for (target in targets) {
            val targetMaxLen = max(query.length, target.length)
            if (targetMaxLen == 0) continue
            val maxAllowedDist = when {
                targetMaxLen <= 3 -> 0
                targetMaxLen <= 5 -> 1
                targetMaxLen <= 9 -> 2
                else -> 3
            }
            if (kotlin.math.abs(query.length - target.length) > maxAllowedDist) continue
            val dist = damerauLevenshtein(query, target)
            if (dist <= maxAllowedDist) {
                val sim = 1f - (dist.toFloat() / targetMaxLen.toFloat())
                if (sim > bestSim) bestSim = sim
            }
        }
        return if (bestSim >= 0.65f) bestSim else 0f
    }

    fun escapeLikePattern(raw: String): String {
        return raw
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
    }

    fun normalizeQuery(raw: String): String {
        return PostalNormalizer.normalizeKey(raw)
    }
}
