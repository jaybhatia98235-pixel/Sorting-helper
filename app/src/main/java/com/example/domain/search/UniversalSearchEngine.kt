package com.example.domain.search

import com.example.data.local.PostalRecordDao
import com.example.data.local.PostalRecordEntity
import com.example.domain.model.MatchTier
import com.example.domain.model.SearchQuerySummary
import com.example.domain.model.SearchResultItem
import com.example.domain.model.SearchableField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Universal Search Engine across ONLY:
 * 1. Village Name
 * 2. Delivery Post Office
 * 3. Account Office
 * 4. PIN Code
 *
 * District is NEVER searched, only preserved in returned records.
 */
class UniversalSearchEngine(
    private val dao: PostalRecordDao
) {

    suspend fun search(rawQuery: String, listId: Long? = null): SearchQuerySummary = withContext(Dispatchers.Default) {
        val primaryNorm = FuzzyMatcher.normalizeQuery(rawQuery)
        if (primaryNorm.isBlank()) {
            return@withContext SearchQuerySummary(
                rawQuery = rawQuery,
                effectiveQuery = "",
                results = emptyList(),
                exactCount = 0,
                partialCount = 0,
                fuzzyCount = 0
            )
        }

        val coreNorm = FuzzyMatcher.extractCorePostalQuery(primaryNorm)
        val tokens = FuzzyMatcher.tokenize(primaryNorm)

        // Step 1: Indexed SQL exact + partial query on primary & core query
        val primaryLike = "%${FuzzyMatcher.escapeLikePattern(primaryNorm)}%"
        val coreLike = "%${FuzzyMatcher.escapeLikePattern(coreNorm)}%"

        val candidateMap = LinkedHashMap<Long, PostalRecordEntity>()

        suspend fun fetchExactAndPartial(exact: String, likePattern: String, limit: Int): List<PostalRecordEntity> {
            return if (listId != null) {
                dao.searchExactAndPartialInList(listId, exact, likePattern, limit)
            } else {
                dao.searchExactAndPartial(exact, likePattern, limit)
            }
        }

        fetchExactAndPartial(primaryNorm, primaryLike, limit = 300).forEach {
            candidateMap[it.id] = it
        }
        if (coreNorm != primaryNorm && coreNorm.length >= 2) {
            fetchExactAndPartial(coreNorm, coreLike, limit = 250).forEach {
                candidateMap[it.id] = it
            }
        }

        // Token-level partial fetch for multi-word queries (e.g. "Indore 452001")
        if (tokens.size > 1) {
            for (token in tokens.take(3)) {
                if (token.length >= 2) {
                    val tokenLike = "%${FuzzyMatcher.escapeLikePattern(token)}%"
                    fetchExactAndPartial(token, tokenLike, limit = 150).forEach {
                        candidateMap[it.id] = it
                    }
                }
            }
        }

        // Step 2: Fuzzy SQL candidate narrowing when needed (for typos like "Indor" -> "Indore")
        if (candidateMap.size < 60 && coreNorm.length >= 3) {
            val hintA = "${FuzzyMatcher.escapeLikePattern(coreNorm.take(2))}%"
            val hintB = "%${FuzzyMatcher.escapeLikePattern(coreNorm.takeLast(2))}"
            val midStart = (coreNorm.length / 2 - 1).coerceAtLeast(0)
            val midChunk = coreNorm.substring(midStart, (midStart + 2).coerceAtMost(coreNorm.length))
            val hintC = "%${FuzzyMatcher.escapeLikePattern(midChunk)}%"

            val fuzzyRows = if (listId != null) {
                dao.searchFuzzyCandidatesInList(listId, hintA, hintB, hintC, limit = 450)
            } else {
                dao.searchFuzzyCandidates(hintA, hintB, hintC, limit = 450)
            }
            fuzzyRows.forEach {
                candidateMap[it.id] = it
            }

            // If still very few candidates on smaller/medium local DBs, inspect bounded sample
            if (candidateMap.size < 25) {
                val totalCount = if (listId != null) dao.getCountByList(listId) else dao.getCount()
                if (totalCount <= 2500) {
                    val sampleRows = if (listId != null) {
                        dao.getBoundedSampleInList(listId, 2500)
                    } else {
                        dao.getBoundedSample(2500)
                    }
                    sampleRows.forEach {
                        candidateMap[it.id] = it
                    }
                }
            }
        }

        // Step 3: Score & rank across Exact (Tier 1) -> Partial (Tier 2) -> Fuzzy (Tier 3)
        val scored = candidateMap.values.mapNotNull { entity ->
            scoreEntity(entity, primaryNorm, coreNorm, tokens)
        }.sortedWith(
            compareBy<SearchResultItem>(
                { it.matchTier.ordinal },
                { -it.score },
                { it.record.villageName.lowercase() },
                { it.record.pinCode }
            )
        )

        SearchQuerySummary(
            rawQuery = rawQuery,
            effectiveQuery = coreNorm,
            results = scored,
            exactCount = scored.count { it.matchTier == MatchTier.EXACT },
            partialCount = scored.count { it.matchTier == MatchTier.PARTIAL },
            fuzzyCount = scored.count { it.matchTier == MatchTier.FUZZY }
        )
    }

    private fun scoreEntity(
        entity: PostalRecordEntity,
        primaryQuery: String,
        coreQuery: String,
        tokens: List<String>
    ): SearchResultItem? {
        val fields = listOf(
            SearchableField.VILLAGE to entity.villageNorm,
            SearchableField.DELIVERY_PO to entity.deliveryPoNorm,
            SearchableField.ACCOUNT_OFFICE to entity.accountOfficeNorm,
            SearchableField.PIN_CODE to entity.pinCodeNorm
        )

        val queriesToCheck = if (coreQuery != primaryQuery) {
            listOf(primaryQuery to 1.0f, coreQuery to 0.92f)
        } else {
            listOf(primaryQuery to 1.0f)
        }

        var bestTier: MatchTier? = null
        var bestScore = 0
        val matchedFields = mutableSetOf<SearchableField>()

        for ((q, weightMultiplier) in queriesToCheck) {
            if (q.isBlank()) continue

            for ((field, value) in fields) {
                if (value.isBlank()) continue

                val fieldBaseBonus = when (field) {
                    SearchableField.PIN_CODE -> 40
                    SearchableField.VILLAGE -> 35
                    SearchableField.DELIVERY_PO -> 25
                    SearchableField.ACCOUNT_OFFICE -> 15
                }

                // Tier 1: Exact Match
                if (value == q) {
                    matchedFields.add(field)
                    val score = ((1000 + fieldBaseBonus) * weightMultiplier).toInt()
                    if (bestTier == null || bestTier.ordinal > MatchTier.EXACT.ordinal || score > bestScore) {
                        bestTier = MatchTier.EXACT
                        bestScore = score
                    }
                    continue
                }

                // Tier 2: Partial Match (Prefix > Word-start > Contains)
                if (value.contains(q)) {
                    matchedFields.add(field)
                    val partialBonus = when {
                        value.startsWith(q) -> 220
                        value.split(" ", "-", "/").any { it.startsWith(q) } -> 160
                        else -> 90
                    }
                    val lengthCloseness = ((q.length.toFloat() / value.length.coerceAtLeast(1)) * 60).toInt()
                    val score = ((500 + partialBonus + fieldBaseBonus + lengthCloseness) * weightMultiplier).toInt()
                    if (bestTier == null || bestTier.ordinal > MatchTier.PARTIAL.ordinal || (bestTier == MatchTier.PARTIAL && score > bestScore)) {
                        bestTier = MatchTier.PARTIAL
                        bestScore = score
                    }
                    continue
                }

                // Tier 3: Fuzzy Match
                if (q.length >= 3) {
                    val sim = FuzzyMatcher.bestTokenSimilarity(q, value)
                    if (sim > 0f) {
                        matchedFields.add(field)
                        val score = ((100 + (sim * 300).toInt() + fieldBaseBonus) * weightMultiplier).toInt()
                        if (bestTier == null || (bestTier == MatchTier.FUZZY && score > bestScore)) {
                            bestTier = MatchTier.FUZZY
                            bestScore = score
                        }
                    }
                }
            }
        }

        // Multi-token partial support (e.g., "Indore 452001" where one token hits Village/PO and another hits PIN)
        if (tokens.size > 1) {
            val allTokensMatched = tokens.all { token ->
                fields.any { (field, value) ->
                    val hit = value.contains(token)
                    if (hit) matchedFields.add(field)
                    hit
                }
            }
            if (allTokensMatched) {
                val multiScore = 780
                if (bestTier == null || bestTier.ordinal > MatchTier.PARTIAL.ordinal || (bestTier == MatchTier.PARTIAL && multiScore > bestScore)) {
                    bestTier = MatchTier.PARTIAL
                    bestScore = multiScore
                }
            }
        }

        val finalTier = bestTier ?: return null
        return SearchResultItem(
            record = entity.toDomain(),
            matchTier = finalTier,
            matchedFields = matchedFields,
            score = bestScore
        )
    }
}
