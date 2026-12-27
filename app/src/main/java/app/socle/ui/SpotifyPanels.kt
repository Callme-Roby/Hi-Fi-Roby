package app.socle.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.socle.R
import app.socle.Screen
import app.socle.SocleActions
import app.socle.SocleState
import app.socle.spotify.Account
import app.socle.spotify.Item
import app.socle.spotify.Link

/** Source et type de compte, tels que Spotify les donne. */
@Composable
fun SpotifyBadge(s: SocleState, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Image(painterResource(R.drawable.logo_spotify), null, Modifier.size(21.dp))
    Text(s.spotify.account.label, Type.smallBold, colors().dim, maxLines = 1)
}

/** Spotify est choisi mais rien ne s'affiche encore : on dit pourquoi, et quoi faire. */
@Composable
fun SpotifyEmpty(s: SocleState, a: SocleActions) {
    val c = colors()
    val y = s.spotify
    SpotifyBadge(s)
    when {
        !y.installed -> {
            Text("Spotify n'est pas installé", Type.title(28))
            Text("Installe l'appli Spotify et connecte-toi, puis reviens ici.", color = c.dim)
        }
        !y.access && y.link != Link.ON -> {
            Text("Relie Spotify à Socle", Type.title(28))
            Text("Il faut une autorisation d'Android pour afficher et piloter ce que joue Spotify.", color = c.dim)
            if (!s.locked) Cta("Commencer") { a.show(Screen.LINK) }
        }
        else -> {
            Text("Rien en lecture", Type.title(28))
            if (y.link == Link.ON) {
                Text("Choisis une playlist dans la file.", color = c.dim)
                Cta("Voir les playlists") { a.show(Screen.QUEUE) }
            } else if (s.exitBlocked) Text("L'hôte doit lancer un morceau dans Spotify.", color = c.dim)
            else {
                Text("Lance un morceau dans Spotify, puis reviens : il s'affichera ici.", color = c.dim)
                Cta("Ouvrir Spotify") { a.openSpotify() }
            }
        }
    }
}

/**
 * L'écran File quand Spotify est choisi.
 * Premium : on ouvre une playlist, on choisit un titre, on l'ajoute à la file.
 * Gratuit : on lance une playlist, Spotify choisit l'ordre.
 * Non vérifié : Android ne donne pas les playlists, on choisit dans Spotify.
 */
@Composable
fun SpotifyQueueScreen(s: SocleState, a: SocleActions, f: Frame, modifier: Modifier, padding: PaddingValues) = BoxWithConstraints(modifier) {
    val y = s.spotify
    val c = colors()
    val columns = ((maxWidth - padding.calculateStartPadding(LayoutDirection.Ltr) * 2 + 14.dp) / 146.dp).toInt().coerceAtLeast(2)
    val opened = y.opened
    if (opened != null) return@BoxWithConstraints Opened(s, a, opened, padding)

    LazyColumn(contentPadding = padding) {
        item {
            Text(if (y.premium) "Ta musique Spotify" else if (y.account == Account.FREE) "Lance une playlist" else "Ta musique", Type.h2, maxLines = 1)
            SpotifyBadge(s, Modifier.padding(top = 6.dp, bottom = f.gap))
            Text(
                when {
                    y.premium -> "Ouvre une playlist pour choisir un titre ou l'ajouter à la file."
                    y.account == Account.FREE -> "Avec un compte gratuit, Spotify choisit l'ordre des titres et limite le nombre de passages."
                    s.exitBlocked -> "Le choix se fait dans Spotify, fermé pendant la soirée. Lecture, pause et suivant restent possibles ici."
                    else -> "Choisis ta musique dans Spotify, puis reviens : Socle affiche le titre et le pilote."
                },
                color = c.dim, modifier = Modifier.padding(bottom = 14.dp),
            )
        }
        if (!s.exitBlocked) item { SpotifySearch(a) }
        if (y.account == Account.UNKNOWN) item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!s.exitBlocked) Cta("Ouvrir Spotify") { a.openSpotify() }
                if (!s.locked) {
                    Text(
                        "Pour voir tes playlists ici, Socle doit savoir si ton compte est gratuit ou Premium.", Type.small, c.dim,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    TextAction("Vérifier mon compte") { a.show(Screen.LINK) }
                }
            }
        } else if (y.shelves.isEmpty()) item {
            if (y.loading) Text("Spotify prépare ses propositions…", color = c.dim)
            else {
                Text("Spotify n'a rien proposé.", color = c.dim)
                TextAction("Réessayer") { a.reloadSpotify() }
            }
        }
        for (shelf in y.shelves) {
            item { Text(shelf.title, Type.bold, modifier = Modifier.padding(top = 10.dp, bottom = 12.dp), maxLines = 1) }
            items(shelf.items.chunked(columns)) { row ->
                Row(Modifier.padding(bottom = 16.dp), Arrangement.spacedBy(14.dp)) {
                    for (i in row) Card(i, !s.skipBlocked, Modifier.weight(1f)) { a.openItem(i) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** La recherche se fait dans Spotify, et le bouton le dit. */
@Composable
private fun SpotifySearch(a: SocleActions) {
    var query by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    fun go() { if (query.isNotBlank()) { focus.clearFocus(); a.searchSpotify(query) } }
    Row(Modifier.padding(bottom = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Search(query, { query = it }, Modifier.weight(1f), "Chercher dans Spotify") { go() }
        IconButton(Icons.forward, "Ouvrir la recherche dans Spotify", enabled = query.isNotBlank()) { go() }
    }
}

@Composable
private fun Card(i: Item, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = colors()
    Column(
        modifier.clickable(remember { MutableInteractionSource() }, null, enabled, role = Role.Button, onClick = onClick),
        Arrangement.spacedBy(2.dp),
    ) {
        Cover(i.asTrack(), false, Modifier.padding(bottom = 6.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(4.dp)))
        Text(i.title, Type.bold, maxLines = 2)
        if (i.subtitle.isNotEmpty()) Text(i.subtitle, Type.small, c.dim, maxLines = 1)
    }
}

/** Premium : les titres d'une playlist. */
@Composable
private fun Opened(s: SocleState, a: SocleActions, item: Item, padding: PaddingValues) {
    val c = colors()
    val y = s.spotify
    LazyColumn(contentPadding = padding) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(Icons.back, "Retour aux playlists", modifier = Modifier.offset((-12).dp)) { a.closeItem() }
                Text(item.title, Type.h2, maxLines = 1)
            }
            Cta("Tout lire", modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp)) { a.playOpened() }
            if (y.tracks.isEmpty()) Text(if (y.loading) "Chargement des titres…" else "Spotify n'a pas donné la liste des titres.", color = c.dim)
        }
        itemsIndexed(y.tracks) { i, t ->
            val on = t.uri.isNotEmpty() && t.uri == y.now?.track?.id
            Row(verticalAlignment = Alignment.CenterVertically) {
                TrackRow(
                    t.asTrack(), on,
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) c.soft else Color.Transparent)
                        .clickable(role = Role.Button) { a.playOpenedAt(i) },
                ) {}
                IconButton(Icons.plus, "Ajouter ${t.title} à la file de Spotify") { a.enqueueItem(t) }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}
