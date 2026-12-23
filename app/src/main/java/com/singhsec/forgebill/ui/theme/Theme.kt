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
import androidx.compose.ui.text.font.FontFamily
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
    val Ink = Color(0xFF191C1F)
    val InkSoft = Color(0xFF4C5257)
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
    background = Hb.JobsiteBlack, onBackground = Color(0xFFF2EFE6),
    surface = Color(0xFF14171A), onSurface = Color(0xFFF2EFE6),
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
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(3.dp),
    medium = RoundedCornerShape(4.dp),
    large = RoundedCornerShape(6.dp),
    extraLarge = RoundedCornerShape(8.dp),
)

private val Sans = FontFamily.SansSerif

private val HbTypography = Typography(
    displayLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Black, fontSize = 57.sp, lineHeight = 60.sp, letterSpacing = (-1).sp),
    displayMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Black, fontSize = 45.sp, lineHeight = 48.sp, letterSpacing = (-0.8).sp),
    displaySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.ExtraBold, fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp),
    headlineLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Black, fontSize = 32.sp, lineHeight = 36.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 32.sp, letterSpacing = (-0.4).sp),
    headlineSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.ExtraBold, fontSize = 23.sp, lineHeight = 27.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp, lineHeight = 25.sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 19.sp, letterSpacing = 0.2.sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 14.5.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, lineHeight = 18.sp, letterSpacing = 0.8.sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, lineHeight = 15.sp, letterSpacing = 1.sp),
    labelSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.ExtraBold, fontSize = 10.5.sp, lineHeight = 13.sp, letterSpacing = 1.2.sp),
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
