package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = IndiaPostRed,
    onPrimary = PaperWhite,
    primaryContainer = IndiaPostRedSoft,
    onPrimaryContainer = IndiaPostRedDeep,
    secondary = IndiaPostYellow,
    onSecondary = LightPrimaryText,
    secondaryContainer = IndiaPostYellowSoft,
    onSecondaryContainer = LightPrimaryText,
    tertiary = IndiaPostRedDark,
    onTertiary = PaperWhite,
    background = LightMainBackground,
    onBackground = LightPrimaryText,
    surface = LightCardBackground,
    onSurface = LightPrimaryText,
    surfaceVariant = LightSecondarySurface,
    onSurfaceVariant = LightSecondaryText,
    surfaceContainerLowest = LightMainBackground,
    surfaceContainerLow = LightCardBackground,
    surfaceContainer = LightCardBackground,
    surfaceContainerHigh = LightSecondarySurface,
    surfaceContainerHighest = LightSecondarySurface,
    outline = LightBorder,
    outlineVariant = LightBorder,
    inverseSurface = Color(0xFF222222),
    inverseOnSurface = PaperWhite,
    inversePrimary = IndiaPostYellow,
    error = Color(0xFFB3261E),
    onError = PaperWhite
)

private val AmoledDarkColorScheme = darkColorScheme(
    primary = IndiaPostRed,
    onPrimary = AmoledTextPrimary,
    primaryContainer = AmoledRedContainer,
    onPrimaryContainer = AmoledRedAccentText,
    secondary = IndiaPostYellow,
    onSecondary = AmoledBlack,
    secondaryContainer = AmoledSecondarySurface,
    onSecondaryContainer = AmoledTextPrimary,
    tertiary = AmoledRedAccentText,
    onTertiary = AmoledBlack,
    background = AmoledBlack,
    onBackground = AmoledTextPrimary,
    surface = AmoledCardBackground,
    onSurface = AmoledTextPrimary,
    surfaceVariant = AmoledSecondarySurface,
    onSurfaceVariant = AmoledTextSecondary,
    surfaceContainerLowest = AmoledBlack,
    surfaceContainerLow = AmoledCardBackground,
    surfaceContainer = AmoledCardBackground,
    surfaceContainerHigh = AmoledSecondarySurface,
    surfaceContainerHighest = AmoledSecondarySurface,
    outline = AmoledBorder,
    outlineVariant = AmoledBorder,
    inverseSurface = AmoledSecondarySurface,
    inverseOnSurface = AmoledTextPrimary,
    inversePrimary = IndiaPostYellow,
    error = Color(0xFFFF6E6E),
    onError = AmoledBlack
)

@Immutable
data class SortingHelperExtendedColors(
    val isDark: Boolean,
    val mainBackground: Color,
    val cardBackground: Color,
    val secondarySurface: Color,
    val searchInputBackground: Color,
    val bottomBarBackground: Color,
    val border: Color,
    val disabledText: Color,
    val headerTopColor: Color,
    val headerBottomColor: Color,
    val headerContentColor: Color,
    val headerSubtitleColor: Color,
    val headerDividerColor: Color,
    val statusGreenBg: Color,
    val statusGreenFg: Color,
    val statusAmberBg: Color,
    val statusAmberFg: Color,
    val fuzzyBadgeBg: Color,
    val fuzzyBadgeFg: Color,
    val partialBadgeBg: Color,
    val partialBadgeFg: Color,
    val highlightBg: Color,
    val highlightFg: Color,
    val pinBadgeBg: Color,
    val pinBadgeFg: Color,
    val pinMatchedBg: Color,
    val pinMatchedFg: Color,
    val themeToggleBg: Color,
    val themeToggleBorder: Color,
    val themeToggleText: Color,
    val themeToggleIconTint: Color,
    val cardElevation: Dp,
    val barElevation: Dp
)

private val LightExtendedColors = SortingHelperExtendedColors(
    isDark = false,
    mainBackground = LightMainBackground,
    cardBackground = LightCardBackground,
    secondarySurface = LightSecondarySurface,
    searchInputBackground = LightCardBackground,
    bottomBarBackground = LightMainBackground,
    border = LightBorder,
    disabledText = LightDisabledText,
    headerTopColor = IndiaPostRedDark,
    headerBottomColor = IndiaPostRed,
    headerContentColor = PaperWhite,
    headerSubtitleColor = PaperWhite.copy(alpha = 0.90f),
    headerDividerColor = Color.Transparent,
    statusGreenBg = StatusGreenSoft,
    statusGreenFg = StatusGreen,
    statusAmberBg = StatusAmberSoft,
    statusAmberFg = StatusAmber,
    fuzzyBadgeBg = IndiaPostRedSoft,
    fuzzyBadgeFg = IndiaPostRed,
    partialBadgeBg = IndiaPostYellowSoft,
    partialBadgeFg = IndiaPostYellowDark,
    highlightBg = IndiaPostHighlightBg,
    highlightFg = LightPrimaryText,
    pinBadgeBg = IndiaPostRedSoft,
    pinBadgeFg = IndiaPostRedDeep,
    pinMatchedBg = IndiaPostYellow,
    pinMatchedFg = LightPrimaryText,
    themeToggleBg = IndiaPostYellowSubtle,
    themeToggleBorder = IndiaPostYellow,
    themeToggleText = LightPrimaryText,
    themeToggleIconTint = LightPrimaryText,
    cardElevation = 2.dp,
    barElevation = 8.dp
)

