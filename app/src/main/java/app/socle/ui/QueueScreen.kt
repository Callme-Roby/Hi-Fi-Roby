package app.socle.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.socle.SocleActions
import app.socle.SocleState
import app.socle.data.Playlist
import app.socle.data.Playlists
import app.socle.data.Track
import app.socle.data.clock
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Au-delà, on montre la suite proche et un lien vers le reste : les playlists restent à portée de doigt. */
private const val SHORT = 30

@Composable
fun QueueScreen(s: SocleState, a: SocleActions, f: Frame, modifier: Modifier, padding: PaddingValues) = BoxWithConstraints(modifier) {
    val c = colors()
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var whole by rememberSaveable { mutableStateOf(false) }

    val from = if (whole || s.queue.size <= SHORT + 5) 0 else (s.index - 1).coerceIn(0, s.queue.size - SHORT)
    val shown = if (whole || s.queue.size <= SHORT + 5) s.queue else s.queue.subList(from, from + SHORT)
    val cut = shown.size < s.queue.size
    val all = remember(s.library, s.settings.added) { Playlists.merge(s.library, s.settings.added) }
    val results = remember(all, query) { Playlists.search(all, query) }
    val columns = ((maxWidth - padding.calculateStartPadding(LayoutDirection.Ltr) * 2 + 14.dp) / 146.dp).toInt().coerceAtLeast(2)
    // Titre, puis les morceaux (ou « file vide »), puis le lien éventuel.
    val playlistsAt = 1 + maxOf(shown.size, 1) + (if (cut) 1 else 0)

    LazyColumn(state = list, contentPadding = padding) {
        item {
            Row(Modifier.fillMaxWidth().height(28.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("File d'attente", Type.h2, maxLines = 1)
                if (s.settings.playlistName.isNotEmpty()) Row(
                    Modifier.weight(1f, false).padding(start = 12.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button) {
                        scope.launch { list.animateScrollToItem(playlistsAt) }
                    },
                    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
                ) {
                    Icon(Icons.note, c.accent, 18.dp)
                    Text(s.settings.playlistName, Type.smallBold, c.accent, maxLines = 1)
                }
            }
            Spacer(Modifier.height(f.gap))
        }
        if (s.queue.isEmpty()) item { Text(if (s.scanning) "Recherche de ta musique…" else "La file est vide.", color = c.dim, modifier = Modifier.padding(vertical = 8.dp)) }
        itemsIndexed(shown) { i, t ->
            val on = from + i == s.index
            TrackRow(t, on, Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) c.soft else Color.Transparent)
                .clickable(role = Role.Button) { a.jump(from + i) }.semantics { selected = on }) {
                if (t.durationMs > 0) Text(clock(t.durationMs), color = c.dim)
            }
        }
        if (cut) item { TextAction("Voir toute la file (${s.queue.size} titres)") { whole = true } }

        item {
            Text("Tes playlists", Type.h2, modifier = Modifier.padding(top = 28.dp, bottom = 14.dp))
            Search(query, { query = it }, Modifier.onFocusChanged {
                if (it.isFocused) scope.launch { delay(250); list.animateScrollToItem(playlistsAt) }
            }) { focus.clearFocus() }
            Spacer(Modifier.height(14.dp))
        }
        if (query.isNotBlank()) {
            if (results.isEmpty()) item { Text("Aucun titre trouvé. Essaie un artiste ou un genre.", color = c.dim, modifier = Modifier.padding(8.dp)) }
            items(results) { t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TrackRow(t, false, Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) {
                        a.playNow(t)
                        if (!s.skipBlocked) { query = ""; focus.clearFocus(); scope.launch { list.scrollToItem(0) } }
                    }) {}
                    IconButton(Icons.plus, "Ajouter ${t.title} à la file") { a.enqueue(t) }
                }
            }
        } else items(s.playlists.chunked(columns)) { row ->
            Row(Modifier.padding(bottom = 16.dp), Arrangement.spacedBy(14.dp)) {
                for (p in row) PlaylistCard(p, p.id == s.settings.playlistId, Modifier.weight(1f)) {
                    a.open(p)
                    if (!s.skipBlocked) scope.launch { list.scrollToItem(0) }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }

        item {
            Column(Modifier.padding(top = 8.dp), Arrangement.spacedBy(12.dp)) {
                if (!s.allowed) {
                    Text("Socle n'a pas encore accès à la musique du téléphone.", color = c.dim)
                    Cta("Autoriser l'accès") { a.askPermission() }
                }
                // Le sélecteur de fichiers est une autre appli : inaccessible quand la sortie est bloquée.
                if (!s.locked || s.settings.guests.skip && s.settings.guests.exit) Cta("Ajouter ma musique", Icons.plus) { a.addFiles() }
                Text(
                    "Ces playlists sont faites à partir des fichiers de ton téléphone. Pour celles de Spotify, choisis Spotify dans Réglages.",
                    Type.small, c.dim,
                )
            }
        }
    }
}

@Composable
internal fun TrackRow(t: Track, on: Boolean, modifier: Modifier, end: @Composable () -> Unit) {
    val c = colors()
    Row(modifier.fillMaxWidth().padding(8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Cover(t, false, Modifier.size(56.dp).clip(RoundedCornerShape(6.dp)))
        Column(Modifier.weight(1f)) {
            Text(t.title, Type.bold, if (on) c.accent else c.ink, maxLines = 2)
            Text(t.artist, color = c.dim, maxLines = 1)
        }
        end()
    }
}

@Composable
private fun PlaylistCard(p: Playlist, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = colors()
    Column(modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick), Arrangement.spacedBy(2.dp)) {
        val shape = RoundedCornerShape(10.dp)
        Box(Modifier.padding(bottom = 6.dp)) {
            Mosaic(p.tracks, Modifier.fillMaxWidth().clip(shape))
            if (on) Box(Modifier.matchParentSize().border(3.dp, c.accent, shape))
        }
        Text(p.name, Type.bold, if (on) c.accent else c.ink, maxLines = 2)
        Text(if (p.tracks.size > 1) "${p.tracks.size} titres" else "1 titre", Type.small, c.dim)
    }
}

@Composable
internal fun Search(value: String, onChange: (String) -> Unit, modifier: Modifier, hint: String = "Chercher un titre ou un artiste", onDone: () -> Unit) {
    val c = colors()
    BasicTextField(
        value, onChange,
        modifier.fillMaxWidth().height(48.dp).background(c.soft, CircleShape).semantics { contentDescription = hint },
        textStyle = Type.body, singleLine = true, cursorBrush = SolidColor(c.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions { onDone() },
    ) { field ->
        Box(Modifier.padding(horizontal = 20.dp), Alignment.CenterStart) {
            if (value.isEmpty()) Text(hint, color = c.dim, maxLines = 1)
            field()
        }
    }
}
