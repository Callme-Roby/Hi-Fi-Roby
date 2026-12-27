package app.socle.ui

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.socle.Screen
import app.socle.SocleActions
import app.socle.SocleState
import app.socle.spotify.Account
import app.socle.spotify.Link
import app.socle.spotify.SpotifyRemote
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/** Relier Spotify, en deux étapes : le piloter (tous les comptes), puis savoir quel compte c'est. */
@Composable
fun LinkScreen(s: SocleState, a: SocleActions) {
    val c = colors()
    val y = s.spotify
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(Icons.back, "Retour aux réglages", modifier = Modifier.offset((-12).dp)) { a.show(Screen.SETTINGS) }
        Text("Connexion à Spotify", Type.h2, maxLines = 1)
    }
    if (!y.installed) {
        Text("L'appli Spotify n'est pas installée sur ce téléphone. Installe-la et connecte-toi, puis reviens ici.", color = c.accent)
        return
    }

    Part("1. Piloter Spotify")
    if (y.access) Text("Autorisé. Socle affiche le titre en cours et commande lecture, pause et suivant.", color = c.accent)
    else {
        Text(
            "Marche avec tous les comptes. Android appelle cette autorisation « Accès aux notifications » : Socle s'en sert seulement " +
                "pour piloter Spotify, et demande à Android de ne lui transmettre aucune notification.",
            Type.small, c.dim,
        )
        Cta("Autoriser") { a.allowSpotifyControl() }
        Text("Si Android parle de « paramètre restreint », ouvre la fiche de Socle, puis le menu ⋮ et « Autoriser les paramètres restreints ». Reviens ensuite ici.", Type.small, c.dim)
        TextAction("Ouvrir la fiche de Socle") { a.openAppPage() }
    }

    Part("2. Détecter ton compte")
    Text(
        when (y.account) {
            Account.PREMIUM -> "Compte Premium. Tu peux choisir chaque titre."
            Account.FREE -> "Compte gratuit. Tu lances une playlist, Spotify choisit l'ordre. Si tu passes à Premium, Socle change d'interface tout seul."
            Account.UNKNOWN -> if (y.link == Link.ON) "Connecté. Spotify n'a pas encore dit quel compte c'est…" else "Compte non vérifié. Socle utilise l'interface simple."
        },
        Type.bold, if (y.account == Account.UNKNOWN) c.ink else c.accent,
    )
    y.problem?.let { Text(it, color = c.accent) }
    if (y.link == Link.ON) {
        TextAction("Oublier cette connexion") { a.disconnectSpotify() }
        return
    }
    Text(
        "Seule la connexion officielle dit si le compte est gratuit ou Premium. Elle demande un identifiant, à créer sur developer.spotify.com. " +
            "Depuis 2026, Spotify réserve cette création aux comptes Premium.",
        Type.small, c.dim,
    )
    val context = LocalContext.current
    val sign = remember { signature(context) }
    Text("À déclarer chez Spotify", Type.smallBold, modifier = Modifier.padding(top = 6.dp))
    ToCopy("Adresse de redirection", SpotifyRemote.REDIRECT, a)
    ToCopy("Nom Android", context.packageName, a)
    if (sign != null) {
        ToCopy("Empreinte SHA-1", sign.first, a)
        if (sign.second) Text(
            "Cette version est signée avec une clé temporaire : l'empreinte changera à la prochaine. Attends la clé définitive pour la déclarer.",
            Type.small, c.accent,
        )
    }

    var id by rememberSaveable { mutableStateOf(s.settings.spotifyClientId) }
    Text("Ton identifiant (Client ID)", Type.smallBold, modifier = Modifier.padding(top = 6.dp))
    BasicTextField(
        id, { id = it.trim().take(64) },
        Modifier.fillMaxWidth().background(c.soft, RoundedCornerShape(14.dp)).semantics { contentDescription = "Identifiant Spotify" },
        textStyle = Type.body, singleLine = true, cursorBrush = SolidColor(c.accent),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions { a.connectSpotify(id) },
    ) { field ->
        Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp), Alignment.CenterStart) {
            if (id.isEmpty()) Text("Colle-le ici", color = c.dim)
            field()
        }
    }
    Text("Il reste sur ton téléphone. Ne colle jamais ici le « Client secret » : Socle n'en a pas besoin.", Type.small, c.dim)
    Cta(if (y.link == Link.CONNECTING) "Connexion en cours…" else "Connecter") { if (y.link != Link.CONNECTING) a.connectSpotify(id) }
}

@Composable
private fun Part(text: String) = Text(text, Type.bold, modifier = Modifier.padding(top = 10.dp))

@Composable
private fun ToCopy(name: String, value: String, a: SocleActions) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
        Text(name, Type.small, colors().dim)
        Text(value, Type.small)
    }
    TextAction("Copier") { a.copy(name, value) }
}

/** Empreinte SHA-1 de la clé qui a signé cette version, et si c'est une clé temporaire. */
private fun signature(context: Context): Pair<String, Boolean>? = runCatching {
    val bytes = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        .signingInfo!!.apkContentsSigners.first().toByteArray()
    val sha = MessageDigest.getInstance("SHA-1").digest(bytes).joinToString(":") { "%02X".format(it) }
    val cert = CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(bytes)) as X509Certificate
    sha to ("Android Debug" in cert.subjectX500Principal.name)
}.getOrNull()
