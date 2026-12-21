package dev.ema.musicprototype.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

/**
 * Dark only. Wallpaper dynamic color is not used: chrome comes from [AppColors],
 * and the player adds artwork-derived surfaces on top. Every Material slot is one of the nine
 * type tokens, so a screen cannot pick a size the scale does not have.
 */
private val AppColorScheme = darkColorScheme(
    primary = AppColors.accent,
    onPrimary = AppColors.bgBase,
    primaryContainer = AppColors.bgRaised,
    onPrimaryContainer = AppColors.textPrimary,
    secondary = AppColors.textSecondary,
    onSecondary = AppColors.bgBase,
    secondaryContainer = AppColors.bgRaised,
    onSecondaryContainer = AppColors.textPrimary,
    tertiary = AppColors.textTertiary,
    onTertiary = AppColors.bgBase,
    tertiaryContainer = AppColors.bgOverlay,
    onTertiaryContainer = AppColors.textPrimary,
    background = AppColors.bgBase,
    onBackground = AppColors.textPrimary,
    surface = AppColors.bgBase,
    onSurface = AppColors.textPrimary,
    surfaceVariant = AppColors.bgRaised,
    onSurfaceVariant = AppColors.textSecondary,
    surfaceTint = AppColors.accent,
    inverseSurface = AppColors.accent,
    inverseOnSurface = AppColors.bgBase,
    error = AppColors.statusError,
    onError = AppColors.bgBase,
    errorContainer = AppColors.bgOverlay,
    onErrorContainer = AppColors.statusError,
    outline = AppColors.lineSubtle,
    outlineVariant = AppColors.lineSubtle,
    scrim = AppColors.scrim,
    surfaceBright = AppColors.bgOverlay,
    surfaceDim = AppColors.bgBase,
    surfaceContainerLowest = AppColors.bgBase,
    surfaceContainerLow = AppColors.bgBase,
    surfaceContainer = AppColors.bgRaised,
    surfaceContainerHigh = AppColors.bgRaised,
    surfaceContainerHighest = AppColors.bgOverlay,
)

private val AppTypography = Typography(
    displayLarge = AppType.display,
    displayMedium = AppType.titleL,
    displaySmall = AppType.titleM,
    headlineLarge = AppType.titleL,
    headlineMedium = AppType.titleM,
    headlineSmall = AppType.titleS,
    titleLarge = AppType.titleM,
    titleMedium = AppType.titleS,
    titleSmall = AppType.body,
    bodyLarge = AppType.body,
    bodyMedium = AppType.bodyS,
    bodySmall = AppType.label,
    labelLarge = AppType.label,
    labelMedium = AppType.label,
    labelSmall = AppType.label,
)

@Composable
fun MusicTheme(content: @Composable () -> Unit) {
    ProvideMotionPreference {
        MaterialTheme(colorScheme = AppColorScheme, typography = AppTypography, shapes = AppShapes, content = content)
    }
}
