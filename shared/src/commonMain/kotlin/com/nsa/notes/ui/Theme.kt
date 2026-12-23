package com.nsa.notes.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.nsa.notes.data.ThemeMode
import com.nsa.notes.resources.Res
import com.nsa.notes.resources.pjs_400
import com.nsa.notes.resources.pjs_500
import com.nsa.notes.resources.pjs_600
import com.nsa.notes.resources.pjs_700
import com.nsa.notes.resources.pjs_800
import com.nsa.notes.resources.poppins_400
import com.nsa.notes.resources.poppins_500
import com.nsa.notes.resources.poppins_600
import org.jetbrains.compose.resources.Font

/** Design tokens. Light values are copied from the design; dark values are derived from them. */
@Immutable
data class NotesColors(
    val dark: Boolean,
    val bg: Color,            // page background  #FFF8F0
    val ink: Color,           // primary text      #2B1A10
    val ink2: Color,          // secondary text    #6B5445
    val muted: Color,         // captions          #9A8575
    val hint: Color,          // placeholders      #8F7A6B
    val accent: Color,        // brand orange      #ED6A23
    val accentDark: Color,    // link text         #B9560F
    val onAccent: Color,
    val peach: Color,         // soft chip/button  #FFE3CB
    val peach2: Color,        // inactive chip     #FDEBDD
    val cream: Color,         // icon bubble       #FFF0E4
    val nav: Color,           // floating nav      #FFF3EA
    val surface: Color,       // white cards       #FFFFFF
    val outline: Color,       // input borders     #D6B79E
    val outlineSoft: Color,   // dividers          #EBD5C3
    val divider: Color,       // list dividers     rgba(240,220,203,.55)
    val danger: Color,        // #B3363C
    val scrim: Color,
    val blobA: Color, val blobB: Color, val blobC: Color, val blobD: Color, val blobE: Color,
    val shadow: Color,        // rgba(138,62,14,..) base
    val checkBorder: Color,   // #C9A98F
    val keyboard: Color,
)

val LightColors = NotesColors(
    dark = false,
    bg = Color(0xFFFFF8F0), ink = Color(0xFF2B1A10), ink2 = Color(0xFF6B5445), muted = Color(0xFF9A8575),
    hint = Color(0xFF8F7A6B), accent = Color(0xFFED6A23), accentDark = Color(0xFFB9560F), onAccent = Color.White,
    peach = Color(0xFFFFE3CB), peach2 = Color(0xFFFDEBDD), cream = Color(0xFFFFF0E4), nav = Color(0xFFFFF3EA),
    surface = Color.White, outline = Color(0xFFD6B79E), outlineSoft = Color(0xFFEBD5C3),
    divider = Color(0x8CF0DCCB), danger = Color(0xFFB3363C), scrim = Color(0x522B1A10),
    blobA = Color(0x99FFE0C8), blobB = Color(0x73FFD8BA), blobC = Color(0x80FFE6D2), blobD = Color(0x99FFE9D6),
    blobE = Color(0xFFFFE4D0),
    shadow = Color(0xFF8A3E0E), checkBorder = Color(0xFFC9A98F), keyboard = Color(0xFFF1E4D8),
)

val DarkColors = NotesColors(
    dark = true,
    bg = Color(0xFF1A110B), ink = Color(0xFFFFEFE2), ink2 = Color(0xFFD3B9A6), muted = Color(0xFF9C8472),
    hint = Color(0xFF9C8472), accent = Color(0xFFFF7A33), accentDark = Color(0xFFFFA06B), onAccent = Color.White,
    peach = Color(0xFF4A2D1B), peach2 = Color(0xFF33231A), cream = Color(0xFF3B281B), nav = Color(0xFF2B1E15),
    surface = Color(0xFF281B13), outline = Color(0xFF6B4F3D), outlineSoft = Color(0xFF4A372B),
    divider = Color(0x1FFFFFFF), danger = Color(0xFFFF7B80), scrim = Color(0x99000000),
    blobA = Color(0x26FF7A33), blobB = Color(0x1AFF7A33), blobC = Color(0x15FF7A33), blobD = Color(0x1AFF7A33),
    blobE = Color(0xFF271910),
    shadow = Color(0xFF000000), checkBorder = Color(0xFF8A6D58), keyboard = Color(0xFF2B1E15),
)

val LocalColors = staticCompositionLocalOf { LightColors }

/** Dims a light pastel (folder colour) so it sits well on the dark background. */
fun NotesColors.tone(light: Color): Color = if (dark) lerp(light, Color(0xFF1A110B), 0.78f) else light
fun NotesColors.toneAccent(accent: Color): Color = if (dark) lerp(accent, Color.White, 0.35f) else accent

@Immutable
class NotesType(
    val jakarta: FontFamily,
    val poppins: FontFamily,
    /** Jakarta with Regular drawn as Medium: the first design boards load Plus Jakarta Sans without its 400 weight, so 400 text renders at 500 there. */
    val jakartaMid: FontFamily = jakarta,
)

val LocalType = staticCompositionLocalOf<NotesType> { error("NotesType not provided") }

@Composable
private fun rememberNotesType(): NotesType {
    val jakarta = FontFamily(
        Font(Res.font.pjs_400, FontWeight.Normal), Font(Res.font.pjs_500, FontWeight.Medium),
        Font(Res.font.pjs_600, FontWeight.SemiBold), Font(Res.font.pjs_700, FontWeight.Bold),
        Font(Res.font.pjs_800, FontWeight.ExtraBold),
    )
    val poppins = FontFamily(
        Font(Res.font.poppins_400, FontWeight.Normal), Font(Res.font.poppins_500, FontWeight.Medium),
        Font(Res.font.poppins_600, FontWeight.SemiBold),
    )
    val mid = FontFamily(
        Font(Res.font.pjs_500, FontWeight.Normal), Font(Res.font.pjs_500, FontWeight.Medium),
        Font(Res.font.pjs_600, FontWeight.SemiBold), Font(Res.font.pjs_700, FontWeight.Bold),
        Font(Res.font.pjs_800, FontWeight.ExtraBold),
    )
    return androidx.compose.runtime.remember(jakarta, poppins, mid) { NotesType(jakarta, poppins, mid) }
}

object N {
    val c: NotesColors @Composable @ReadOnlyComposable get() = LocalColors.current
    val t: NotesType @Composable @ReadOnlyComposable get() = LocalType.current
}

/** Text style helper: CSS-like (px == sp, letter-spacing in px, line-height as multiple). */
fun style(
    family: FontFamily, size: Float, weight: FontWeight = FontWeight.Normal, color: Color = Color.Unspecified,
    letterSpacing: Float = 0f, lineHeight: Float = 0f,
) = TextStyle(
    fontFamily = family, fontSize = size.sp, fontWeight = weight, color = color,
    letterSpacing = letterSpacing.sp,
    lineHeight = if (lineHeight > 0f) (size * lineHeight).sp else androidx.compose.ui.unit.TextUnit.Unspecified,
)

/** Dark mode is switched off for now: the app is always light and the Appearance setting is hidden. Set to true to bring both back. */
const val DarkModeEnabled = false

@Composable
fun NotesTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = DarkModeEnabled && when (mode) { ThemeMode.Light -> false; ThemeMode.Dark -> true; ThemeMode.System -> isSystemInDarkTheme() }
    androidx.compose.runtime.SideEffect { com.nsa.notes.data.platformSetSystemBarsDark(dark) }
    CompositionLocalProvider(
        LocalColors provides (if (dark) DarkColors else LightColors),
        LocalType provides rememberNotesType(),
    ) { content() }
}
