package app.socle.ui

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.socle.BuildConfig
import app.socle.R
import app.socle.Screen
import app.socle.SocleActions
import app.socle.SocleState
import app.socle.data.Source

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(s: SocleState, a: SocleActions) {
    val c = colors()
    val set = s.settings
    var free by rememberSaveable { mutableStateOf(false) }
    Text("Réglages", Type.h2)

    GroupTitle("Couleur", Modifier.padding(top = 4.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val own = set.theme.isEmpty() && Accents.none { it.second == set.color }
        for ((name, h) in Accents) {
            Swatch(name, set.theme.isEmpty() && h == set.color, Modifier.background(hex(h), CircleShape)) { free = false; a.color(h) }
        }
        val wheel = remember { Brush.sweepGradient(listOf("#ff7a5c", "#f0d23c", "#7fd67a", "#4fd1c5", "#6fb4ff", "#b79bff", "#ff7eb0", "#ff7a5c").map(::hex)) }
        Swatch("Autre couleur", own, Modifier.background(wheel, CircleShape)) { free = !free }
    }
    if (free) FreeColor(set.color) { a.color(it) }

    GroupTitle("Thèmes", Modifier.padding(top = 14.dp))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (row in Themes.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (t in row) {
                val on = t.name == set.theme
                val shape = RoundedCornerShape(14.dp)
                Box(Modifier.weight(1f)) {
                    Row(
                        Modifier.fillMaxWidth().height(52.dp).clip(shape).background(Brush.horizontalGradient(listOf(t.top, t.bg)))
                            .border(1.dp, Color(0x22FFFFFF), shape).selectable(on, role = Role.RadioButton) { free = false; a.theme(t.name) }
                            .padding(horizontal = 14.dp),
                        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
                    ) {
                        Image(painterResource(t.logo), null, Modifier.size(28.dp))
                        Text(t.name, Type.of(15, 700), maxLines = 1)
                    }
                    if (on) Box(Modifier.matchParentSize().border(3.dp, c.ink, shape))
                }
            }
        }
    }

    Column {
        GroupTitle("Application de musique", Modifier.padding(top = 14.dp))
        SourceRow("Téléphone", "Tes propres fichiers, avec tous les réglages", null, !s.onSpotify) { a.source(Source.PHONE) }
        SourceRow(
            "Spotify", if (!s.spotify.installed) "L'appli Spotify n'est pas installée" else if (s.onSpotify) s.spotify.account.label else "Socle pilote l'appli Spotify, compte gratuit ou Premium",
            R.drawable.logo_spotify, s.onSpotify,
        ) { a.source(Source.SPOTIFY); a.show(Screen.LINK) }
        if (s.onSpotify) SettingRow(
            "Connexion à Spotify", "Accès, type de compte, identifiant",
            modifier = Modifier.clickable(role = Role.Button) { a.show(Screen.LINK) },
        ) { Icon(Icons.forward, c.dim) }
        for ((n, l) in listOf("Deezer" to R.drawable.logo_deezer, "SoundCloud" to R.drawable.logo_soundcloud, "YouTube Music" to R.drawable.logo_youtube)) {
            SourceRow(n, "Pas encore branché", l, false, null)
        }
    }

    Column {
        GroupTitle("Essais", Modifier.padding(top = 14.dp))
        SettingRow(
            "Test Spotify", "Voir si l'égaliseur de Socle peut agir sur Spotify", line = false,
            modifier = Modifier.clickable(role = Role.Button) { a.show(Screen.SPOTIFY) },
        ) { Icon(Icons.forward, c.dim) }
    }
    Text("Socle ${BuildConfig.VERSION_NAME}", Type.small, c.dim)
}

@Composable
private fun Swatch(name: String, on: Boolean, fill: Modifier, onClick: () -> Unit) {
    Box(Modifier.size(44.dp), Alignment.Center) {
        if (on) Box(Modifier.requiredSize(56.dp).border(3.dp, colors().ink, CircleShape))
        Box(Modifier.size(44.dp).clip(CircleShape).then(fill).selectable(on, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = name })
    }
}

@Composable
private fun SourceRow(name: String, detail: String, logo: Int?, on: Boolean, choose: (() -> Unit)?) {
    val c = colors()
    val pick = if (choose == null) Modifier else Modifier.selectable(on, role = Role.RadioButton, onClick = choose)
    SettingRow(name, detail, modifier = pick, enabled = choose != null) {
        if (logo != null) Image(painterResource(logo), null, Modifier.size(28.dp))
        Box(Modifier.size(24.dp).border(if (on) 7.dp else 2.dp, if (on) c.accent else c.dim, CircleShape))
    }
}

/** Couleur libre : teinte, intensité, clarté. */
@Composable
private fun FreeColor(current: String, onChange: (String) -> Unit) {
    val start = remember { FloatArray(3).also { AndroidColor.colorToHSV(AndroidColor.parseColor(current), it) } }
    var h by remember { mutableStateOf(start[0]) }
    var v by remember { mutableStateOf(start[1]) }
    var l by remember { mutableStateOf(start[2]) }
    fun send() = onChange(Color(AndroidColor.HSVToColor(floatArrayOf(h, v, l))).toHex())
    Column {
        for ((name, value, range) in listOf(
            Triple("Teinte", h, 0f..359f), Triple("Intensité", v, 0f..1f), Triple("Clarté", l, 0f..1f),
        )) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Text(name, Type.small, modifier = Modifier.weight(.28f))
            Slider(value, range, name, Modifier.weight(1f)) {
                when (name) { "Teinte" -> h = it; "Intensité" -> v = it; else -> l = it }
                send()
            }
        }
    }
}
