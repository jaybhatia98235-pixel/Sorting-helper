package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
import com.example.ui.theme.IndiaPostHighlightBg
import com.example.ui.theme.IndiaPostRed
import com.example.ui.theme.IndiaPostRedSoft
import com.example.ui.theme.IndiaPostYellowDark
import com.example.ui.theme.IndiaPostYellowSoft
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusGreenSoft

@Composable
fun PostalRecordListItem(
    item: SearchResultItem,
    highlightQuery: String,
    modifier: Modifier = Modifier
) {
    val record = item.record
    val tokens = remember(highlightQuery) {
        val norm = FuzzyMatcher.normalizeQuery(highlightQuery)
        val core = FuzzyMatcher.extractCorePostalQuery(norm)
        (listOf(norm, core) + FuzzyMatcher.tokenize(norm))
            .filter { it.length >= 2 }
            .distinct()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Top line: Village Name + Match Tier pill + PIN Code badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = highlightMatches(
                        text = record.villageName.ifBlank { "—" },
                        tokens = if (SearchableField.VILLAGE in item.matchedFields) tokens else emptyList(),
                        highlightBg = IndiaPostHighlightBg,
                        highlightFg = Color(0xFF1C1917)
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // PIN Code badge (searchable field)
            val pinMatched = SearchableField.PIN_CODE in item.matchedFields
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (pinMatched) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = record.pinCode.ifBlank { "------" },
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (pinMatched) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Compact structured postal sorting details
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                LabeledPostalLine(
                    label = "Delivery PO",
                    value = record.deliveryPostOffice,
                    tokens = if (SearchableField.DELIVERY_PO in item.matchedFields) tokens else emptyList()
                )
                LabeledPostalLine(
                    label = "Account Office",
                    value = record.accountOffice,
                    tokens = if (SearchableField.ACCOUNT_OFFICE in item.matchedFields) tokens else emptyList()
                )
                // District is displayed clearly, NEVER highlighted or searched
                LabeledPostalLine(
                    label = "District",
                    value = record.district,
                    tokens = emptyList()
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            MatchTierPill(tier = item.matchTier)
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), thickness = 0.8.dp)
}

@Composable
private fun LabeledPostalLine(
    label: String,
    value: String,
    tokens: List<String>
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
                highlightBg = IndiaPostHighlightBg,
                highlightFg = Color(0xFF1C1917)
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
    val (bg, fg, label) = when (tier) {
        MatchTier.EXACT -> Triple(StatusGreenSoft, StatusGreen, "Exact")
        MatchTier.PARTIAL -> Triple(IndiaPostYellowSoft, IndiaPostYellowDark, "Partial")
        MatchTier.FUZZY -> Triple(IndiaPostRedSoft, IndiaPostRed, "Similar")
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
