package app.socle.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import app.socle.data.Covers
import app.socle.data.Track

val LocalCovers = staticCompositionLocalOf<Covers?> { null }

/** Pochette contenue dans le fichier, ou null si elle manque ou n'est pas encore chargée. */
@Composable
fun rememberCover(track: Track?, large: Boolean): Bitmap? {
    val covers = LocalCovers.current
    val id = track?.image
    var bitmap by remember(id, large) { mutableStateOf(id?.let { covers?.cached(it, large) ?: covers?.cached(it, false) }) }
    LaunchedEffect(id, large) { if (id != null) covers?.load(id, large)?.let { bitmap = it } }
    return bitmap
}

@Composable
fun Cover(track: Track?, large: Boolean, modifier: Modifier = Modifier) {
    val b = rememberCover(track, large)
    if (b != null) Image(remember(b) { b.asImageBitmap() }, null, modifier, contentScale = ContentScale.Crop)
    else Vinyl(track?.id.orEmpty(), modifier)
}

/** Quatre pochettes différentes, comme les playlists de la maquette ; une seule s'il n'y en a pas quatre. */
@Composable
fun Mosaic(tracks: List<Track>, modifier: Modifier) {
    val four = remember(tracks) { tracks.asSequence().distinctBy { if (it.albumId != 0L) "a${it.albumId}" else it.id }.take(4).toList() }
    if (four.size < 4) Cover(four.firstOrNull(), false, modifier.aspectRatio(1f))
    else Column(modifier.aspectRatio(1f)) {
        for (row in four.chunked(2)) Row(Modifier.weight(1f)) {
            for (t in row) Cover(t, false, Modifier.weight(1f).fillMaxSize())
        }
    }
}

/** Couleurs des cinq premiers titres de la maquette : fond, étiquette, bas de l'étiquette. */
private val vinyls = listOf(
    Triple(0xFFFFC24D, 0xFFFFF1DC, 0xFF8F1626), Triple(0xFFC9331A, 0xFF231A00, 0xFFFFCF1F),
    Triple(0xFFFF8FA8, 0xFFFFE3EA, 0xFF35102F), Triple(0xFFFF8A4C, 0xFFEAFAF6, 0xFF045A66),
    Triple(0xFFB3123D, 0xFF2C0613, 0xFFFFC2CF),
)
private val shine = PathParser().parsePathString(
    "M196 204 82 88A164 164 0 0 1 150 47zM196 204 310 320A164 164 0 0 1 242 361z"
).toPath()

/** Le disque de la maquette, pour les fichiers sans pochette. */
@Composable
private fun Vinyl(id: String, modifier: Modifier) {
    val (bg, label, half) = vinyls[Math.floorMod(id.hashCode(), vinyls.size)]
    Canvas(modifier.clipToBounds()) {
        drawRect(Color(bg))
        scale(size.minDimension / 400f, Offset.Zero) { disc(Color(label), Color(half)) }
    }
}

private fun DrawScope.disc(label: Color, half: Color) {
    val c = Offset(196f, 204f)
    drawOval(Color.Black.copy(alpha = .16f), Offset(46f, 58f), Size(332f, 328f))
    drawCircle(Color(0xFF1C1017), 164f, c)
    repeat(9) { drawCircle(Color(0xFF43303A), 74f + it * 10, c, style = Stroke(1.5f)) }
    drawPath(shine, Color.White.copy(alpha = .13f))
    drawCircle(label, 58f, c)
    drawArc(half, 0f, 180f, true, Offset(138f, 146f), Size(116f, 116f))
    drawCircle(Color.White, 6f, c)
}
