package app.socle.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.socle.Screen
import app.socle.SocleActions
import app.socle.SocleState
import app.socle.audio.EqLink
import app.socle.audio.EqMath
import app.socle.audio.SpotifyProbe
import app.socle.data.Presets
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

private val HZ = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
private val simple = listOf("Basses" to listOf(0, 1, 2), "Médiums" to listOf(3, 4, 5, 6), "Aigus" to listOf(7, 8, 9))
private val fine = HZ.mapIndexed { i, h -> h to listOf(i) }

/** « +1,5 », « −6 », « 0 ». */
fun decibels(v: Float): String {
    val r = (v * 2).roundToInt() / 2f
    val n = if (abs(r) % 1f == 0f) abs(r).toInt().toString() else abs(r).toString().replace('.', ',')
    return (if (r > 0) "+" else if (r < 0) "−" else "") + n
}

@Composable
fun SoundScreen(s: SocleState, a: SocleActions, f: Frame, probe: SpotifyProbe) {
    val c = colors()
    val set = s.settings
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text("Égaliseur", if (f.narrow) Type.of(20, 800, 1.1f) else Type.h2, maxLines = 1)
        Segments(listOf("Profils", "Genres"), if (set.genresTab) 1 else 0, c.soft) { a.eqTab(it == 1) }
        Toggle(set.eqOn, "Égaliseur actif") { a.eqOn() }
    }

    if (s.onSpotify) SpotifySound(s, a, probe)

    var naming by rememberSaveable { mutableStateOf(false) }
    val chips = rememberScrollState()
    LaunchedEffect(set.genresTab) { chips.scrollTo(0) }
    Row(
        Modifier.then(if (f.wide) Modifier else Modifier.bleed(20.dp)).horizontalScroll(chips)
            .padding(horizontal = if (f.wide) 3.dp else 20.dp, vertical = 3.dp),
        Arrangement.spacedBy(8.dp),
    ) {
        val genre = s.track?.genre
        // Spotify ne dit pas le genre : le mode Auto n'y a pas d'effet.
        val auto = set.auto && !s.onSpotify
        if (set.genresTab) Chip(if (genre != null) "Auto : $genre" else "Auto", auto) { a.autoGenre() }
        for (p in if (set.genresTab) Presets.genres else Presets.profiles + set.mine) {
            Chip(p.name, p.name == set.preset && !auto) { naming = false; a.preset(p.name) }
        }
        if (set.preset.isEmpty()) Chip("Personnalisé", true) {}
    }

    val vh = LocalConfiguration.current.screenHeightDp
    Bands(s, a, if (f.compact) 158.dp else (vh * .34f).toInt().coerceIn(190, 300).dp)

    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Segments(listOf("Simple", "10 bandes"), if (set.fine) 1 else 0, c.soft) { a.eqFine(it == 1) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextAction("Annuler", s.canUndo) { a.undo() }
            if (set.preset.isEmpty()) TextAction("Enregistrer") { naming = true }
            if (set.mine.any { it.name == set.preset }) TextAction("Supprimer") { a.deleteProfile() }
        }
    }
    if (naming && set.preset.isEmpty()) NameForm { if (a.saveProfile(it)) naming = false }

    Column {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("Bass boost", Type.bold)
            Toggle(set.bassOn, "Bass boost") { a.bassOn() }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Slider(
                set.bass.toFloat(), 1f..10f, "Intensité du bass boost", Modifier.weight(1f), set.bassOn,
                "${set.bass} décibels", step = 1f,
            ) { a.bass(it.roundToInt()) }
            Text("+${set.bass} dB", Type.digits, modifier = Modifier.width(56.dp), align = TextAlign.End, maxLines = 1)
        }
    }
}

/** Dit si le réglage agit vraiment sur Spotify, et quoi faire sinon. */
@Composable
private fun SpotifySound(s: SocleState, a: SocleActions, probe: SpotifyProbe) {
    val c = colors()
    when (probe.link) {
        EqLink.OFF -> Unit
        EqLink.ACTIVE -> Text("Actif sur Spotify", Type.smallBold, c.accent)
        EqLink.ASSUMED -> Text("Posé sur la dernière session connue de Spotify. Si tu n'entends aucun changement, ferme complètement Spotify et relance un morceau.", Type.small, c.dim)
        EqLink.WAITING -> Column {
            Text("En attente du son de Spotify. Lance un morceau. S'il joue déjà, ferme complètement Spotify et relance-le.", Type.small, c.dim)
            if (!s.exitBlocked) TextAction("Ouvrir Spotify") { a.openSpotify() }
        }
        EqLink.FAILED -> Column {
            Text("Sans effet sur Spotify : ${probe.error}", Type.small, c.accent)
            if (!s.locked) TextAction("Ouvrir le Test Spotify") { a.show(Screen.SPOTIFY) }
        }
    }
}

