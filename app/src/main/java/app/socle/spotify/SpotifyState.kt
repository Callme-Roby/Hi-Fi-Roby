package app.socle.spotify

import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.socle.data.Track

/** Ce que Spotify a répondu. Tant qu'il n'a rien dit, le compte reste « non vérifié » : on ne devine pas. */
enum class Account(val label: String) {
    UNKNOWN("Spotify, compte non vérifié"), FREE("Spotify gratuit"), PREMIUM("Spotify Premium")
}

enum class Link { OFF, CONNECTING, ON }

/** Ce que la source permet en ce moment. Spotify le précise titre par titre. */
data class Can(
    val next: Boolean = false, val previous: Boolean = false, val seek: Boolean = false,
    val shuffle: Boolean = false, val repeat: Boolean = false,
) {
    companion object { val ALL = Can(true, true, true, true, true) }
}

/** Ce que Spotify joue. La position est celle de l'instant [at], on la prolonge ensuite. */
data class Now(
    val track: Track, val playing: Boolean, val positionMs: Long, val can: Can,
    val shuffle: Boolean = false, val repeatOne: Boolean = false,
    val at: Long = SystemClock.elapsedRealtime(), val speed: Float = 1f,
) {
    fun position(now: Long = SystemClock.elapsedRealtime()): Long {
        val p = if (playing) positionMs + ((now - at) * speed).toLong() else positionMs
        return p.coerceAtLeast(0).let { if (track.durationMs > 0) it.coerceAtMost(track.durationMs) else it }
    }
}

/** Une playlist, un album ou un titre proposé par Spotify. */
data class Item(
    val id: String, val uri: String, val title: String, val subtitle: String,
    val image: String?, val playable: Boolean, val folder: Boolean,
) {
    fun asTrack() = Track(uri.ifEmpty { id }, title, subtitle, cover = image ?: "spotify:sans-image")
}

data class Shelf(val title: String, val items: List<Item>)

@Stable
class SpotifyState {
    var installed by mutableStateOf(false)
    /** Accès aux notifications : c'est lui qui permet de piloter Spotify sans compte développeur. */
    var access by mutableStateOf(false)
    /** Spotify annonce son titre de lui-même : pas besoin d'autorisation. */
    var heard by mutableStateOf(false)
    var link by mutableStateOf(Link.OFF)
    var account by mutableStateOf(Account.UNKNOWN)
    /** Dernier refus de Spotify, en clair. */
    var problem by mutableStateOf<String?>(null)
    var now by mutableStateOf<Now?>(null)

    var shelves by mutableStateOf<List<Shelf>>(emptyList())
    var loading by mutableStateOf(false)
    /** Playlist ouverte, avec ses titres. Seulement en Premium. */
    var opened by mutableStateOf<Item?>(null)
    var tracks by mutableStateOf<List<Item>>(emptyList())

    /** Un moyen de piloter Spotify fonctionne. */
    val reachable get() = access || heard || link == Link.ON
    val premium get() = account == Account.PREMIUM
}
