package id.kruku.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * The FULL official MD3 type scale (material-3 audit, v0.4.1): all 15
 * styles with the spec's sizes, line heights and tracking. Before the
 * audit only 9 styles were defined and several deviated from the spec
 * (titleLarge 20sp SemiBold instead of 22sp, missing tracking), which
 * made text sit slightly "off" next to stock MD3 components.
 * Numbers that matter (progress, counts, quota) use [KruKuTypography.stat].
 */
object KruKuTypography {
    private fun style(
        weight: FontWeight, size: Int, lineHeight: Int, tracking: Float
    ) = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = lineHeight.sp,
        letterSpacing = tracking.sp
    )

    val scale = Typography(
        displayLarge = style(FontWeight.Normal, 57, 64, -0.25f),
        displayMedium = style(FontWeight.Normal, 45, 52, 0f),
        displaySmall = style(FontWeight.Normal, 36, 44, 0f),
        headlineLarge = style(FontWeight.Normal, 32, 40, 0f),
        headlineMedium = style(FontWeight.Normal, 28, 36, 0f),
        headlineSmall = style(FontWeight.Normal, 24, 32, 0f),
        titleLarge = style(FontWeight.Normal, 22, 28, 0f),
        titleMedium = style(FontWeight.Medium, 16, 24, 0.15f),
        titleSmall = style(FontWeight.Medium, 14, 20, 0.1f),
        bodyLarge = style(FontWeight.Normal, 16, 24, 0.5f),
        bodyMedium = style(FontWeight.Normal, 14, 20, 0.25f),
        bodySmall = style(FontWeight.Normal, 12, 16, 0.4f),
        labelLarge = style(FontWeight.Medium, 14, 20, 0.1f),
        labelMedium = style(FontWeight.Medium, 12, 16, 0.5f),
        labelSmall = style(FontWeight.Medium, 11, 16, 0.5f)
    )

    /** Big bold figures: progress counts, segment totals, quota numbers. */
    val stat = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp, lineHeight = 34.sp
    )
}
