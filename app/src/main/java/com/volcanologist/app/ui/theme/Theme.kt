package com.volcanologist.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Storz & Bickel Signature Industrial Palette
val SbOrange = Color(0xFFFF6600)
val SbDeepOrange = Color(0xFFE55A00)
val SbOrangeTint = Color(0xFFFFF3EB)
val SbOrangeBorder = Color(0xFFFFC7A3)

val CrispWhite = Color(0xFFFFFFFF)
val LightSurface = Color(0xFFF5F5F7)
val HairlineBorder = Color(0xFFE2E2E6)
val CharcoalText = Color(0xFF1A1A1A)
val MutedLabel = Color(0xFF666668)

val DangerRed = Color(0xFFD92D20)
val DangerRedBg = Color(0xFFFEF3F2)
val SuccessGreen = Color(0xFF12B76A)
val SuccessGreenBg = Color(0xFFECFDF3)
val WaitSlate = Color(0xFF475467)
val WaitSlateBg = Color(0xFFF2F4F7)

val TabularNumberStyle = TextStyle(
    fontFeatureSettings = "tnum",
    fontFamily = FontFamily.SansSerif,
)

private val SbLightColorScheme = lightColorScheme(
    primary = SbOrange,
    onPrimary = CrispWhite,
    primaryContainer = SbOrangeTint,
    onPrimaryContainer = SbDeepOrange,
    secondary = CharcoalText,
    onSecondary = CrispWhite,
    secondaryContainer = LightSurface,
    onSecondaryContainer = CharcoalText,
    tertiary = WaitSlate,
    onTertiary = CrispWhite,
    background = CrispWhite,
    onBackground = CharcoalText,
    surface = CrispWhite,
    onSurface = CharcoalText,
    surfaceVariant = LightSurface,
    onSurfaceVariant = MutedLabel,
    outline = HairlineBorder,
    outlineVariant = HairlineBorder,
    error = DangerRed,
    onError = CrispWhite,
    errorContainer = DangerRedBg,
    onErrorContainer = DangerRed,
)

private val SbTypography = Typography(
    displayMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 40.sp,
        lineHeight = 46.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum",
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

@Composable
fun VolcanologistTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SbLightColorScheme,
        typography = SbTypography,
        content = content,
    )
}
