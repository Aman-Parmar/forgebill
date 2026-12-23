package com.singhsec.forgebill.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.singhsec.forgebill.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * HammerBill design tokens — "the jobsite ledger".
 *
 * Industrial premium: steel charcoal, work-order paper, and safety yellow used
 * the way markings are used on a tool — sparingly, to point at what matters.
 * Surfaces are squared-off plates and ruled ledger rows, never soft card stacks.
 * Money is always tabular and oversized; status is a stamp, not a chip.
 */
object Hb {
    val Steel = Color(0xFF171A1D)
    val SteelRaised = Color(0xFF22262B)
    val SteelLine = Color(0xFF343A41)
    val Paper = Color(0xFFF4F1E8)
    val PaperRaised = Color(0xFFFFFDF6)
    val PaperLine = Color(0xFFD8D2C2)
    val Ink = Color(0xFF171A1D)
    val InkSoft = Color(0xFF555B60)
    val Safety = Color(0xFFFFC400)
    val SafetyDeep = Color(0xFF8A6500)
    val StampGreen = Color(0xFF1E7A34)
    val StampRed = Color(0xFFB3261E)
    val StampBlue = Color(0xFF24507E)
    val StampAmber = Color(0xFF9A6200)
    val StampGrey = Color(0xFF5B6066)
    val JobsiteBlack = Color(0xFF0B0D0F)
}

private val LightColors = lightColorScheme(
    primary = Hb.Safety, onPrimary = Hb.Steel,
    primaryContainer = Color(0xFFFFE58A), onPrimaryContainer = Hb.Steel,
    secondary = Hb.Steel, onSecondary = Hb.Paper,
    secondaryContainer = Color(0xFFE3DED0), onSecondaryContainer = Hb.Ink,
    tertiary = Hb.SafetyDeep, onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFF0BF), onTertiaryContainer = Color(0xFF4D3800),
    error = Hb.StampRed, onError = Color.White,
    errorContainer = Color(0xFFF9DEDC), onErrorContainer = Color(0xFF5F1410),
    background = Hb.Paper, onBackground = Hb.Ink,
    surface = Hb.PaperRaised, onSurface = Hb.Ink,
    surfaceVariant = Color(0xFFECE7D8), onSurfaceVariant = Hb.InkSoft,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBF8EF),
    surfaceContainer = Color(0xFFF1ECDD),
    surfaceContainerHigh = Color(0xFFE9E2CF),
    surfaceContainerHighest = Color(0xFFDFD6BC),
    outline = Color(0xFF8A8574), outlineVariant = Hb.PaperLine,
    inverseSurface = Hb.Steel, inverseOnSurface = Hb.Paper,
    inversePrimary = Hb.Safety,
)

private val DarkColors = darkColorScheme(
    primary = Hb.Safety, onPrimary = Hb.Steel,
    primaryContainer = Color(0xFF4D3D00), onPrimaryContainer = Color(0xFFFFE58A),
    secondary = Color(0xFFC9CDD2), onSecondary = Hb.Steel,
    secondaryContainer = Hb.SteelRaised, onSecondaryContainer = Hb.Paper,
    tertiary = Hb.Safety, onTertiary = Hb.Steel,
    tertiaryContainer = Color(0xFF3D3000), onTertiaryContainer = Color(0xFFFFE58A),
    error = Color(0xFFFF8A80), onError = Color(0xFF3B0A08),
    errorContainer = Color(0xFF5F1B16), onErrorContainer = Color(0xFFF9DEDC),
    background = Hb.JobsiteBlack, onBackground = Hb.Paper,
    surface = Color(0xFF14171A), onSurface = Hb.Paper,
    surfaceVariant = Hb.SteelRaised, onSurfaceVariant = Color(0xFFB9BEC4),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF111417),
    surfaceContainer = Color(0xFF191D21),
    surfaceContainerHigh = Color(0xFF22262B),
    surfaceContainerHighest = Color(0xFF2C3138),
    outline = Color(0xFF6E757D), outlineVariant = Hb.SteelLine,
    inverseSurface = Hb.Paper, inverseOnSurface = Hb.Ink,
    inversePrimary = Hb.SafetyDeep,
)

/** Squared plates. Nothing in HammerBill is a pill except a switch thumb. */
private val HbShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(8.dp),
)

/**
 * Archivo (SIL OFL 1.1, docs/licenses/) — American grotesque, bundled subset.
 * Width axis baked as instances for size/determinism: UI wdth 100 (400/700),
 * display wdth 112 (800). IBM Plex Mono 500 for invoice numbers / IDs.
 * Total font payload ~209KB. Numerals tabular everywhere via tnum.
 */
val HbArchivo = FontFamily(
    Font(R.font.archivo_regular, FontWeight.Normal),
    Font(R.font.archivo_bold, FontWeight.Bold),
)
val HbArchivoExpanded = FontFamily(
    Font(R.font.archivo_expanded_extrabold, FontWeight.ExtraBold),
)
val HbPlexMono = FontFamily(
    Font(R.font.plex_mono_medium, FontWeight.Medium),
)

private fun style(
    family: FontFamily, weight: FontWeight, size: Int, line: Int, tracking: Float = 0f,
) = TextStyle(
    fontFamily = family, fontWeight = weight, fontSize = size.sp,
    lineHeight = line.sp, letterSpacing = tracking.sp,
    fontFeatureSettings = "tnum",
)

// Type scale per design spec. No fractional sizes.
private val HbTypography = Typography(
    displayLarge = style(HbArchivoExpanded, FontWeight.ExtraBold, 52, 52, -1.04f),
    displayMedium = style(HbArchivoExpanded, FontWeight.ExtraBold, 40, 42, -0.8f),
    displaySmall = style(HbArchivoExpanded, FontWeight.ExtraBold, 32, 35, -0.64f),
    headlineLarge = style(HbArchivoExpanded, FontWeight.ExtraBold, 24, 28, -0.24f),
    headlineMedium = style(HbArchivo, FontWeight.Bold, 22, 26, -0.22f),
    headlineSmall = style(HbArchivo, FontWeight.Bold, 20, 24, -0.2f),
    titleLarge = style(HbArchivo, FontWeight.Bold, 18, 23),
    titleMedium = style(HbArchivo, FontWeight.Bold, 16, 20),
    titleSmall = style(HbArchivo, FontWeight.Bold, 15, 19),
    bodyLarge = style(HbArchivo, FontWeight.Normal, 16, 23),
    bodyMedium = style(HbArchivo, FontWeight.Normal, 15, 22),
    bodySmall = style(HbArchivo, FontWeight.Normal, 13, 19),
    labelLarge = style(HbArchivo, FontWeight.Bold, 14, 18, 1.12f),
    labelMedium = style(HbArchivo, FontWeight.Bold, 12, 15, 0.96f),
    labelSmall = style(HbArchivo, FontWeight.Bold, 11, 14, 0.88f),
)

@Composable
fun HammerBillTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        shapes = HbShapes,
        typography = HbTypography,
        content = content,
    )
}