/** Dépasse des deux côtés, pour que la rangée défile jusqu'au bord de l'écran. */
private fun Modifier.bleed(by: Dp) = layout { m, constraints ->
    val extra = by.roundToPx() * 2
    val p = m.measure(constraints.copy(minWidth = constraints.maxWidth + extra, maxWidth = constraints.maxWidth + extra))
    layout(constraints.maxWidth, p.height) { p.place(-extra / 2, 0) }
}

@Composable
private fun NameForm(onSave: (String) -> Unit) {
    val c = colors()
    var name by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicTextField(
            name, { name = it.take(24) },
            Modifier.weight(1f).height(48.dp).background(c.soft, RoundedCornerShape(14.dp))
                .border(2.dp, c.line, RoundedCornerShape(14.dp)).focusRequester(focus)
                .semantics { contentDescription = "Nom du profil" },
            textStyle = Type.body, singleLine = true, cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions { onSave(name) },
        ) { field ->
            Box(Modifier.padding(horizontal = 14.dp), Alignment.CenterStart) {
                if (name.isEmpty()) Text("Nom du profil", color = c.dim)
                field()
            }
        }
        Cta("OK", modifier = Modifier, height = 48.dp) { onSave(name) }
    }
}

@Composable
private fun Bands(s: SocleState, a: SocleActions, height: Dp) {
    val c = colors()
    val set = s.settings
    val groups = if (set.fine) fine else simple
    val sound = s.sound
    val curve = remember(sound) { FloatArray(101) { EqMath.response(sound, 31.25 * 2.0.pow(it / 10.0 - .5)).toFloat() } }
    fun level(bands: List<Int>) = bands.map { set.eq[it] }.average().toFloat()

    Box(Modifier.fillMaxWidth().height(height)) {
        Row(Modifier.fillMaxSize()) {
            for ((name, bands) in groups) {
                val v = level(bands)
                val current by rememberUpdatedState(bands)
                Column(
                    Modifier.weight(1f).fillMaxHeight()
                        .semantics(mergeDescendants = true) {
                            contentDescription = if (set.fine) name.replace("k", " kilo") + "hertz" else name
                            stateDescription = decibels(v) + " décibels"
                            progressBarRangeInfo = ProgressBarRangeInfo(v, -12f..12f)
                            setProgress { a.markEq(); a.setBands(current, it); true }
                        }
                        .pointerInput(set.fine) {
                            // Le geste part tout de suite : sinon la page défilerait à la place du réglage.
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                a.markEq()
                                val edge = 24.dp.toPx(); val h = size.height - 2 * edge
                                fun move(y: Float) = a.setBands(current, 12 - (y - edge) / h * 24)
                                move(down.position.y)
                                while (true) {
                                    val p = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                    if (!p.pressed) break
                                    move(p.position.y)
                                    p.consume()
                                }
                            }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(decibels(v), Type.of(13, 700).copy(fontFeatureSettings = "tnum"), maxLines = 1, modifier = Modifier.height(24.dp))
                    Box(Modifier.weight(1f).width(2.dp).background(c.line))
                    Box(Modifier.height(24.dp), Alignment.BottomCenter) { Text(name, Type.of(13), c.dim, maxLines = 1) }
                }
            }
        }
        // Par-dessus les traits : la courbe réelle du son, puis les boutons.
        Canvas(Modifier.fillMaxSize().padding(vertical = 24.dp).alpha(if (set.eqOn) 1f else .35f)) {
            fun y(g: Float) = (12 - g.coerceIn(-13f, 13f)) / 24 * size.height
            val line = Path().apply { curve.forEachIndexed { i, g -> (i / 100f * size.width).let { x -> if (i == 0) moveTo(x, y(g)) else lineTo(x, y(g)) } } }
            val mid = size.height / 2
            val area = Path().apply { moveTo(0f, mid); curve.forEachIndexed { i, g -> lineTo(i / 100f * size.width, y(g)) }; lineTo(size.width, mid); close() }
            drawPath(area, c.accent.copy(alpha = .28f))
            drawLine(c.dim, Offset(0f, mid), Offset(size.width, mid), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 6.dp.toPx())))
            drawPath(line, c.accent, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            groups.forEachIndexed { i, (_, bands) ->
                val at = Offset((i + .5f) / groups.size * size.width, y(level(bands)))
                drawCircle(c.accent, 14.dp.toPx(), at)
                drawCircle(c.bg, 12.dp.toPx(), at)
                drawCircle(c.ink, 8.dp.toPx(), at)
            }
        }
    }
}
