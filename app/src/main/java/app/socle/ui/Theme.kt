package app.socle.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.socle.R
import app.socle.data.Settings
import kotlin.math.pow

/** Couleurs de la maquette (bloc :root). */
@Immutable
data class Colors(
    val bg: Color = Color(0xFF17181A),
    val top: Color = Color(0xFF3B3936),
    val accent: Color = Color(0xFFF0A43C),
    val ink: Color = Color.White,
    val on: Color = Color(0xFF17120A),
    val dim: Color = Color(0xFFB4B4B2),
    val line: Color = Color(0xFF4C4D4F),
    val soft: Color = Color(0xFF28292B),
    val up: Color = Color(0xFF36373A),
)

val LocalColors = staticCompositionLocalOf { Colors() }

data class ThemeChoice(val name: String, val accent: String, val top: Color, val bg: Color, val logo: Int)

val Themes = listOf(
    ThemeChoice("Spotify", "#1ed760", Color(0xFF1D4A2E), Color(0xFF121212), R.drawable.logo_spotify),
    ThemeChoice("Deezer", "#a238ff", Color(0xFF43206B), Color(0xFF121016), R.drawable.logo_deezer),
    ThemeChoice("SoundCloud", "#ff5500", Color(0xFF5A2A12), Color(0xFF141210), R.drawable.logo_soundcloud),
    ThemeChoice("YouTube", "#ff0000", Color(0xFF561717), Color(0xFF0F0F0F), R.drawable.logo_youtube),
)

val Accents = listOf(
    "Ambre" to "#f0a43c", "Corail" to "#ff7a5c", "Rose" to "#ff7eb0", "Violet" to "#b79bff",
    "Bleu" to "#6fb4ff", "Turquoise" to "#4fd1c5", "Vert" to "#7fd67a", "Ivoire" to "#f2ead8",
    "Citron" to "#ffe14d", "Framboise" to "#ff4f7b", "Indigo" to "#8c93ff", "Ciel" to "#9be3ff",
)

fun hex(s: String): Color = Color(0xFF000000 or (s.removePrefix("#").toLongOrNull(16) ?: 0xF0A43C))
fun Color.toHex(): String = "#%02x%02x%02x".format(
    (red * 255 + .5f).toInt(), (green * 255 + .5f).toInt(), (blue * 255 + .5f).toInt(),
)

private fun lum(c: Color): Double {
    fun l(v: Float) = if (v <= .03928f) v / 12.92 else ((v + .055) / 1.055).pow(2.4)
    return .2126 * l(c.red) + .7152 * l(c.green) + .0722 * l(c.blue)
}

/** Une couleur trop sombre est éclaircie jusqu'à rester lisible sur le fond. */
fun readable(c: Color): Color {
    var x = c
    while (lum(x) < .21) x = lerp(x, Color.White, .08f)
    return x
}

fun colorsFor(s: Settings): Colors {
    val t = Themes.find { it.name == s.theme }
    val base = Colors(accent = readable(hex(s.color)))
    return if (t == null) base else base.copy(top = t.top, bg = t.bg)
}

@OptIn(ExperimentalTextApi::class)
val Figtree = FontFamily(
    listOf(500, 600, 700, 800).map {
        Font(R.font.figtree, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
    }
)

object Type {
    fun of(size: Int, weight: Int = 500, line: Float = 1.4f) = TextStyle(
        color = Color.White,
        fontFamily = Figtree,
        fontWeight = FontWeight(weight),
        fontSize = size.sp,
        lineHeight = (size * line).sp,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

    val body = of(16)
    val bold = of(16, 700)
    val small = of(14)
    val smallBold = of(14, 700)
    val h2 = of(24, 800, 1.1f)
    /** Chiffres de même largeur : les durées ne sautent pas. */
    val digits = small.copy(fontFeatureSettings = "tnum")

    fun title(size: Int) = of(size, 800, 1.05f).copy(letterSpacing = (-.02).em, lineBreak = LineBreak.Heading)
}
