package id.kruku.app.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * KruKu colour tokens (BLUEPRINT §9).
 *
 * Rules enforced here:
 *  - ONE accent: electric blue. Everything else is a neutral surface.
 *  - Status colours are FIXED (identical meaning in light and dark themes)
 *    and are always paired with an icon/text label in the UI.
 *  - Role colours are FIXED per agent role.
 */

// -- Accent (the only brand colour) -------------------------------------------
val AccentBlue = Color(0xFF1E6BFF)
val AccentBlueDark = Color(0xFF4C8CFF) // accent lifted for dark surfaces, still vivid
val TealTile = Color(0xFF12B5A5)       // logo tile colour, decorative only
val NavyLauncher = Color(0xFF0B1026)   // logo / launcher background

// -- Neutrals: light -----------------------------------------------------------
val LightBackground = Color(0xFFF7F8FA)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceMuted = Color(0xFFEEF0F4)
val LightText = Color(0xFF14181F)
val LightTextMuted = Color(0xFF5B6472)
val LightBorder = Color(0xFFDDE1E8)

// -- Neutrals: dark ------------------------------------------------------------
val DarkBackground = Color(0xFF0F1115)
val DarkSurface = Color(0xFF1A1D24)
val DarkSurfaceMuted = Color(0xFF23262F)
val DarkText = Color(0xFFF2F4F8)
val DarkTextMuted = Color(0xFF9AA3B2)
val DarkBorder = Color(0xFF30343F)

// -- FIXED status colours (BLUEPRINT §9: grey waiting, yellow/blue working,
//    green done/QC-pass, red failed, purple waiting-on-owner) ------------------
val StatusWaiting = Color(0xFF8A93A3)      // grey
val StatusWorking = Color(0xFFF2B01E)      // yellow (rendering / in progress)
val StatusWorkingAlt = Color(0xFF1E6BFF)   // blue (queued work being processed)
val StatusDone = Color(0xFF1FA855)         // green (done / QC pass)
val StatusFailed = Color(0xFFE5484D)       // red
val StatusOwner = Color(0xFF8E4EC6)        // purple (waiting on the owner)

/** FIXED role colours — one per agent role, used for avatar rings and badges. */
object RoleColors {
    val Main = Color(0xFF1E6BFF)        // UTM — electric blue
    val Idea = Color(0xFFF2B01E)        // IDE — amber
    val Script = Color(0xFF00A2A8)      // NSK — cyan teal
    val Visual = Color(0xFFD6409F)      // VIS — magenta
    val Coordinator = Color(0xFF6E56CF) // KOR — violet
    val Renderer = Color(0xFF12B5A5)    // RND — teal
    val Audio = Color(0xFFF76B15)       // AUD — orange
    val Subtitle = Color(0xFF3E9B4F)    // SUB — leaf green
    val Qc = Color(0xFF1FA855)          // QC  — green
    val Assembler = Color(0xFF0090FF)   // RAK — sky blue
    val Backup = Color(0xFF8A93A3)      // CAD — grey
    val Publisher = Color(0xFFAD5700)   // PUB — bronze
}
