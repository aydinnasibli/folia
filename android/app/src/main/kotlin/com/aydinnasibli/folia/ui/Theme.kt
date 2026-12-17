// App-wide colours for everything outside the reading page (the page uses the
// reader themes in core's Settings). Text in them is at least 4.5:1 against
// what it's drawn on.
package com.aydinnasibli.folia.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.aydinnasibli.folia.core.library.HighlightColor
import com.aydinnasibli.folia.core.library.highlightColor

@Immutable
data class AppColors(
    val bg: Color,
    val card: Color,
    val elevated: Color,
    val text: Color,
    val secondary: Color,
    val border: Color,
    val accent: Color,
    /** Text on an accent-coloured button. */
    val accentText: Color,
    val danger: Color,
    /** Text on a danger-coloured badge. */
    val dangerText: Color,
    val chip: Color,
    val dark: Boolean,
)

val LightColors = AppColors(
    bg = Color(0xFFF6F5F2),
    card = Color(0xFFFFFFFF),
    elevated = Color(0xFFFFFFFF),
    text = Color(0xFF1C1C1E),
    secondary = Color(0xFF66666B),
    border = Color(0xFFD8D5CE),
    accent = Color(0xFF2568EA),
    accentText = Color(0xFFFFFFFF),
    danger = Color(0xFFD52F24),
    dangerText = Color(0xFFFFFFFF),
    chip = Color(0xFFE8E5DE),
    dark = false,
)

val DarkColors = AppColors(
    bg = Color(0xFF111113),
    card = Color(0xFF1C1C1F),
    elevated = Color(0xFF26262B),
    text = Color(0xFFF2F2F4),
    secondary = Color(0xFF9E9EA4),
    border = Color(0xFF3A3A40),
    accent = Color(0xFF5B95FF),
    // Dark on these light fills: white on them is under 3:1.
    accentText = Color(0xFF111113),
    danger = Color(0xFFFF6B5E),
    dangerText = Color(0xFF111113),
    chip = Color(0xFF2A2A30),
    dark = true,
)

val LocalAppColors = staticCompositionLocalOf { LightColors }

/** The app's colours for the phone's light or dark mode. */
@Composable
fun appColors(): AppColors = LocalAppColors.current

@Composable
fun FoliaTheme(content: @Composable () -> Unit) {
    val c = if (isSystemInDarkTheme()) DarkColors else LightColors
    val scheme = if (c.dark) {
        darkColorScheme(primary = c.accent, onPrimary = c.accentText, background = c.bg, surface = c.elevated, onSurface = c.text, onBackground = c.text, error = c.danger)
    } else {
        lightColorScheme(primary = c.accent, onPrimary = c.accentText, background = c.bg, surface = c.elevated, onSurface = c.text, onBackground = c.text, error = c.danger)
    }
    CompositionLocalProvider(LocalAppColors provides c) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** "#RGB" / "#RRGGBB" / "#RRGGBBAA" (CSS order) as a colour; black if it isn't one. */
fun hexColor(hex: String): Color {
    val h = hex.removePrefix("#")
    val full = when (h.length) {
        3 -> h.map { "$it$it" }.joinToString("")
        4 -> h.map { "$it$it" }.joinToString("")
        else -> h
    }
    return when (full.length) {
        6 -> full.toLongOrNull(16)?.let { Color(0xFF000000 or it) } ?: Color.Black
        8 -> full.toLongOrNull(16)?.let { v -> Color(((v and 0xFF) shl 24) or (v shr 8)) } ?: Color.Black
        else -> Color.Black
    }
}

/** A highlight colour as drawn on a light or dark page. */
fun highlightComposeColor(color: HighlightColor, dark: Boolean): Color = hexColor(highlightColor(color, dark))
