package app.socle.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.socle.Screen
import app.socle.SocleActions
import app.socle.SocleState
import app.socle.audio.SoundSettings
import app.socle.audio.SpotifyProbe

/** Preuve technique : tout ce qui s'affiche ici vient du téléphone, rien n'est supposé. */
@Composable
fun SpotifyScreen(s: SocleState, a: SocleActions, probe: SpotifyProbe) {
    val c = colors()
    val installed = probe.installed()
    val session = probe.spotifySession
    var classic by rememberSaveable { mutableStateOf(false) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(Icons.back, "Retour aux réglages", modifier = Modifier.offset((-12).dp)) { a.show(Screen.SETTINGS) }
        Text("Test Spotify", Type.h2)
    }
    Text("Le but : savoir si l'égaliseur de Socle peut agir sur le son de Spotify, sur ton téléphone.", color = c.dim)

    Step("1. Lance un morceau")
    if (installed) {
        Text("Ouvre Spotify, lance un morceau, puis reviens ici sans fermer Socle. Si Spotify jouait déjà, ferme-le complètement et relance-le.", Type.small, c.dim)
        Cta("Ouvrir Spotify") { a.openSpotify() }
    } else Text("Spotify n'est pas installé sur ce téléphone.", color = c.accent)

    Step("2. Session audio")
    Text(
        if (session != null) "Détectée : session n° $session" else "Aucune session Spotify détectée pour l'instant",
        Type.bold, if (session != null) c.accent else c.ink,
    )
    probe.events.take(4).forEach {
        Text("${it.time}  ${it.app}, ${if (it.open) "ouverture" else "fermeture"} de la session ${it.session}", Type.small, c.dim)
    }

    Step("3. Essaie l'égaliseur")
    Text("« Couper les basses » est exagéré exprès : si l'effet marche, tu l'entends tout de suite.", Type.small, c.dim)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Segments(listOf("Méthode A", "Méthode B"), if (classic) 1 else 0, c.soft) { classic = it == 1 }
        if (probe.active != null) TextAction("Retirer l'effet") { probe.remove() }
    }
    fun attempt(target: Int?, sound: SoundSettings, label: String) {
        if (target == null) a.say("Il faut d'abord une session Spotify détectée") else probe.apply(target, sound, label, classic)
    }
    Cta("Couper les basses") { attempt(session, SpotifyProbe.OBVIOUS, "Basses coupées") }
    Cta("Appliquer mon réglage") { attempt(session, s.sound, "Ton réglage") }
    val error = probe.error
    Text(
        when {
            error != null -> "Échec : $error"
            probe.active != null -> "Android dit que l'effet est actif : ${probe.active}. Est-ce que tu l'entends ?"
            else -> "Aucun effet en place"
        },
        Type.bold, if (error != null || probe.active != null) c.accent else c.dim,
    )

    Step("Si rien n'est détecté")
    Text("Cet essai vise tout le son du téléphone. Android le déconseille et tous les modèles ne l'acceptent pas.", Type.small, c.dim)
    Column {
        TextAction("Couper les basses sur tout le téléphone") { attempt(0, SpotifyProbe.OBVIOUS, "Basses coupées") }
        TextAction("Ouvrir l'égaliseur du téléphone") { a.openSystemEqualizer() }
    }

    Step("Résultat")
    Text("Copie le rapport et colle-le dans ta réponse, avec ce que tu as entendu.", Type.small, c.dim)
    Cta("Copier le rapport") { a.copyReport() }
    Text("L'effet disparaît si Socle est fermé. C'est un essai, pas encore la vraie connexion à Spotify.", Type.small, c.dim)
}

@Composable
private fun Step(text: String) = Text(text, Type.bold, modifier = Modifier.padding(top = 10.dp))
