package app.socle.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.viewinterop.AndroidView
import app.socle.SocleActions
import app.socle.SocleState
import app.socle.data.clock
import app.socle.visual.ChromeView
import app.socle.visual.ClipView
import app.socle.visual.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Où tombent la pochette et le panneau en paysage. Les deux forment un bloc centré :
 * la marge à gauche de la pochette est égale à celle à droite du panneau.
 */
class StageFit(val side: Dp, val top: Dp, val bottom: Dp, val margin: Dp, val gap: Dp, val panel: Dp) {
    companion object {
        fun of(width: Dp, height: Dp, f: Frame): StageFit {
            val padTop = if (f.compact) 8.dp else 16.dp
            val padBottom = if (f.compact) 8.dp else 12.dp
            val padSide = if (f.compact) 16.dp else 24.dp
            val head = if (f.compact) 52.dp else 56.dp // sélecteur (44) et son espace
            val inner = height - padTop - padBottom
            val side = min(width / 2 - padSide * 2, inner - head)
            val gap = if (f.compact) 48.dp else 64.dp
            val panel = min(min(560.dp, width / 2 - 40.dp), width - padSide * 2 - side - gap)
            val margin = (width - side - gap - panel) / 2
            val top = padTop + (inner - head - side) / 2 + head
            return StageFit(side, top, top + side, margin, gap, panel)
        }
    }
}

@Composable
fun Stage(s: SocleState, a: SocleActions, f: Frame, modifier: Modifier, fixed: Dp? = null) {
    val pad = if (f.compact) Modifier.padding(16.dp, 8.dp)
    else if (f.wide) Modifier.padding(24.dp, 16.dp, 24.dp, 12.dp) else Modifier.padding(20.dp, 12.dp, 20.dp, 4.dp)
    BoxWithConstraints(modifier) {
        val full = maxWidth
        BoxWithConstraints(Modifier.fillMaxSize().then(pad), if (f.wide) Alignment.Center else Alignment.TopCenter) {
            val gap = if (f.compact) 8.dp else 12.dp
            val side = fixed ?: min(maxWidth, maxHeight - 44.dp - gap)
            Column(Modifier.width(side), Arrangement.spacedBy(gap), Alignment.CenterHorizontally) {
                Segments(listOf("Pochette", "Visuel"), if (s.visual) 1 else 0) { a.visual(it == 1) }
                Square(s, a, f, side)
            }
        }
        val left = if (f.compact) 20.dp else if (f.wide) 24.dp else 20.dp
        Row(
            Modifier.offset(left, if (f.compact) 8.dp else if (f.wide) 16.dp else 12.dp).height(44.dp)
                // Le nom s'arrête avant le sélecteur, centré, qui fait 155 de large.
                .widthIn(max = (full - 155.dp) / 2 - left - 8.dp)
                .semantics(mergeDescendants = true) { contentDescription = "Sortie du son" },
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            // Sans enceinte, le nom reste gris : la couleur d'accent signale une vraie connexion Bluetooth.
            val o = s.output
            val tint = if (o.bluetooth) colors().accent else colors().dim
            Icon(if (o.bluetooth) Icons.bluetooth else if (o.name == "Téléphone") Icons.phone else Icons.headphones, tint, 18.dp)
            Text(o.name, Type.smallBold, tint, maxLines = 1)
        }
    }
}

@Composable
private fun Square(s: SocleState, a: SocleActions, f: Frame, side: Dp) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier.testTag("pochette").size(side).dropShadow(shape, Shadow(radius = 40.dp, color = Color(0x99000000), offset = DpOffset(0.dp, 14.dp)))
            .clip(shape).background(Color(0xFF0E0F10)),
    ) {
        if (s.visual) Visual(s, a) else Cover(s.track, true, Modifier.fillMaxSize())
        // Spotify demande de ne rien poser sur ses pochettes : la source est alors indiquée près du titre.
        if (!s.onSpotify) Row(
            Modifier.align(Alignment.BottomStart).padding(12.dp).height(44.dp).background(Color(0xBB000000), CircleShape)
                .padding(start = 8.dp, end = 16.dp).semantics(mergeDescendants = true) { contentDescription = "Lecture depuis" },
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            Box(Modifier.size(28.dp).background(Color(0xFFF2EAD8), CircleShape), Alignment.Center) { Icon(Icons.phoneBold, Color(0xFF17120A), 16.dp) }
            Text("Téléphone", Type.smallBold)
        }
        if (s.visual && !s.locked && s.track != null && !s.onSpotify) {
            val clip = s.clip != null
            Row(
                Modifier.align(Alignment.BottomEnd).padding(12.dp).height(44.dp).clip(CircleShape).background(Color(0xBB000000))
                    .clickable(role = Role.Button) { a.toggleClip() }
                    .semantics { contentDescription = if (clip) "Retirer la boucle vidéo" else "Ajouter une boucle vidéo" }
                    .padding(start = 12.dp, end = if (f.compact) 12.dp else 16.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                Icon(Icons.clip, colors().ink, 20.dp)
                if (!f.compact) Text(if (clip) "Retirer" else "Boucle", Type.smallBold)
            }
        }
    }
}

