package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.MatchTier
import com.example.domain.model.SearchResultItem
import com.example.domain.model.SearchableField
import com.example.domain.search.FuzzyMatcher
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.SortingHelperThemeTokens

@Composable
fun PostalRecordListItem(
    item: SearchResultItem,
    highlightQuery: String,
    modifier: Modifier = Modifier
) {
    val themeColors = SortingHelperThemeTokens.colors
    val record = item.record
    val tokens = remember(highlightQuery) {
        val norm = FuzzyMatcher.normalizeQuery(highlightQuery)
        val core = FuzzyMatcher.extractCorePostalQuery(norm)
        (listOf(norm, core) + FuzzyMatcher.tokenize(norm))
            .filter { it.length >= 2 }
            .distinct()
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(10.dp),
        color = themeColors.cardBackground,
        shadowElevation = if (themeColors.isDark) 0.dp else 1.dp,
        border = BorderStroke(1.dp, themeColors.border)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp)
        ) {
            // First line: Village Name prominently on line 1, with PIN Code badge on the right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = highlightMatches(
                        text = record.villageName.ifBlank { "—" },
                        tokens = if (SearchableField.VILLAGE in item.matchedFields) tokens else emptyList(),
                        highlightBg = themeColors.highlightBg,
                        highlightFg = themeColors.highlightFg
                    ),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(8.dp))

                val pinMatched = SearchableField.PIN_CODE in item.matchedFields
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (pinMatched) themeColors.pinMatchedBg else themeColors.pinBadgeBg
                ) {
                    Text(
                        text = record.pinCode.ifBlank { "------" },
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (pinMatched) themeColors.pinMatchedFg else themeColors.pinBadgeFg,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Remaining details below the Village Name first line
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    LabeledPostalLine(
                        label = "Delivery PO",
                        value = record.deliveryPostOffice,
                        tokens = if (SearchableField.DELIVERY_PO in item.matchedFields) tokens else emptyList(),
                        highlightBg = themeColors.highlightBg,
                        highlightFg = themeColors.highlightFg
                    )
                    LabeledPostalLine(
                        label = "Account Office",
                        value = record.accountOffice,
                        tokens = if (SearchableField.ACCOUNT_OFFICE in item.matchedFields) tokens else emptyList(),
                        highlightBg = themeColors.highlightBg,
                        highlightFg = themeColors.highlightFg
                    )
                    // District is displayed clearly, NEVER highlighted or searched
                    LabeledPostalLine(
                        label = "District",
                        value = record.district,
                        tokens = emptyList(),
                        highlightBg = themeColors.highlightBg,
                        highlightFg = themeColors.highlightFg
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                MatchTierPill(tier = item.matchTier)
            }
        }
    }
}

@Composable
private fun LabeledPostalLine(
    label: String,
    value: String,
    tokens: List<String>,
    highlightBg: Color,
    highlightFg: Color
) {
    Row(
        modifier = Modifier.padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$label: ",
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = highlightMatches(
                text = value.ifBlank { "—" },
                tokens = tokens,
                highlightBg = highlightBg,
                highlightFg = highlightFg
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MatchTierPill(tier: MatchTier) {
    val themeColors = SortingHelperThemeTokens.colors
    val (bg, fg, label) = when (tier) {
        MatchTier.EXACT -> Triple(themeColors.statusGreenBg, themeColors.statusGreenFg, "Exact")
        MatchTier.PARTIAL -> Triple(themeColors.partialBadgeBg, themeColors.partialBadgeFg, "Partial")
        MatchTier.FUZZY -> Triple(themeColors.fuzzyBadgeBg, themeColors.fuzzyBadgeFg, "Similar")
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

private fun highlightMatches(
    text: String,
    tokens: List<String>,
    highlightBg: Color,
    highlightFg: Color
): AnnotatedString {
    if (tokens.isEmpty() || text.isBlank()) return AnnotatedString(text)
    val lower = text.lowercase()
    return buildAnnotatedString {
        append(text)
        for (token in tokens) {
            var startIndex = 0
            while (startIndex < lower.length) {
                val found = lower.indexOf(token, startIndex)
                if (found < 0) break
                addStyle(
                    style = SpanStyle(
                        background = highlightBg,
                        color = highlightFg,
                        fontWeight = FontWeight.Bold
                    ),
                    start = found,
                    end = found + token.length
                )
                startIndex = found + token.length
            }
        }
    }
}
