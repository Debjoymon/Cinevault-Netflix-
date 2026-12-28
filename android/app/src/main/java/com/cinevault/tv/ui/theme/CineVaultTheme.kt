package com.cinevault.tv.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography as TvTypography
import androidx.tv.material3.darkColorScheme
import com.cinevault.tv.R

val InterFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
    Font(R.font.inter_extrabold, FontWeight.ExtraBold),
    Font(R.font.inter_black, FontWeight.Black)
)

val DisplayFontFamily = FontFamily(
    Font(R.font.outfit_medium, FontWeight.Medium),
    Font(R.font.outfit_semibold, FontWeight.SemiBold),
    Font(R.font.outfit_bold, FontWeight.Bold),
    Font(R.font.outfit_extrabold, FontWeight.ExtraBold),
    Font(R.font.outfit_black, FontWeight.Black)
)

private val BaseM3Typography = androidx.compose.material3.Typography()
private val CineVaultMaterial3Typography = androidx.compose.material3.Typography(
    displayLarge = BaseM3Typography.displayLarge.copy(fontFamily = DisplayFontFamily),
    displayMedium = BaseM3Typography.displayMedium.copy(fontFamily = DisplayFontFamily),
    displaySmall = BaseM3Typography.displaySmall.copy(fontFamily = DisplayFontFamily),
    headlineLarge = BaseM3Typography.headlineLarge.copy(fontFamily = DisplayFontFamily),
    headlineMedium = BaseM3Typography.headlineMedium.copy(fontFamily = DisplayFontFamily),
    headlineSmall = BaseM3Typography.headlineSmall.copy(fontFamily = DisplayFontFamily),
    titleLarge = BaseM3Typography.titleLarge.copy(fontFamily = InterFontFamily),
    titleMedium = BaseM3Typography.titleMedium.copy(fontFamily = InterFontFamily),
    titleSmall = BaseM3Typography.titleSmall.copy(fontFamily = InterFontFamily),
    bodyLarge = BaseM3Typography.bodyLarge.copy(fontFamily = InterFontFamily),
    bodyMedium = BaseM3Typography.bodyMedium.copy(fontFamily = InterFontFamily),
    bodySmall = BaseM3Typography.bodySmall.copy(fontFamily = InterFontFamily),
    labelLarge = BaseM3Typography.labelLarge.copy(fontFamily = InterFontFamily),
    labelMedium = BaseM3Typography.labelMedium.copy(fontFamily = InterFontFamily),
    labelSmall = BaseM3Typography.labelSmall.copy(fontFamily = InterFontFamily)
)

private val BaseTvTypography = TvTypography()
private val CineVaultTVTypography = TvTypography(
    displayLarge = BaseTvTypography.displayLarge.copy(fontFamily = DisplayFontFamily),
    displayMedium = BaseTvTypography.displayMedium.copy(fontFamily = DisplayFontFamily),
    displaySmall = BaseTvTypography.displaySmall.copy(fontFamily = DisplayFontFamily),
    headlineLarge = BaseTvTypography.headlineLarge.copy(fontFamily = DisplayFontFamily),
    headlineMedium = BaseTvTypography.headlineMedium.copy(fontFamily = DisplayFontFamily),
    headlineSmall = BaseTvTypography.headlineSmall.copy(fontFamily = DisplayFontFamily),
    titleLarge = BaseTvTypography.titleLarge.copy(fontFamily = InterFontFamily),
    titleMedium = BaseTvTypography.titleMedium.copy(fontFamily = InterFontFamily),
    titleSmall = BaseTvTypography.titleSmall.copy(fontFamily = InterFontFamily),
    bodyLarge = BaseTvTypography.bodyLarge.copy(fontFamily = InterFontFamily),
    bodyMedium = BaseTvTypography.bodyMedium.copy(fontFamily = InterFontFamily),
    bodySmall = BaseTvTypography.bodySmall.copy(fontFamily = InterFontFamily),
    labelLarge = BaseTvTypography.labelLarge.copy(fontFamily = InterFontFamily),
    labelMedium = BaseTvTypography.labelMedium.copy(fontFamily = InterFontFamily),
    labelSmall = BaseTvTypography.labelSmall.copy(fontFamily = InterFontFamily)
)