/** Boucle vidéo du morceau si elle existe, sinon chrome liquide aux couleurs de la pochette. */
@Composable
private fun Visual(s: SocleState, a: SocleActions) {
    val clip = s.clip
    if (clip != null) {
        AndroidView({ ClipView(it) { a.clipFailed() } }, Modifier.fillMaxSize(), onRelease = { it.release() }) { it.show(clip, s.playing) }
        return
    }
    var broken by remember { mutableStateOf(false) }
    if (broken) {
        Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
            Text("Ce téléphone ne peut pas afficher le visuel", color = colors().dim, align = TextAlign.Center)
        }
        return
    }
    val cover = rememberCover(s.track, true)
    val accent = colors().accent
    var four by remember { mutableStateOf(Palette.fromAccent(accent.red, accent.green, accent.blue)) }
    LaunchedEffect(cover, accent) {
        four = if (cover == null) Palette.fromAccent(accent.red, accent.green, accent.blue)
        else withContext(Dispatchers.Default) { Palette.from(cover) }
    }
    AndroidView({ ChromeView(it) { broken = true } }, Modifier.fillMaxSize()) {
        it.colors = four
        it.seed = (s.index % 5) * 1.7f
    }
}

@Composable
fun PlayPanel(s: SocleState, a: SocleActions, f: Frame) {
    val c = colors()
    val t = s.track
    if (t == null) return if (s.onSpotify) SpotifyEmpty(s, a) else Empty(s, a)
    Column {
        val vmin = LocalConfiguration.current.run { minOf(screenWidthDp, screenHeightDp) }
        Text(t.title, Type.title(if (f.compact) 28 else (vmin * .05f).toInt().coerceIn(30, 48)), maxLines = 2)
        Text(t.artist, Type.of(18), c.dim, maxLines = 1)
        if (s.onSpotify) SpotifyBadge(s, Modifier.padding(top = if (f.compact) 2.dp else 8.dp))
    }
    val can = s.can
    Box(Modifier.fillMaxWidth().height(53.dp)) {
        var drag by remember { mutableStateOf<Float?>(null) }
        val total = s.durationMs.coerceAtLeast(1)
        val at = drag ?: s.positionMs.toFloat().coerceAtMost(total.toFloat())
        Slider(
            at, 0f..total.toFloat(), "Position dans le morceau", Modifier.fillMaxWidth(), enabled = can.seek && s.durationMs > 0,
            description = "${clock(at.toLong())} sur ${clock(s.durationMs)}",
            onDone = { drag = null; a.seek(it.toLong()) },
        ) { drag = it }
        Row(Modifier.fillMaxWidth().align(Alignment.BottomCenter), Arrangement.SpaceBetween) {
            Text(clock(at.toLong()), Type.digits, c.dim)
            Text(clock(s.durationMs), Type.digits, c.dim)
        }
    }
    // Compte gratuit : trois boutons, sans les réglages que Spotify réserve à Premium.
    Row(Modifier.fillMaxWidth(), if (s.fullControls) Arrangement.SpaceBetween else Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        if (s.fullControls) Mode(Icons.shuffle, "Lecture aléatoire", s.shuffling, can.shuffle) { a.shuffle() }
        IconButton(Icons.previous, "Morceau précédent", 52.dp, 28.dp, enabled = can.previous) { a.previous() }
        IconButton(
            if (s.playing) Icons.pause else Icons.play, if (s.playing) "Pause" else "Lecture",
            if (f.compact) 60.dp else 76.dp, 36.dp, c.on, background = c.accent,
        ) { a.playPause() }
        IconButton(Icons.next, "Morceau suivant", 52.dp, 28.dp, enabled = can.next) { a.next() }
        if (s.fullControls) Mode(Icons.repeat, "Répéter ce morceau", s.repeating, can.repeat) { a.repeat() }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Icon(Icons.volume, c.ink)
        // Android règle le volume par paliers : pendant le geste, le curseur suit quand même le doigt.
        var drag by remember { mutableStateOf<Float?>(null) }
        val max = if (s.locked) s.settings.maxVolume else 100
        val v = (drag ?: s.volume.toFloat()).coerceAtMost(max.toFloat())
        Slider(v, 0f..max.toFloat(), "Volume", Modifier.weight(1f), onDone = { a.volume(it.toInt()); drag = null }) { drag = it; a.volume(it.toInt()) }
        Text("${v.toInt()} %", Type.digits, modifier = Modifier.width(44.dp), align = TextAlign.End, maxLines = 1)
    }
}

@Composable
private fun Mode(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val c = colors()
    Box(Modifier.size(52.dp)) {
        IconButton(icon, if (on) "$label, activé" else label, 52.dp, 28.dp, if (on) c.accent else c.ink, enabled, onClick = onClick)
        if (on) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).size(5.dp).background(c.accent, CircleShape))
    }
}

/** Rien à lire : on dit pourquoi, et quoi faire. */
@Composable
private fun Empty(s: SocleState, a: SocleActions) {
    when {
        s.scanning -> Text("Recherche de ta musique…", Type.h2)
        !s.allowed -> {
            Text("Ta musique", Type.title(30))
            Text("Socle a besoin de ton accord pour lire les fichiers audio du téléphone.", color = colors().dim)
            Cta("Autoriser l'accès") { a.askPermission() }
            TextAction("Choisir des fichiers un par un") { a.addFiles() }
        }
        else -> {
            Text("Aucun morceau trouvé", Type.title(30))
            Text("Copie de la musique sur ton téléphone, ou ajoute des fichiers à la main.", color = colors().dim)
            Cta("Ajouter ma musique", Icons.plus) { a.addFiles() }
        }
    }
}
