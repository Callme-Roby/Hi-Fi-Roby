package app.socle.spotify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import app.socle.data.Track

/**
 * Sans aucune autorisation : Spotify annonce son titre aux autres applis si son réglage « Device Broadcast Status »
 * est activé, et Socle lui répond avec les touches d'un casque. Pas de pochette, ni de déplacement dans le titre.
 */
class SpotifyBroadcast(private val context: Context, private val onChange: () -> Unit) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private var listening = false
    var now: Now? = null
        private set

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            now = next(now, i, audio.isMusicActive)
            onChange()
        }
    }

    fun start() {
        if (listening) return
        listening = true
        val f = IntentFilter().apply { addAction(METADATA); addAction(PLAYBACK) }
        // Ouvert aux autres applis : c'est Spotify qui envoie. On n'en tire que du texte à afficher.
        ContextCompat.registerReceiver(context, receiver, f, ContextCompat.RECEIVER_EXPORTED)
    }

    fun stop() {
        if (listening) context.unregisterReceiver(receiver)
        listening = false
        now = null
    }

    val sounding get() = audio.isMusicActive

    fun play() = press(KeyEvent.KEYCODE_MEDIA_PLAY)
    fun pause() = press(KeyEvent.KEYCODE_MEDIA_PAUSE)
    fun next() = press(KeyEvent.KEYCODE_MEDIA_NEXT)
    fun previous() = press(KeyEvent.KEYCODE_MEDIA_PREVIOUS)

    /** Android transmet la touche à la dernière appli qui a joué du son. */
    private fun press(key: Int) {
        for (a in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) audio.dispatchMediaKeyEvent(KeyEvent(a, key))
    }

    companion object {
        const val METADATA = "com.spotify.music.metadatachanged"
        const val PLAYBACK = "com.spotify.music.playbackstatechanged"

        private fun Intent.text(key: String) = getStringExtra(key)?.trim()?.take(300)?.takeIf { it.isNotEmpty() }

        internal fun next(before: Now?, i: Intent, sounding: Boolean): Now? {
            val id = i.text("id")
            val same = before != null && (id == null || id == before.track.id)
            val title = i.text("track")
            val track = when {
                title != null -> {
                    // La documentation dit secondes, Spotify envoie des millisecondes : on accepte les deux.
                    val length = i.getIntExtra("length", 0).coerceAtLeast(0).toLong().let { if (it in 1..7200) it * 1000 else it }
                    Track(id ?: "spotify:$title", title, i.text("artist").orEmpty(), length, album = i.text("album"), cover = "spotify:sans-image")
                }
                same -> before!!.track
                else -> return null
            }
            val age = (System.currentTimeMillis() - i.getLongExtra("timeSent", 0)).takeIf { it in 0..86_400_000 } ?: 0
            var playing = i.getBooleanExtra("playing", if (same) before!!.playing else sounding)
            // Une vieille annonce peut dire « en lecture » alors que tout est silencieux.
            if (age > 10_000 && !sounding) playing = false
            return Now(
                track, playing,
                positionMs = if (i.hasExtra("playbackPosition")) i.getIntExtra("playbackPosition", 0).toLong() else if (same) before!!.position() else 0,
                can = Can(next = true, previous = true),
                at = SystemClock.elapsedRealtime() - if (i.hasExtra("playbackPosition")) age else 0,
            )
        }
    }
}
