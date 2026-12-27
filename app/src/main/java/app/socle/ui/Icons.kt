package app.socle.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Pictos de la maquette, tracé pour tracé. */
object Icons {
    private fun circle(x: Float, y: Float, r: Float) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"
    private fun rect(x: Float, y: Float, w: Float, h: Float, r: Float) =
        "M${x + r} ${y}h${w - 2 * r}a$r $r 0 0 1 $r ${r}v${h - 2 * r}a$r $r 0 0 1 ${-r} ${r}h${-(w - 2 * r)}a$r $r 0 0 1 ${-r} ${-r}v${-(h - 2 * r)}a$r $r 0 0 1 $r ${-r}z"

    private fun icon(vararg paths: String, fill: Boolean = false, width: Float = 2f): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
            for (p in paths) addPath(
                addPathNodes(p),
                fill = if (fill) SolidColor(Color.Black) else null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()

    val bluetooth = icon("m7 7 10 10-5 5V2l5 5L7 17")
    val phone = icon(rect(7f, 3f, 10f, 18f, 2.5f), "M11 17.5h2")
    val phoneBold = icon(rect(7f, 3f, 10f, 18f, 2.5f), "M11 17.5h2", width = 2.4f)
    val headphones = icon("M4 15v-3a8 8 0 0 1 16 0v3", rect(3f, 14f, 4f, 6f, 1.5f), rect(17f, 14f, 4f, 6f, 1.5f))
    val clip = icon(rect(3f, 5f, 18f, 14f, 3f), "M12 9v6M9 12h6")
    val shuffle = icon("M3 6h3c6 0 6 12 12 12h3M3 18h3c2 0 3.3-1.3 4.3-3M13.7 9c1-1.7 2.3-3 4.3-3h3M18 3l3 3-3 3M18 15l3 3-3 3")
    val previous = icon("M19 5v14L8 12zM5 5v14", fill = true)
    val next = icon("M5 5v14l11-7zM19 5v14", fill = true)
    val repeat = icon("M4 11V9a3 3 0 0 1 3-3h13M17 3l3 3-3 3M20 13v2a3 3 0 0 1-3 3H4M7 21l-3-3 3-3")
    val play = icon("M7 4v16l13-8z", fill = true)
    val pause = icon("M7 5h2v14H7zM15 5h2v14h-2z", fill = true)
    val volume = icon("M4 9v6h4l5 4V5L8 9zM17 9a4 4 0 0 1 0 6")
    val note = icon("M9 18V5l11-2v13", circle(6.5f, 18f, 2.5f), circle(17.5f, 16f, 2.5f))
    val plus = icon("M12 5v14M5 12h14")
    val lock = icon(rect(5f, 11f, 14f, 10f, 2f), "M8 11V7a4 4 0 0 1 8 0v4")
    val unlock = icon(rect(5f, 11f, 14f, 10f, 2f), "M8 11V7a4 4 0 0 1 7.5-2")
    val back = icon("M15 5l-7 7 7 7")
    val forward = icon("M9 5l7 7-7 7")

    val navPlay = icon(circle(12f, 12f, 9f), circle(12f, 12f, 2.5f))
    val navSound = icon("M6 3v7M6 16v5M12 3v3M12 12v9M18 3v10M18 19v2", circle(6f, 13f, 2.5f), circle(12f, 9f, 2.5f), circle(18f, 16f, 2.5f))
    val navQueue = icon("M4 6h16M4 12h10M4 18h10M18 12v7l4-3.5z")
    val navSettings = icon("M4 7h9M19 7h1M4 17h1M11 17h9", circle(16f, 7f, 3f), circle(8f, 17f, 3f))
}

/** Picto décoratif : le texte lu par TalkBack est sur le bouton qui le contient. */
@Composable
fun Icon(icon: ImageVector, tint: Color, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    Image(rememberVectorPainter(icon), null, modifier.size(size), colorFilter = ColorFilter.tint(tint))
}
