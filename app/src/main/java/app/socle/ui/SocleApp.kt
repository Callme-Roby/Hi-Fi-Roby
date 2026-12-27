package app.socle.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import app.socle.Screen
import app.socle.SocleActions
import app.socle.SocleState
import app.socle.audio.SpotifyProbe
import app.socle.data.Covers
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Les seuils de mise en page de la maquette (règles @media). */
data class Frame(val wide: Boolean, val compact: Boolean, val narrow: Boolean) {
    /** Espace entre les blocs d'un écran. */
    val gap: Dp get() = if (compact) 6.dp else 14.dp
}

@Composable
fun SocleApp(s: SocleState, a: SocleActions, covers: Covers?, probe: SpotifyProbe) {
    val colors = remember(s.settings.color, s.settings.theme) { colorsFor(s.settings) }
    CompositionLocalProvider(LocalColors provides colors, LocalCovers provides covers) {
        BackHandler(s.locked || s.screen != Screen.PLAY || s.pinMode != null) {
            when {
                s.pinMode != null -> a.key("Annuler")
                s.locked -> if (s.screen == Screen.PLAY) a.say("Sortie bloquée par l'hôte") else a.show(Screen.PLAY)
                s.screen == Screen.SPOTIFY || s.screen == Screen.LINK -> a.show(Screen.SETTINGS)
                s.screen == Screen.QUEUE && s.onSpotify && s.spotify.opened != null -> a.closeItem()
                else -> a.show(Screen.PLAY)
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 600.dp && maxWidth >= maxHeight
            Box(Modifier.fillMaxSize().background(backdrop(colors, wide, s.screen == Screen.PLAY)))
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(if (wide) evenInsets() else WindowInsets.safeDrawing)) {
                Body(s, a, probe, wide)
            }
            if (s.pinMode != null) PinScreen(s, a, compact = maxHeight < 460.dp)
            Toast(s)
        }
    }
}

/** Couché, la caméra n'est que d'un côté : on garde la même place de l'autre, sinon tout paraît décalé. */
@Composable
private fun evenInsets(): WindowInsets {
    val i = WindowInsets.safeDrawing
    val d = LocalDensity.current
    val side = maxOf(i.getLeft(d, LayoutDirection.Ltr), i.getRight(d, LayoutDirection.Ltr))
    return WindowInsets(side, i.getTop(d), side, i.getBottom(d))
}

/** Le dégradé de la maquette : 100° en paysage, de haut en bas en portrait, uni sur les autres écrans en portrait. */
private fun backdrop(c: Colors, wide: Boolean, play: Boolean): Brush = when {
    wide -> object : ShaderBrush() {
        override fun createShader(size: Size): Shader {
            val r = Math.toRadians(100.0)
            val dx = sin(r).toFloat(); val dy = -cos(r).toFloat()
            val l = (abs(size.width * dx) + abs(size.height * dy)) / 2
            val o = Offset(size.width / 2, size.height / 2)
            return LinearGradientShader(
                Offset(o.x - dx * l, o.y - dy * l), Offset(o.x + dx * l, o.y + dy * l),
                listOf(c.top, c.bg), listOf(0f, .56f),
            )
        }
    }
    play -> Brush.verticalGradient(0f to c.top, .58f to c.bg)
    else -> Brush.verticalGradient(listOf(c.bg, c.bg))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BoxWithConstraintsScope.Body(s: SocleState, a: SocleActions, probe: SpotifyProbe, wide: Boolean) {
    val f = Frame(wide, compact = maxHeight < 460.dp && wide, narrow = maxWidth <= 400.dp)
    val play = s.screen == Screen.PLAY
    val full = maxWidth
    // Couché, le clavier prend la moitié de l'écran : on laisse toute la place à la saisie.
    val typing = WindowInsets.isImeVisible
    Column(Modifier.fillMaxSize()) {
        if (wide) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val high = maxHeight
                val fit = StageFit.of(full, high, f)
                if (typing) PanelContent(s, a, probe, f, max(20.dp, full / 2 - 280.dp), 8.dp, 0.dp)
                else {
                    // La pochette est centrée dans une zone qui garde la même marge de chaque côté d'elle.
                    Stage(s, a, f, Modifier.width(fit.side + fit.margin * 2).fillMaxHeight(), fit.side)
                    // 20 dp de plus de chaque côté : place pour les curseurs et les listes qui défilent.
                    Box(Modifier.padding(start = fit.margin + fit.side + fit.gap - 20.dp).width(fit.panel + 40.dp).fillMaxHeight()) {
                        PanelContent(s, a, probe, f, 20.dp, fit.top, (high - fit.bottom - 10.dp).coerceAtLeast(0.dp))
                    }
                }
            }
            if (!typing) Box(Modifier.fillMaxWidth(), Alignment.Center) {
                val tight = f.compact && full < 850.dp
                val limit = if (tight) full / 2 - 256.dp else if (f.compact) full / 2 - 264.dp else if (full < 960.dp) full / 2 - 288.dp else min(260.dp, full / 2 - 300.dp)
                if (!play && full >= 700.dp) Mini(
                    s, a, f, bare = full < if (f.compact) 800.dp else 850.dp, background = Color(0x55000000),
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = if (tight) 8.dp else if (full < 960.dp) 16.dp else 24.dp).widthIn(max = limit),
                )
                Nav(s, a, f, Modifier.background(Color(0x55000000), RoundedCornerShape(24.dp)))
            }
        } else {
            if (play) Stage(s, a, f, Modifier.weight(1f).fillMaxWidth())
            BoxWithConstraints(if (play) Modifier.fillMaxWidth() else Modifier.weight(1f).fillMaxWidth()) {
                PanelContent(s, a, probe, f, max(20.dp, maxWidth / 2 - 280.dp), 16.dp, 12.dp)
            }
            if (!play && !typing) MiniBar(s, a, Modifier.padding(8.dp))
            if (!typing) Nav(s, a, f, Modifier.align(Alignment.CenterHorizontally))
        }
        val bar = WindowInsets.navigationBars.let { it.getBottom(LocalDensity.current) > 0 }
        Spacer(Modifier.height(if (bar) 2.dp else 10.dp))
    }
}

