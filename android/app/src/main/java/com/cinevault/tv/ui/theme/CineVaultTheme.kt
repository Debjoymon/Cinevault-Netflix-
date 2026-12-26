package com.cinevault.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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

private val BaseM3Typography = androidx.compose.material3.Typography()
private val CineVaultMaterial3Typography = androidx.compose.material3.Typography(
    displayLarge = BaseM3Typography.displayLarge.copy(fontFamily = InterFontFamily),
    displayMedium = BaseM3Typography.displayMedium.copy(fontFamily = InterFontFamily),
    displaySmall = BaseM3Typography.displaySmall.copy(fontFamily = InterFontFamily),
    headlineLarge = BaseM3Typography.headlineLarge.copy(fontFamily = InterFontFamily),
    headlineMedium = BaseM3Typography.headlineMedium.copy(fontFamily = InterFontFamily),
    headlineSmall = BaseM3Typography.headlineSmall.copy(fontFamily = InterFontFamily),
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
    displayLarge = BaseTvTypography.displayLarge.copy(fontFamily = InterFontFamily),
    displayMedium = BaseTvTypography.displayMedium.copy(fontFamily = InterFontFamily),
    displaySmall = BaseTvTypography.displaySmall.copy(fontFamily = InterFontFamily),
    headlineLarge = BaseTvTypography.headlineLarge.copy(fontFamily = InterFontFamily),
    headlineMedium = BaseTvTypography.headlineMedium.copy(fontFamily = InterFontFamily),
    headlineSmall = BaseTvTypography.headlineSmall.copy(fontFamily = InterFontFamily),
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
val CineAccentRed = Color(0xFFE50914)
val CineRedMuted = Color(0x26E50914)
val CineCrispWhite = Color(0xFFFFFFFF)
val CineTextPrimary = Color(0xFFFFFFFF)
val CineTextSecondary = Color(0xFFB3B3B3)
val CineBorder = Color(0x1FFFFFFF)

private val CineVaultDarkScheme = darkColorScheme(
    primary = CineAccentRed,
    onPrimary = CineCrispWhite,
    secondary = CineCrispWhite,
    onSecondary = CineObsidian,
    background = CineObsidian,
    onBackground = CineTextPrimary,
    surface = CineCard,
    onSurface = CineTextPrimary,
    surfaceVariant = CineSurface,
    onSurfaceVariant = CineTextSecondary,
    error = Color(0xFFCF6679)
)

private val CineVaultMaterial3DarkScheme = androidx.compose.material3.darkColorScheme(
    primary = CineAccentRed,
    onPrimary = CineCrispWhite,
    secondary = CineCrispWhite,
    onSecondary = CineObsidian,
    background = CineObsidian,
    onBackground = CineTextPrimary,
    surface = CineCard,
    onSurface = CineTextPrimary,
    surfaceVariant = CineSurface,
    onSurfaceVariant = CineTextSecondary,
    error = Color(0xFFCF6679)
)

@Composable
fun CineVaultTVTheme(content: @Composable () -> Unit) {
    AdaptiveAccentProvider {
        val adaptiveAccent = LocalCineAccent.current
        val adaptiveOnAccent = LocalCineOnAccent.current
        val m3Scheme = CineVaultMaterial3DarkScheme.copy(
            primary = adaptiveAccent,
            onPrimary = adaptiveOnAccent
        )
        val tvScheme = CineVaultDarkScheme.copy(
            primary = adaptiveAccent,
            onPrimary = adaptiveOnAccent
        )
        androidx.compose.material3.MaterialTheme(
            colorScheme = m3Scheme,
            typography = CineVaultMaterial3Typography
        ) {
            MaterialTheme(
                colorScheme = tvScheme,
                typography = CineVaultTVTypography,
                content = content
            )
        }
    }
}
