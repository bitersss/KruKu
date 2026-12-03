package id.kruku.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Owner-selectable theme mode (BLUEPRINT §9). Default: FOLLOW_SYSTEM. */
enum class ThemeMode { FOLLOW_SYSTEM, LIGHT, DARK }

private val LightScheme = lightColorScheme(
    primary = AccentBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE8FF),
    onPrimaryContainer = Color(0xFF0A2A66),
    background = LightBackground,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightSurfaceMuted,
    onSurfaceVariant = LightTextMuted,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEDF0F5),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF1F3F8),
    surfaceContainerHighest = Color(0xFFE4E8F0),
    outline = LightBorder,
    outlineVariant = LightBorder,
    error = StatusFailed,
    onError = Color.White
)

private val DarkScheme = darkColorScheme(
    primary = AccentBlueDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF173A7A),
    onPrimaryContainer = Color(0xFFDCE8FF),
    background = DarkBackground,
    onBackground = DarkText,
    surface = DarkSurface,
    onSurface = DarkText,
    surfaceVariant = DarkSurfaceMuted,
    onSurfaceVariant = DarkTextMuted,
    surfaceContainerLowest = Color(0xFF0B0D12),
    surfaceContainerLow = Color(0xFF12151D),
    surfaceContainer = Color(0xFF171B24),
    surfaceContainerHigh = Color(0xFF1F242F),
    surfaceContainerHighest = Color(0xFF282E3B),
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = StatusFailed,
    onError = Color.White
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
        content = content
    )
}
