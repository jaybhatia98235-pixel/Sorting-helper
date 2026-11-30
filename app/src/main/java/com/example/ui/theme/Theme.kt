package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = IndiaPostRed,
    onPrimary = PaperWhite,
    primaryContainer = IndiaPostRedSoft,
    onPrimaryContainer = IndiaPostRedDeep,
    secondary = IndiaPostYellow,
    onSecondary = InkPrimary,
    secondaryContainer = IndiaPostYellowSoft,
    onSecondaryContainer = InkPrimary,
    tertiary = IndiaPostRedDark,
    onTertiary = PaperWhite,
    background = PaperCream,
    onBackground = InkPrimary,
    surface = PaperWhite,
    onSurface = InkPrimary,
    surfaceVariant = SurfaceSubtle,
    onSurfaceVariant = InkSecondary,
    outline = OutlineWarm,
    error = Color(0xFFB3261E),
    onError = PaperWhite
)

private val DarkColorScheme = darkColorScheme(
    primary = IndiaPostRedLight,
    onPrimary = DarkBackground,
    primaryContainer = IndiaPostRedContainerDark,
    onPrimaryContainer = PaperWhite,
    secondary = IndiaPostYellowLight,
    onSecondary = DarkBackground,
    secondaryContainer = IndiaPostYellowContainerDark,
    onSecondaryContainer = IndiaPostYellowLight,
    tertiary = IndiaPostRed,
    onTertiary = PaperWhite,
    background = DarkBackground,
    onBackground = DarkInkPrimary,
    surface = DarkSurface,
    onSurface = DarkInkPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkInkSecondary,
    outline = DarkOutline,
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410)
)

val SortingHelperShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun SortingHelperTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SortingHelperTypography,
        shapes = SortingHelperShapes,
        content = content
    )
}
