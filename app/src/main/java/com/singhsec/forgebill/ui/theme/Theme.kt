package com.singhsec.forgebill.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Ink = Color(0xFF1C1917)
val Amber = Color(0xFFB45309)
val AmberBright = Color(0xFFF59E0B)
val Paper = Color(0xFFFAF7F2)
val Forest = Color(0xFF14532D)

private val LightColors = lightColorScheme(
    primary = Amber, onPrimary = Color.White,
    primaryContainer = Color(0xFFFDE8D7), onPrimaryContainer = Color(0xFF7C2D12),
    secondary = Forest, onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCFCE7), onSecondaryContainer = Color(0xFF14532D),
    tertiary = Color(0xFF92400E), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7), onTertiaryContainer = Color(0xFF78350F),
    error = Color(0xFFB91C1C), onError = Color.White,
    errorContainer = Color(0xFFFEE2E2), onErrorContainer = Color(0xFF7F1D1D),
    background = Paper, onBackground = Ink,
    surface = Color.White, onSurface = Ink,
    surfaceVariant = Color(0xFFF0E9DE), onSurfaceVariant = Color(0xFF57534E),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBF6EC),
    surfaceContainer = Color(0xFFF7F0E1),
    surfaceContainerHigh = Color(0xFFF0E7D3),
    surfaceContainerHighest = Color(0xFFE8DCC3),
    outline = Color(0xFFD6CDBD), outlineVariant = Color(0xFFE7DFCE),
)
private val DarkColors = darkColorScheme(
    primary = AmberBright, onPrimary = Ink,
    primaryContainer = Color(0xFF7C2D12), onPrimaryContainer = Color(0xFFFDE8D7),
    secondary = Color(0xFF86EFAC), onSecondary = Color(0xFF052E16),
    secondaryContainer = Color(0xFF14532D), onSecondaryContainer = Color(0xFFDCFCE7),
    error = Color(0xFFFCA5A5), onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D), onErrorContainer = Color(0xFFFEE2E2),
    background = Color(0xFF141210), onBackground = Color(0xFFF5F0E8),
    surface = Color(0xFF201C19), onSurface = Color(0xFFF5F0E8),
    surfaceVariant = Color(0xFF2C2622), onSurfaceVariant = Color(0xFFC9BFB2),
    surfaceContainerLowest = Color(0xFF100E0C),
    surfaceContainerLow = Color(0xFF1D1917),
    surfaceContainer = Color(0xFF26211E),
    surfaceContainerHigh = Color(0xFF302A26),
    surfaceContainerHighest = Color(0xFF3B342F),
    outline = Color(0xFF57534E), outlineVariant = Color(0xFF44403C),
)

@Composable
fun HammerBillTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
}
