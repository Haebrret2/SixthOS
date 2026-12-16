package com.sixthos.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.sixthos.app.R

object SixthPalette {
    // Deep OLED Midnight-Silk Surface Hierarchy (Tailored for Infinix Zero 40 AMOLED)
    val ZenAbyss = Color(0xFF04060B)
    val Level0Canvas = Color(0xFF050C14)
    val NavBarSurface = Color(0xFF09131F)
    val RecessedSurface = Color(0xFF08131F)
    val Level1Card = Color(0xFF0E1C2B)
    val Level2Hero = Color(0xFF14283B)
    val SurfaceElevated = Color(0xFF192F41)

    // Whisper-soft white specular hairlines
    val HairlineBorder = Color(0x14FFFFFF) // ~8% white
    val HairlineStrong = Color(0x24FFFFFF) // ~14% white
    val HairlineMuted = Color(0x0BFFFFFF)  // ~4.5% white

    // Warm Crisp Neutral Typography Hierarchy
    val TextPrimary = Color(0xFFF6F8FC)
    val TextSecondary = Color(0xFFB0BFD2)
    val TextMuted = Color(0xFF96A9BF)

    // Color-Psychology Calibrated Accents
    val Blue = Color(0xFF97BAFF)      // Serene Cognitive Focus Indigo-Sapphire
    val Emerald = Color(0xFF64E6C3)   // Bioluminescent Momentum / Done
    val Amber = Color(0xFFFFBE64)     // Warm Attention / Streak
    val Rose = Color(0xFFFF787A)      // Urgent Stop / Destructive

    // Harmonized Mood Tints
    val Cyan = Color(0xFF73D8F7)
    val Violet = Color(0xFFBDA4FF)
    val Pink = Color(0xFFF472B6)
    val Teal = Color(0xFF2DD4BF)
}

val IBMPlexArabicFamily = FontFamily(
    Font(R.font.ibm_plex_arabic_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_arabic_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_arabic_semibold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_arabic_bold, FontWeight.Bold),
)

private val OpticalArabicPlatformStyle = PlatformTextStyle(includeFontPadding = true)
private val OpticalArabicLineHeight = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None,
)

object SixthType {
    val HeroKpi = TextStyle(
        fontFamily = IBMPlexArabicFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 42.sp,
        lineHeight = 50.sp,
        letterSpacing = (-0.6).sp,
        fontFeatureSettings = "tnum",
        color = SixthPalette.TextPrimary,
        platformStyle = OpticalArabicPlatformStyle,
        lineHeightStyle = OpticalArabicLineHeight,
    )

    val BedsideClock = TextStyle(
        fontFamily = IBMPlexArabicFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 38.sp,
        lineHeight = 46.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum",
        color = SixthPalette.TextPrimary,
        platformStyle = OpticalArabicPlatformStyle,
        lineHeightStyle = OpticalArabicLineHeight,
    )

    val BentoKpi = TextStyle(
        fontFamily = IBMPlexArabicFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum",
        color = SixthPalette.TextPrimary,
        platformStyle = OpticalArabicPlatformStyle,
        lineHeightStyle = OpticalArabicLineHeight,
    )

    val AlarmRowClock = TextStyle(
        fontFamily = IBMPlexArabicFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.2).sp,
        fontFeatureSettings = "tnum",
        color = SixthPalette.TextPrimary,
        platformStyle = OpticalArabicPlatformStyle,
        lineHeightStyle = OpticalArabicLineHeight,
    )

    val ScreenTitle = TextStyle(
        fontFamily = IBMPlexArabicFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 32.sp,
        color = SixthPalette.TextPrimary,
        platformStyle = OpticalArabicPlatformStyle,
        lineHeightStyle = OpticalArabicLineHeight,
    )

    val SectionTitle = TextStyle(
        fontFamily = IBMPlexArabicFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 28.sp,
        color = SixthPalette.TextPrimary,
        platformStyle = OpticalArabicPlatformStyle,
        lineHeightStyle = OpticalArabicLineHeight,
    )

    val CardTitle = TextStyle(
        fontFamily = IBMPlexArabicFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 26.sp,
        color = SixthPalette.TextPrimary,
        platformStyle = OpticalArabicPlatformStyle,
        lineHeightStyle = OpticalArabicLineHeight,
    )

    val Body = TextStyle(
        fontFamily = IBMPlexArabicFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.5.sp,
        lineHeight = 24.sp,
        color = SixthPalette.TextPrimary,
        platformStyle = OpticalArabicPlatformStyle,
        lineHeightStyle = OpticalArabicLineHeight,
    )

    val Meta = TextStyle(
        fontFamily = IBMPlexArabicFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 22.sp,
        color = SixthPalette.TextSecondary,
        platformStyle = OpticalArabicPlatformStyle,
        lineHeightStyle = OpticalArabicLineHeight,
    )

    val Micro = TextStyle(
        fontFamily = IBMPlexArabicFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 19.sp,
        fontFeatureSettings = "tnum",
        color = SixthPalette.TextSecondary,
        platformStyle = OpticalArabicPlatformStyle,
        lineHeightStyle = OpticalArabicLineHeight,
    )
}

private val SixthDarkColors = darkColorScheme(
    primary = SixthPalette.Blue,
    onPrimary = SixthPalette.ZenAbyss,
    secondary = SixthPalette.Cyan,
    onSecondary = SixthPalette.ZenAbyss,
    tertiary = SixthPalette.Emerald,
    background = SixthPalette.Level0Canvas,
    onBackground = SixthPalette.TextPrimary,
    surface = SixthPalette.Level1Card,
    onSurface = SixthPalette.TextPrimary,
    surfaceVariant = SixthPalette.Level2Hero,
    onSurfaceVariant = SixthPalette.TextSecondary,
    outline = SixthPalette.HairlineStrong,
    error = SixthPalette.Rose,
)

private val SixthTypography = Typography(
    displayLarge = SixthType.HeroKpi,
    headlineMedium = SixthType.ScreenTitle,
    titleLarge = SixthType.SectionTitle,
    titleMedium = SixthType.CardTitle,
    bodyLarge = SixthType.Body,
    bodyMedium = SixthType.Meta,
    labelMedium = SixthType.Micro,
)

@Composable
fun SixthTheme(content: @Composable () -> Unit) {
    val baseDensity = LocalDensity.current
    val safeDensity = Density(
        density = baseDensity.density,
        fontScale = baseDensity.fontScale.coerceIn(0.95f, 1.12f),
    )
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalDensity provides safeDensity,
    ) {
        MaterialTheme(
            colorScheme = SixthDarkColors,
            typography = SixthTypography,
            content = content,
        )
    }
}
