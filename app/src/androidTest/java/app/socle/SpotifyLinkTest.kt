package app.socle

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.socle.spotify.Can
import app.socle.spotify.Link
import app.socle.spotify.SpotifyControl
import app.socle.spotify.SpotifyState
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Spotify n'est pas installable sur l'Android émulé : un faux lecteur tient sa place.
 * L'essai prouve que Socle lit et commande le lecteur d'Android, pas que Spotify répond.
 */
@RunWith(AndroidJUnit4::class)
class SpotifyLinkTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val tools = InstrumentationRegistry.getInstrumentation()
    private val got = CopyOnWriteArrayList<String>()

    private fun wait(what: String, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (true) {
            var good = false
            tools.runOnMainSync { good = ok() }
            if (good) return
            if (System.currentTimeMillis() > end) throw AssertionError("Pas obtenu : $what")
            Thread.sleep(50)
        }
    }

    private fun playback(state: Int, actions: Long) = PlaybackState.Builder().setState(state, 4_000, 1f).setActions(actions).build()

    @Test fun piloterUnAutreLecteur() {
        val s = SpotifyState()
        lateinit var c: SpotifyControl
        lateinit var player: MediaSession
        tools.runOnMainSync {
            player = MediaSession(context, "faux lecteur").apply {
                setCallback(object : MediaSession.Callback() {
                    override fun onPlay() { got += "lecture" }
                    override fun onPause() { got += "pause" }
                    override fun onSkipToNext() { got += "suivant" }
                    override fun onSeekTo(pos: Long) { got += "position $pos" }
                })
                setMetadata(
                    MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "Titre").putString(MediaMetadata.METADATA_KEY_ARTIST, "Artiste")
                        .putLong(MediaMetadata.METADATA_KEY_DURATION, 60_000)
                        .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }).build()
                )
                setPlaybackState(playback(PlaybackState.STATE_PLAYING, PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SEEK_TO))
                isActive = true
            }
            c = SpotifyControl(context, s, MainScope(), {}, {}, target = context.packageName)
        }
        try {
            wait("l'accès accordé") { c.start(""); s.access }
            wait("le titre") { s.now?.track?.title == "Titre" }
            assertEquals("Artiste", s.now!!.track.artist)
            assertEquals(Can(next = true, seek = true), s.now!!.can)
            assertEquals(Link.OFF, s.link)
            val cover = runBlocking { c.image(s.now!!.track.image, true) }
            assertNotNull("la pochette", cover)

            tools.runOnMainSync { c.playPause() }; wait("la pause") { "pause" in got }
            tools.runOnMainSync { c.next() }; wait("suivant") { "suivant" in got }
            tools.runOnMainSync { c.seek(30_000) }; wait("la position") { "position 30000" in got }
            tools.runOnMainSync { player.setPlaybackState(playback(PlaybackState.STATE_PAUSED, 0)) }
            wait("les limites suivies en direct") { s.now?.playing == false && s.now?.can == Can() }
            tools.runOnMainSync { c.playPause() }; wait("la reprise") { "lecture" in got }

            tools.runOnMainSync { player.release() }
            wait("plus rien en lecture") { s.now == null }
        } finally {
            tools.runOnMainSync { c.stop(); player.release() }
        }
    }
}