@Composable internal fun colors() = LocalColors.current

@Composable
private fun PanelContent(s: SocleState, a: SocleActions, probe: SpotifyProbe, f: Frame, side: Dp, top: Dp, bottom: Dp) {
    if (s.screen == Screen.QUEUE) {
        val screen: @Composable (Modifier, PaddingValues) -> Unit = { m, p -> if (s.onSpotify) SpotifyQueueScreen(s, a, f, m, p) else QueueScreen(s, a, f, m, p) }
        screen(Modifier.fillMaxSize().padding(top = if (f.wide) top else 0.dp), PaddingValues(side, if (f.wide) 0.dp else 16.dp, side, 12.dp))
        return
    }
    val play = s.screen == Screen.PLAY
    Box(
        if (f.wide) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
        if (!f.wide) Alignment.TopCenter else if (play) Alignment.BottomCenter else Alignment.Center,
    ) {
        key(s.screen) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).fillMaxWidth().padding(
                    start = side, end = side,
                    top = if (f.compact) 10.dp else if (play && !f.wide) 20.dp else 16.dp,
                    bottom = if (play && f.wide) bottom else 12.dp,
                ),
                Arrangement.spacedBy(f.gap),
            ) {
                when (s.screen) {
                    Screen.PLAY -> PlayPanel(s, a, f)
                    Screen.SOUND -> SoundScreen(s, a, f, probe)
                    Screen.PARTY -> PartyScreen(s, a)
                    Screen.SETTINGS -> SettingsScreen(s, a)
                    Screen.SPOTIFY -> SpotifyScreen(s, a, probe)
                    Screen.LINK -> LinkScreen(s, a)
                    Screen.QUEUE -> Unit
                }
            }
        }
    }
}

/**
 * En portrait : barre pleine largeur au-dessus de la navigation. Elle prend sa propre place,
 * donc les listes s'arrêtent au-dessus d'elle et leur bas reste accessible.
 */
@Composable
private fun MiniBar(s: SocleState, a: SocleActions, modifier: Modifier) {
    val t = s.track ?: return
    val c = colors()
    val progress = smoothProgress(s)
    Row(
        modifier.fillMaxWidth().testTag("mini-lecteur").clip(RoundedCornerShape(10.dp)).background(c.up)
            // Lue au moment de dessiner : la ligne avance sans recalculer l'écran.
            .drawBehind {
                val h = 3.dp.toPx()
                drawRect(c.accent, Offset(0f, size.height - h), Size(size.width * progress(), h))
            }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(t, false, Modifier.size(44.dp).clip(RoundedCornerShape(6.dp)))
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(t.title, Type.bold, maxLines = 1)
            Text(t.artist, Type.small, c.dim, maxLines = 1)
        }
        IconButton(if (s.playing) Icons.pause else Icons.play, if (s.playing) "Pause" else "Lecture", size = 48.dp, iconSize = 28.dp) { a.playPause() }
    }
}

