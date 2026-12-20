package fr.fugue.wear.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

val FugueGreen = Color(0xFF4CAF70)
val FugueGreenDark = Color(0xFF2E7D4F)
val FugueAmber = Color(0xFFFFB74D)
val FugueRed = Color(0xFFE57373)
val FugueBackground = Color(0xFF0B0F0C)
val FugueSurface = Color(0xFF1A211C)
val FugueSurfaceHigh = Color(0xFF242E27)
val FugueOnSurface = Color(0xFFE8F0E9)
val FugueOnSurfaceVariant = Color(0xFF9AB0A0)

private val FugueColorScheme = ColorScheme(
    primary = FugueGreen,
    onPrimary = Color.Black,
    primaryContainer = FugueGreenDark,
    onPrimaryContainer = Color.White,
    secondary = FugueAmber,
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF5D4A1F),
    onSecondaryContainer = FugueAmber,
    tertiary = FugueRed,
    onTertiary = Color.Black,
    error = FugueRed,
    onError = Color.Black,
    background = FugueBackground,
    onBackground = FugueOnSurface,
    surfaceContainerLow = FugueBackground,
    surfaceContainer = FugueSurface,
    surfaceContainerHigh = FugueSurfaceHigh,
    onSurface = FugueOnSurface,
    onSurfaceVariant = FugueOnSurfaceVariant,
    outline = FugueOnSurfaceVariant,
    outlineVariant = Color(0xFF3A4A3F)
)

@Composable
fun FugueTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FugueColorScheme,
        content = content
    )
}