val CineObsidian = Color(0xFF000000)
val CineCard = Color(0xFF141414)
val CineSurface = Color(0xFF1F1F1F)
val CineCrispWhite = Color(0xFFFFFFFF)
val CineAccentRed = Color(0xFFE03E52)
val CineRedMuted = Color(0x26E03E52)
val CineAccent = CineAccentRed
val CineAccentMuted = CineRedMuted
val CineOnAccent = CineCrispWhite
val CineAccentDeep = Color(0xFFA32435)
val CineAccentBright = Color(0xFFF26B7C)
val CineTextPrimary = Color(0xFFFFFFFF)
val CineTextSecondary = Color(0xFFB3B3B3)
val CineBorder = Color(0x1FFFFFFF)

// Elevated neutral obsidian surfaces
val CineBackgroundDeep = Color(0xFF0A0A0A)
val CineSurfaceSubtle = Color(0xFF161616)
val CineSurfaceElevated = Color(0xFF1C1C1C)
val CineSurfaceHover = Color(0xFF252525)
val CineSurfaceMuted = Color(0xFF2B2B2B)
val CineSurfaceControl = Color(0xFF3E3E3E)
val CineSurfaceControlFocused = Color(0xFF4F4F4F)
val CineOverlayScrim = Color(0xE8141414)
val CineOverlayScrimStrong = Color(0xF2141414)
val CineLogoPlate = Color(0xFFEAECEF)

// Text ladder extensions
val CineTextBody = Color(0xFFE5E5E5)
val CineTextMuted = Color(0xFFD2D2D2)

// Semantic status & cinema badge tokens
val CineError = Color(0xFFCF6679)
val CineErrorSoft = Color(0xFFFF8A96)
val CineErrorContainer = Color(0xFF33181E)
val CineErrorBorder = Color(0xFF7D2E38)
val CineSuccess = Color(0xFF46D369)
val CineSuccessSoft = Color(0xFF7BE09B)
val CineSuccessContainer = Color(0xFF1A3A24)
val CineSuccessBorder = Color(0xFF2E6B40)
val CineWarning = Color(0xFFFFB74D)
val CineWarningStrong = Color(0xFFFF9800)
val CineWarningSoft = Color(0xFFFFC861)
val CineWarningContainer = Color(0xFF3E2D12)
val CineWarningBorder = Color(0xFF7A561E)
val CineGold = Color(0xFFF5C518)
val CineInfo = Color(0xFF9BE7FF)
val CineNeutralMuted = Color(0xFF757575)

// Cinema geometry shape tokens (8.dp control radius)
object CineShapes {
    val Badge = RoundedCornerShape(4.dp)
    val Control = RoundedCornerShape(8.dp)
    val Card = RoundedCornerShape(8.dp)
    val Dialog = RoundedCornerShape(12.dp)
    val Capsule = RoundedCornerShape(50)
}

private val CineVaultDarkScheme = darkColorScheme(
    primary = CineAccentRed,
    onPrimary = CineOnAccent,
    secondary = CineCrispWhite,
    onSecondary = CineObsidian,
    background = CineObsidian,
    onBackground = CineTextPrimary,
    surface = CineCard,
    onSurface = CineTextPrimary,
    surfaceVariant = CineSurface,
    onSurfaceVariant = CineTextSecondary,
    error = CineError
)

private val CineVaultMaterial3DarkScheme = androidx.compose.material3.darkColorScheme(
    primary = CineAccentRed,
    onPrimary = CineOnAccent,
    secondary = CineCrispWhite,
    onSecondary = CineObsidian,
    background = CineObsidian,
    onBackground = CineTextPrimary,
    surface = CineCard,
    onSurface = CineTextPrimary,
    surfaceVariant = CineSurface,
    onSurfaceVariant = CineTextSecondary,
    error = CineError
)

@Composable
fun CineVaultTVTheme(content: @Composable () -> Unit) {
    androidx.compose.material3.MaterialTheme(
        colorScheme = CineVaultMaterial3DarkScheme,
        typography = CineVaultMaterial3Typography
    ) {
        MaterialTheme(
            colorScheme = CineVaultDarkScheme,
            typography = CineVaultTVTypography,
            content = content
        )
    }
}
