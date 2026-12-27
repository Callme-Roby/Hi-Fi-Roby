package app.socle.spotify

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import app.socle.data.Track

/**
 * Android ne laisse voir le lecteur d'une autre appli qu'à un service ayant l'accès aux notifications.
 * Celui-ci est vide, et le manifeste demande à Android de ne lui transmettre aucune notification.
 */
class SpotifyListener : NotificationListenerService()

/**
 * Pilote Spotify comme le ferait une montre : titre, pochette, pause, suivant.
 * Marche avec tous les comptes, sans clé. Android ne dit pas si le compte est gratuit ou Premium.
 */
class SpotifySession(private val context: Context, private val target: String, private val onChange: () -> Unit) {
    private val manager = context.getSystemService(MediaSessionManager::class.java)
    private val listener = ComponentName(context, SpotifyListener::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var controller: MediaController? = null
    private var watching = false

    var now: Now? = null
        private set
    /** Pochette en cours et son adresse, celle de [Track.cover]. */
    var cover: Pair<String, Bitmap>? = null
        private set

    fun allowed() = context.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(listener)

    private val sessions = MediaSessionManager.OnActiveSessionsChangedListener { choose(it.orEmpty()) }
    private val playback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = read()
        override fun onMetadataChanged(metadata: MediaMetadata?) = read()
        override fun onSessionDestroyed() = choose(emptyList())
    }

    /** Sans effet si l'accès manque : à rappeler à chaque retour dans Socle. */
    fun start() {
        if (!allowed()) return stop()
        try {
            if (!watching) manager.addOnActiveSessionsChangedListener(sessions, listener, main)
            watching = true
            choose(manager.getActiveSessions(listener))
        } catch (_: SecurityException) {
            stop()
        }
    }

    fun stop() {
        if (watching) manager.removeOnActiveSessionsChangedListener(sessions)
        watching = false
        choose(emptyList())
    }

    private fun choose(all: List<MediaController>) {
        val c = all.firstOrNull { it.packageName == target }
        if (c == null || c.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(playback)
            controller = c
            c?.registerCallback(playback, main)
        }
        read()
    }

    private fun read() {
        val m = controller?.metadata
        cover = m?.let(::coverOf)
        now = now(m, controller?.playbackState, cover?.first)
        onChange()
    }

    fun play() { controller?.transportControls?.play() }
    fun pause() { controller?.transportControls?.pause() }
    fun next() { controller?.transportControls?.skipToNext() }
    fun previous() { controller?.transportControls?.skipToPrevious() }
    fun seek(ms: Long) { controller?.transportControls?.seekTo(ms) }

    companion object {
        private fun id(m: MediaMetadata) = "spotify:" + listOf(
            MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM,
        ).joinToString("|") { m.getString(it).orEmpty() }

        private fun coverOf(m: MediaMetadata): Pair<String, Bitmap>? {
            val b = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON) ?: return null
            // La taille compte : une petite image arrive parfois avant la grande.
            return "${id(m)}|${b.width}" to b
        }

        internal fun now(m: MediaMetadata?, p: PlaybackState?, cover: String?): Now? {
            if (m == null || p == null) return null
            val title = listOf(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                .firstNotNullOfOrNull { k -> m.getString(k)?.takeIf { it.isNotBlank() } } ?: return null
            val artist = m.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: m.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            fun may(action: Long) = p.actions and action != 0L
            return Now(
                Track(id(m), title, artist.orEmpty(), m.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0), cover = cover ?: "spotify:sans-image"),
                playing = p.state == PlaybackState.STATE_PLAYING || p.state == PlaybackState.STATE_BUFFERING,
                positionMs = p.position.coerceAtLeast(0),
                can = Can(may(PlaybackState.ACTION_SKIP_TO_NEXT), may(PlaybackState.ACTION_SKIP_TO_PREVIOUS), may(PlaybackState.ACTION_SEEK_TO)),
                at = p.lastPositionUpdateTime.takeIf { it > 0 } ?: android.os.SystemClock.elapsedRealtime(),
                speed = if (p.state == PlaybackState.STATE_BUFFERING) 0f else p.playbackSpeed.takeIf { it > 0 } ?: 1f,
            )
        }
    }
}
