package id.kruku.app.ui.theme

import androidx.compose.ui.unit.dp

/**
 * KruKu spacing & shape tokens (BLUEPRINT §9).
 *
 * Every margin/padding in the app MUST come from this scale:
 * an 8dp grid, 16dp screen margins, uniform card padding and row heights.
 * No ad-hoc dp values in screens — that is what keeps the UI tidy.
 */
object KruKuDimens {
    // 8dp spacing grid
    val space2 = 2.dp
    val space4 = 4.dp
    val space8 = 8.dp
    val space12 = 12.dp
    val space16 = 16.dp
    val space24 = 24.dp
    val space32 = 32.dp

    /** Screen edge margin — identical on every screen. */
    val screenMargin = 16.dp

    /** Uniform card spec. Radius = MD3 medium shape token (12dp). */
    val cardPadding = 16.dp
    val cardRadius = 12.dp
    val cardSpacing = 12.dp

    /** Uniform list-row spec (agents, approvals, results). */
    val rowMinHeight = 64.dp
    val rowPaddingH = 16.dp
    val rowPaddingV = 12.dp

    /** Agent avatar spec. */
    val avatarSize = 44.dp
    val avatarRingWidth = 2.dp
    val statusDotSize = 12.dp

    /** Segment map tile spec. */
    val segmentTileMin = 34.dp
    val segmentTileSpacing = 6.dp
    val segmentTileRadius = 8.dp

    /** Minimum touch target. */
    val touchTarget = 48.dp
}
