package id.kruku.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Owner-selectable theme mode (BLUEPRINT §9). Default: FOLLOW_SYSTEM. */
enum class ThemeMode { FOLLOW_SYSTEM, LIGHT, DARK }

/**
 * MD3 shape scale (material-3 audit, v0.4.1): cards = medium (12),
 * sheets/dialogs = extra-large (28), buttons/chips = full (component default).
 */
val KruKuShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

/**
 * COMPLETE MD3 schemes (material-3 audit, v0.4.1). Every role is defined:
 * roles left undefined fall back to the baseline lavender defaults, which
 * leaked into the navigation-bar indicator, selected chips and tonal
 * buttons (they read secondaryContainer) and clashed with the blue design.
 * Secondary is a slate harmonised with the accent; tertiary is the logo teal.
 */
private val LightScheme = lightColorScheme(
    primary = AccentBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE8FF),
    onPrimaryContainer = Color(0xFF0A2A66),
    secondary = Color(0xFF51607A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD9E2F5),
    onSecondaryContainer = Color(0xFF131E33),
    tertiary = Color(0xFF006A64),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC4F0EA),
    onTertiaryContainer = Color(0xFF00201D),
    background = LightBackground,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightSurfaceMuted,
    onSurfaceVariant = LightTextMuted,
    surfaceDim = Color(0xFFD8DBE1),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEDF0F5),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF1F3F8),
    surfaceContainerHighest = Color(0xFFE4E8F0),
    inverseSurface = Color(0xFF2B2F36),
    inverseOnSurface = Color(0xFFEFF1F5),
    inversePrimary = Color(0xFFA9C7FF),
    outline = Color(0xFF757B87),
    outlineVariant = LightBorder,
    error = StatusFailed,
    onError = Color.White,
    errorContainer = Color(0xFFFDECEC),
    onErrorContainer = Color(0xFF8C1D18),
    scrim = Color.Black
)

private val DarkScheme = darkColorScheme(
    primary = AccentBlueDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF173A7A),
    onPrimaryContainer = Color(0xFFDCE8FF),
    secondary = Color(0xFFB9C6DE),
    onSecondary = Color(0xFF26314A),
    secondaryContainer = Color(0xFF39445C),
    onSecondaryContainer = Color(0xFFD9E2F5),
    tertiary = Color(0xFF4FD8C8),
    onTertiary = Color(0xFF00382F),
    tertiaryContainer = Color(0xFF005049),
    onTertiaryContainer = Color(0xFFB2EAE3),
    background = DarkBackground,
    onBackground = DarkText,
    surface = Color(0xFF13161D),
    onSurface = DarkText,
    surfaceVariant = DarkSurfaceMuted,
    onSurfaceVariant = DarkTextMuted,
    surfaceDim = Color(0xFF0B0D12),
    surfaceBright = Color(0xFF333945),
    surfaceContainerLowest = Color(0xFF0B0D12),
    surfaceContainerLow = Color(0xFF151923),
    surfaceContainer = Color(0xFF171B24),
    surfaceContainerHigh = Color(0xFF1F242F),
    surfaceContainerHighest = Color(0xFF282E3B),
    inverseSurface = Color(0xFFE2E5EC),
    inverseOnSurface = Color(0xFF191D24),
    inversePrimary = AccentBlue,
    outline = Color(0xFF484F5B),
    outlineVariant = DarkBorder,
    error = StatusFailed,
    onError = Color.White,
    errorContainer = Color(0xFF5F1418),
    onErrorContainer = Color(0xFFFFDAD6),
    scrim = Color.Black
)

/**
 * KruKu theme. Switching [mode] recomposes instantly; the choice itself is
 * persisted by the settings layer (see SettingsRepository). Status and role
 * colours are NOT part of the scheme — they are fixed tokens in Color.kt.
 */
@Composable
fun KruKuTheme(
    mode: ThemeMode = ThemeMode.FOLLOW_SYSTEM,
    content: @Composable () -> Unit
) {
    val dark = when (mode) {
        ThemeMode.FOLLOW_SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (dark) DarkScheme else LightScheme,
        typography = KruKuTypography.scale,
        shapes = KruKuShapes,
        content = content
    )
}