private val AmoledDarkExtendedColors = SortingHelperExtendedColors(
    isDark = true,
    mainBackground = AmoledBlack,
    cardBackground = AmoledCardBackground,
    secondarySurface = AmoledSecondarySurface,
    searchInputBackground = AmoledSearchInputBackground,
    bottomBarBackground = AmoledBlack,
    border = AmoledBorder,
    disabledText = AmoledTextDisabled,
    headerTopColor = AmoledBlack,
    headerBottomColor = AmoledBlack,
    headerContentColor = AmoledTextPrimary,
    headerSubtitleColor = AmoledTextSecondary,
    headerDividerColor = AmoledBorder,
    statusGreenBg = AmoledStatusGreenSoft,
    statusGreenFg = AmoledStatusGreen,
    statusAmberBg = AmoledStatusAmberSoft,
    statusAmberFg = AmoledStatusAmber,
    fuzzyBadgeBg = AmoledRedContainer,
    fuzzyBadgeFg = AmoledRedAccentText,
    partialBadgeBg = AmoledYellowContainer,
    partialBadgeFg = IndiaPostYellow,
    highlightBg = IndiaPostYellow,
    highlightFg = AmoledBlack,
    pinBadgeBg = AmoledSecondarySurface,
    pinBadgeFg = AmoledTextPrimary,
    pinMatchedBg = IndiaPostYellow,
    pinMatchedFg = AmoledBlack,
    themeToggleBg = AmoledSecondarySurface,
    themeToggleBorder = IndiaPostYellow,
    themeToggleText = AmoledTextPrimary,
    themeToggleIconTint = IndiaPostYellow,
    cardElevation = 0.dp,
    barElevation = 0.dp
)

private val LocalSortingHelperColors = staticCompositionLocalOf { LightExtendedColors }

val SortingHelperShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

object SortingHelperThemeTokens {
    val colors: SortingHelperExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalSortingHelperColors.current
}

@Composable
private fun animateThemeColor(target: Color): Color {
    val color by animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 180),
        label = "theme_color_transition"
    )
    return color
}

@Composable
private fun animatedColorScheme(base: ColorScheme): ColorScheme = base.copy(
    primary = animateThemeColor(base.primary),
    onPrimary = animateThemeColor(base.onPrimary),
    primaryContainer = animateThemeColor(base.primaryContainer),
    onPrimaryContainer = animateThemeColor(base.onPrimaryContainer),
    secondary = animateThemeColor(base.secondary),
    onSecondary = animateThemeColor(base.onSecondary),
    secondaryContainer = animateThemeColor(base.secondaryContainer),
    onSecondaryContainer = animateThemeColor(base.onSecondaryContainer),
    background = animateThemeColor(base.background),
    onBackground = animateThemeColor(base.onBackground),
    surface = animateThemeColor(base.surface),
    onSurface = animateThemeColor(base.onSurface),
    surfaceVariant = animateThemeColor(base.surfaceVariant),
    onSurfaceVariant = animateThemeColor(base.onSurfaceVariant),
    surfaceContainerLowest = animateThemeColor(base.surfaceContainerLowest),
    surfaceContainerLow = animateThemeColor(base.surfaceContainerLow),
    surfaceContainer = animateThemeColor(base.surfaceContainer),
    surfaceContainerHigh = animateThemeColor(base.surfaceContainerHigh),
    surfaceContainerHighest = animateThemeColor(base.surfaceContainerHighest),
    outline = animateThemeColor(base.outline),
    outlineVariant = animateThemeColor(base.outlineVariant)
)

@Composable
fun SortingHelperTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val targetScheme = if (darkTheme) AmoledDarkColorScheme else LightColorScheme
    val targetExtended = if (darkTheme) AmoledDarkExtendedColors else LightExtendedColors

    val colorScheme = animatedColorScheme(targetScheme)
    val extendedColors = targetExtended.copy(
        mainBackground = animateThemeColor(targetExtended.mainBackground),
        cardBackground = animateThemeColor(targetExtended.cardBackground),
        secondarySurface = animateThemeColor(targetExtended.secondarySurface),
        searchInputBackground = animateThemeColor(targetExtended.searchInputBackground),
        bottomBarBackground = animateThemeColor(targetExtended.bottomBarBackground),
        border = animateThemeColor(targetExtended.border),
        headerTopColor = animateThemeColor(targetExtended.headerTopColor),
        headerBottomColor = animateThemeColor(targetExtended.headerBottomColor),
        headerContentColor = animateThemeColor(targetExtended.headerContentColor),
        headerSubtitleColor = animateThemeColor(targetExtended.headerSubtitleColor),
        headerDividerColor = animateThemeColor(targetExtended.headerDividerColor),
        themeToggleBg = animateThemeColor(targetExtended.themeToggleBg),
        themeToggleBorder = animateThemeColor(targetExtended.themeToggleBorder),
        themeToggleText = animateThemeColor(targetExtended.themeToggleText),
        themeToggleIconTint = animateThemeColor(targetExtended.themeToggleIconTint)
    )

    CompositionLocalProvider(LocalSortingHelperColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SortingHelperTypography,
            shapes = SortingHelperShapes,
            content = content
        )
    }
}
