package app.socle.ui

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.socle.PinMode
import app.socle.SocleActions
import app.socle.SocleState
import kotlin.math.roundToInt

@Composable
fun PartyScreen(s: SocleState, a: SocleActions) {
    val c = colors()
    val g = s.settings.guests
    Text("Mode soirée", Type.h2)
    Text("Tu prêtes le téléphone, pas le reste. Ton code met fin à la soirée.", color = c.dim)
    Column {
        GroupTitle("Les invités peuvent", Modifier.padding(top = 4.dp))
        SettingRow("Changer de morceau") {
            Toggle(g.skip, "Les invités peuvent changer de morceau") { a.guests { it.copy(skip = !it.skip) } }
        }
        SettingRow("Toucher à l'égaliseur") {
            Toggle(g.eq, "Les invités peuvent toucher à l'égaliseur") { a.guests { it.copy(eq = !it.eq) } }
        }
        SettingRow("Sortir de l'application", when {
            g.exit -> "Le reste du téléphone est accessible"
            s.guarded -> "Bloqué dès que tu verrouilles"
            else -> "Blocage simple, à renforcer plus bas"
        }) {
            Toggle(g.exit, "Les invités peuvent sortir de l'application") { a.guests { it.copy(exit = !it.exit) } }
        }
        GroupTitle("Pendant la soirée", Modifier.padding(top = 16.dp))
        SettingRow("Bloquer les notifications", if (g.dnd && !s.mayBlockNotifications) "Autorisation à donner dans Android" else null) {
            if (g.dnd && !s.mayBlockNotifications) TextAction("Autoriser") { a.allowNotificationBlock() }
            Toggle(g.dnd, "Bloquer les notifications") { a.guests { it.copy(dnd = !it.dnd) } }
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Text("Volume maximal")
            Slider(
                s.settings.maxVolume.toFloat(), 20f..100f, "Volume maximal", Modifier.weight(1f),
                description = "${s.settings.maxVolume} %", step = 5f,
            ) { a.maxVolume(it.roundToInt()) }
            Text("${s.settings.maxVolume} %", maxLines = 1)
        }
    }
    Cta("Verrouiller", Icons.lock) { a.lock() }
    if (s.hasCode) TextAction("Changer le code") { a.changeCode() }
    if (!g.exit) GuardHelp(s, a)
}

/** L'épinglage d'Android laisse un geste de sortie. La garde le compense, mais seul l'hôte peut l'activer. */
@Composable
private fun GuardHelp(s: SocleState, a: SocleActions) {
    val c = colors()
    val xiaomi = Build.MANUFACTURER.equals("Xiaomi", true)
    Column {
        GroupTitle("Blocage renforcé", Modifier.padding(top = 8.dp, bottom = 4.dp))
        Text(
            if (s.guarded) "Activé. Pendant la soirée, si quelqu'un ouvre les notifications, les réglages rapides ou une autre appli, Socle revient aussitôt. " +
                "Les appels restent utilisables. Éteindre ou redémarrer le téléphone reste possible."
            else "À activer une seule fois. Socle referme alors les notifications et les réglages rapides, et revient si quelqu'un ouvre une autre appli. " +
                "Il ne lit rien de ce qui est à l'écran.",
            Type.small, c.dim,
        )
        if (s.guarded) TextAction("Voir le réglage") { a.openGuardSettings() }
        else {
            Step("1. Dans Accessibilité, cherche les applis téléchargées, touche « Socle, garde de la soirée » et active-la.")
            TextAction("Ouvrir l'accessibilité") { a.openGuardSettings() }
            Step("2. Si Android parle de « paramètre restreint », ouvre la fiche de Socle, puis le menu ⋮ et « Autoriser les paramètres restreints ». Reprends ensuite l'étape 1.")
            TextAction("Ouvrir la fiche de Socle") { a.openAppPage() }
        }
        if (xiaomi) {
            Step((if (s.guarded) "" else "3. ") + "Sur Xiaomi, autorise aussi « Ouvrir de nouvelles fenêtres en arrière-plan », pour que Socle puisse revenir tout seul.")
            TextAction("Ouvrir les autorisations") { a.openWindowPermission() }
        }
    }
}

@Composable
private fun Step(text: String) = Text(text, Type.small, colors().ink, modifier = Modifier.padding(top = 8.dp))

@Composable
fun PinScreen(s: SocleState, a: SocleActions, compact: Boolean) {
    val c = colors()
    val mode = s.pinMode ?: return
    val shake = remember { Animatable(0f) }
    LaunchedEffect(s.pinShake) {
        if (s.pinShake > 0) shake.animateTo(0f, keyframes { durationMillis = 350; -9f at 88; 9f at 175; -9f at 262 })
    }
    Box(
        // Bloque les touches vers l'écran du dessous.
        Modifier.fillMaxSize().background(c.bg).clickable(remember { MutableInteractionSource() }, null) {}
            .windowInsetsPadding(WindowInsets.safeDrawing),
        Alignment.Center,
    ) {
        val head = @Composable {
            Column(Modifier.widthIn(max = 300.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(mode.title, Type.h2)
                Row(
                    Modifier.offset(shake.value.dp).padding(top = 18.dp, bottom = 10.dp)
                        .semantics { contentDescription = "${s.pinTyped.length} chiffres sur 4" },
                    Arrangement.spacedBy(18.dp),
                ) {
                    repeat(4) {
                        val on = it < s.pinTyped.length
                        Box(Modifier.size(18.dp).background(if (on) c.accent else Color.Transparent, CircleShape).border(2.dp, if (on) c.accent else c.ink, CircleShape))
                    }
                }
                Text(
                    s.pinMessage, color = c.dim, align = TextAlign.Center,
                    modifier = Modifier.heightIn(min = 24.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
                if (mode == PinMode.OUT && !s.settings.guests.exit && !s.pinned && !s.guarded) Text(
                    "Attention : l'épinglage d'Android n'est pas actif, on peut sortir de Socle.",
                    Type.small, c.accent, align = TextAlign.Center, modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        val pad = @Composable { Pad(compact) { a.key(it) } }
        if (compact) Row(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(40.dp), Alignment.CenterVertically) { head(); pad() }
        else Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally) { head(); pad() }
    }
}

@Composable
private fun Pad(compact: Boolean, onKey: (String) -> Unit) {
    val c = colors()
    val h = (LocalConfiguration.current.screenHeightDp / 10).coerceIn(52, 76).dp
    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)) {
        for (row in listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "Annuler", "0", "Effacer").chunked(3)) {
            Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 18.dp)) {
                for (k in row) {
                    val digit = k.length == 1
                    Box(
                        Modifier.width(76.dp).height(h).clip(CircleShape).background(if (digit) c.soft else Color.Transparent)
                            .clickable(role = Role.Button) { onKey(k) },
                        Alignment.Center,
                    ) { Text(k, if (digit) Type.of(28, 700) else Type.of(15, 700), maxLines = 1) }
                }
            }
        }
    }
}