/**
 * Avancée dans le morceau, de 0 à 1. Le lecteur donne sa position quatre fois par seconde : entre deux,
 * on la prolonge. La ligne avance pixel par pixel : redessiner plus souvent ne se verrait pas et viderait
 * la batterie. En pause, la boucle s'arrête.
 */
@Composable
private fun smoothProgress(s: SocleState): () -> Float {
    var ms by remember { mutableFloatStateOf(s.positionMs.toFloat()) }
    val pixels = LocalConfiguration.current.screenWidthDp * LocalDensity.current.density
    LaunchedEffect(s.track?.id, s.index, s.playing, s.positionMs) {
        val from = s.positionMs
        val start = SystemClock.elapsedRealtime()
        if (!s.playing) { ms = from.toFloat(); return@LaunchedEffect }
        val step = (s.durationMs / pixels).toLong().coerceIn(16, 250)
        while (true) {
            val now = (from + SystemClock.elapsedRealtime() - start).toFloat()
            // Un léger retard du lecteur ne fait pas reculer la ligne ; un vrai saut est suivi aussitôt.
            if (now >= ms || ms - now > 200) ms = now
            delay(step)
        }
    }
    return { if (s.durationMs > 0) (ms / s.durationMs).coerceIn(0f, 1f) else 0f }
}

/** En paysage : petit lecteur condensé, à gauche de la navigation. */
@Composable
private fun Mini(s: SocleState, a: SocleActions, f: Frame, bare: Boolean, background: Color, modifier: Modifier) {
    val t = s.track ?: return
    Row(
        modifier.height(if (f.compact) 44.dp else 48.dp).clip(RoundedCornerShape(14.dp)).background(background)
            .padding(if (bare) PaddingValues(2.dp) else PaddingValues(6.dp, 0.dp, 4.dp, 0.dp)),
        Arrangement.spacedBy(if (f.compact) 6.dp else 10.dp), Alignment.CenterVertically,
    ) {
        if (!bare) {
            Cover(t, false, Modifier.size(if (f.compact) 32.dp else 36.dp).clip(RoundedCornerShape(8.dp)))
            Text(t.title, Type.smallBold, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
        }
        IconButton(if (s.playing) Icons.pause else Icons.play, if (s.playing) "Pause" else "Lecture", size = if (f.compact) 40.dp else 44.dp) { a.playPause() }
    }
}

@Composable
private fun Nav(s: SocleState, a: SocleActions, f: Frame, modifier: Modifier) {
    val items: List<Triple<Screen, ImageVector, String>> = listOf(
        Triple(Screen.PLAY, Icons.navPlay, "Lecture"), Triple(Screen.SOUND, Icons.navSound, "Son"),
        Triple(Screen.QUEUE, Icons.navQueue, "File"),
        Triple(Screen.PARTY, if (s.locked) Icons.lock else Icons.unlock, if (s.locked) "Débloquer" else "Soirée"),
        Triple(Screen.SETTINGS, Icons.navSettings, "Réglages"),
    )
    val c = colors()
    Row(modifier.testTag("navigation").widthIn(max = if (f.compact) 480.dp else 520.dp).fillMaxWidth().padding(if (f.compact) PaddingValues(6.dp, 0.dp) else PaddingValues(8.dp, 4.dp))) {
        for ((screen, icon, label) in items) {
            val on = s.screen == screen || screen == Screen.SETTINGS && (s.screen == Screen.SPOTIFY || s.screen == Screen.LINK)
            val tap = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).selectable(on, role = Role.Tab) { a.show(screen) }
            val tint = if (on) c.accent else c.dim
            val ink = if (on) c.ink else c.dim
            if (f.compact) Row(tap.height(44.dp), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                Icon(icon, tint, 20.dp)
                Text(label, Type.of(13, 700), ink, maxLines = 1)
            } else Column(tap.padding(vertical = 8.dp), Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
                Icon(icon, tint)
                Text(label, Type.of(13, 700), ink, maxLines = 1)
            }
        }
    }
}

@Composable
private fun BoxWithConstraintsScope.Toast(s: SocleState) {
    var shown by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(s.toastKey) {
        shown = s.toast
        delay(2600L + (s.toast?.length ?: 0) * 25L)
        shown = null
    }
    val text = shown ?: return
    Box(
        Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 14.dp, start = 16.dp, end = 16.dp)
            .background(colors().ink, RoundedCornerShape(24.dp)).padding(20.dp, 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) { Text(text, Type.bold, colors().bg) }
}
