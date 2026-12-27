package app.socle

import android.net.Uri
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.socle.audio.Output
import app.socle.audio.SoundSettings
import app.socle.data.Playlist
import app.socle.data.Playlists
import app.socle.data.Settings
import app.socle.data.Track

enum class Screen { PLAY, SOUND, QUEUE, PARTY, SETTINGS, SPOTIFY }

/** Étapes de l'écran de code. */
enum class PinMode(val title: String) {
    NEW("Choisis un code"), CONFIRM("Répète le code"), OUT("Code de l'hôte")
}

/** Tout ce que l'interface affiche. Elle ne fait que lire cet état et appeler [SocleActions]. */
@Stable
class SocleState {
    var settings by mutableStateOf(Settings())
    var screen by mutableStateOf(Screen.PLAY)
    var visual by mutableStateOf(false)

    var queue by mutableStateOf<List<Track>>(emptyList())
    var index by mutableIntStateOf(0)
    var playing by mutableStateOf(false)
    var positionMs by mutableLongStateOf(0)
    var durationMs by mutableLongStateOf(0)
    val track: Track? by derivedStateOf { queue.getOrNull(index) }

    var library by mutableStateOf<List<Track>>(emptyList())
    var allowed by mutableStateOf(false)
    var scanning by mutableStateOf(false)
    val playlists: List<Playlist> by derivedStateOf { Playlists.from(library, settings.added) }

    var volume by mutableIntStateOf(0)
    var output by mutableStateOf(Output("Téléphone", false))

    var locked by mutableStateOf(false)
    var pinned by mutableStateOf(false)
    /** La garde est activée dans les réglages d'accessibilité. */
    var guarded by mutableStateOf(false)
    var hasCode by mutableStateOf(false)
    var mayBlockNotifications by mutableStateOf(false)
    var pinMode by mutableStateOf<PinMode?>(null)
    var pinTyped by mutableStateOf("")
    var pinMessage by mutableStateOf("")
    /** Change à chaque erreur, pour faire trembler l'écran de code. */
    var pinShake by mutableIntStateOf(0)

    var canUndo by mutableStateOf(false)
    var toast by mutableStateOf<String?>(null)
    var toastKey by mutableFloatStateOf(0f)

    val sound: SoundSettings get() = settings.run { SoundSettings(eqOn, eq, bassOn, bass) }
    val clip: String? get() = track?.let { settings.clips[it.id] }

    /** Pendant la soirée, l'hôte peut réserver le choix des morceaux. */
    val skipBlocked get() = locked && !settings.guests.skip
}

/** Ce que l'interface peut demander. Les corps vides servent aux captures de test. */
interface SocleActions {
    fun show(screen: Screen) {}
    fun visual(on: Boolean) {}
    fun say(message: String) {}

    fun playPause() {}
    fun next() {}
    fun previous() {}
    fun seek(ms: Long) {}
    fun shuffle() {}
    fun repeat() {}
    fun volume(percent: Int) {}

    fun jump(index: Int) {}
    fun playNow(track: Track) {}
    fun enqueue(track: Track) {}
    fun open(playlist: Playlist) {}
    fun askPermission() {}
    fun addFiles() {}
    fun toggleClip() {}
    fun clipFailed() {}

    fun eqOn() {}
    fun eqTab(genres: Boolean) {}
    fun eqFine(fine: Boolean) {}
    fun preset(name: String) {}
    fun autoGenre() {}
    /** À appeler avant un geste, pour pouvoir l'annuler. */
    fun markEq() {}
    fun setBands(bands: List<Int>, value: Float) {}
    fun undo() {}
    fun saveProfile(name: String): Boolean = true
    fun deleteProfile() {}
    fun bassOn() {}
    fun bass(value: Int) {}

    fun guests(change: (app.socle.data.Guests) -> app.socle.data.Guests) {}
    fun allowNotificationBlock() {}
    fun maxVolume(percent: Int) {}
    fun lock() {}
    fun changeCode() {}
    fun key(k: String) {}
    fun openSecuritySettings() {}
    fun openGuardSettings() {}
    fun openAppPage() {}
    fun openWindowPermission() {}

    fun color(hex: String) {}
    fun theme(name: String) {}

    fun openSpotify() {}
    fun openSystemEqualizer() {}
    fun copyReport() {}
}

/** Fichiers que l'activité demande au téléphone. */
interface Pickers {
    fun audio()
    fun video()
    fun permission()
}

internal fun Uri.isUsable() = scheme == "content"
