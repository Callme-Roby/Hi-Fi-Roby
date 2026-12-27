package app.socle

import android.app.Application
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.PlaybackState
import androidx.test.core.app.ApplicationProvider
import app.socle.spotify.Account
import app.socle.spotify.Can
import app.socle.spotify.Item
import app.socle.spotify.Link
import app.socle.spotify.SpotifyBroadcast
import app.socle.spotify.SpotifyControl
import app.socle.spotify.SpotifyRemote
import app.socle.spotify.SpotifySession
import app.socle.spotify.SpotifyState
import com.spotify.android.appremote.api.error.AuthenticationFailedException
import com.spotify.android.appremote.api.error.CouldNotFindSpotifyApp
import com.spotify.protocol.mappers.gson.GsonMapper
import com.spotify.protocol.types.Capabilities
import com.spotify.protocol.types.PlayerState
import kotlinx.coroutines.MainScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SpotifyTest {
    private val json = GsonMapper.create()
    private fun read(text: String) = json.toJsonArray("[$text]").getObjectAt(0)
    private val said = mutableListOf<String>()
    private val state = SpotifyState()
    private fun control() = SpotifyControl(ApplicationProvider.getApplicationContext(), state, MainScope(), { said += it }, {})

    /** Les messages tels que Spotify les envoie, lus par son propre kit. */
    @Test fun `le type de compte vient de Spotify`() {
        assertTrue(read("""{"can_play_on_demand":true}""").getAs(Capabilities::class.java).canPlayOnDemand)
        assertFalse(read("""{"can_play_on_demand":false}""").getAs(Capabilities::class.java).canPlayOnDemand)
    }

    @Test fun `le titre en cours et ses limites`() {
        val p = read(
            """{"track":{"artist":{"name":"A","uri":"a"},"artists":[{"name":"A","uri":"a"},{"name":"B","uri":"b"}],"album":{"name":"Al","uri":"al"},
            "duration_ms":200000,"name":"Titre","uri":"spotify:track:1","image_id":"spotify:image:x","is_episode":false,"is_podcast":false},
            "is_paused":false,"playback_speed":1.0,"playback_position":5000,"playback_options":{"shuffle":true,"repeat":1},
            "playback_restrictions":{"can_skip_next":true,"can_skip_prev":false,"can_repeat_track":false,"can_repeat_context":false,"can_toggle_shuffle":false,"can_seek":false}}"""
        ).getAs(PlayerState::class.java)
        val n = SpotifyRemote.now(p)!!
        assertEquals("Titre", n.track.title); assertEquals("A, B", n.track.artist); assertEquals(200_000, n.track.durationMs)
        assertEquals("spotify:image:x", n.track.image)
        assertEquals(Can(next = true), n.can)
        assertTrue(n.shuffle && n.repeatOne && n.playing)
        assertEquals(7_000, n.position(n.at + 2000))
        assertEquals("pas au-delà de la fin", 200_000, n.position(n.at + 900_000))
    }

    @Test fun `le compte change pendant l'ecoute`() {
        val c = control()
        c.connected(); assertEquals(Account.UNKNOWN, state.account)
        c.account(Account.FREE); assertFalse(state.premium)
        c.account(Account.PREMIUM); assertTrue(state.premium)
        c.open(Item("1", "u", "Playlist", "", null, true, true)); assertEquals("Playlist", state.opened?.title)
        c.account(Account.FREE); assertNull("les titres se referment sans Premium", state.opened)
        assertEquals(listOf("Compte Spotify gratuit détecté", "Compte Spotify Premium détecté", "Compte Spotify gratuit détecté"), said)
        c.disconnected("coupé"); assertEquals(Account.UNKNOWN, state.account); assertEquals(Link.OFF, state.link); assertEquals("coupé", state.problem)
    }

    @Test fun `le lecteur vu par Android`() {
        val m = MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "T").putString(MediaMetadata.METADATA_KEY_ARTIST, "A")
            .putLong(MediaMetadata.METADATA_KEY_DURATION, 100_000).build()
        val p = PlaybackState.Builder().setState(PlaybackState.STATE_PAUSED, 9_000, 0f)
            .setActions(PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_PLAY_PAUSE).build()
        val n = SpotifySession.now(m, p, null)!!
        assertEquals("T" to "A", n.track.title to n.track.artist)
        assertEquals(Can(next = true), n.can)
        assertFalse(n.playing)
        assertEquals("en pause, la position ne bouge pas", 9_000, n.position(n.at + 5000))
        assertNull(SpotifySession.now(null, p, null)); assertNull(SpotifySession.now(m, null, null))
    }

    @Test fun `les annonces de Spotify, sans autorisation`() {
        val sent = System.currentTimeMillis()
        val meta = Intent(SpotifyBroadcast.METADATA).putExtra("id", "spotify:track:1").putExtra("track", "T").putExtra("artist", "A")
            .putExtra("length", 200_000).putExtra("timeSent", sent)
        val a = SpotifyBroadcast.next(null, meta, true)!!
        assertEquals("T" to "A", a.track.title to a.track.artist); assertEquals(200_000, a.track.durationMs); assertTrue(a.playing)
        assertEquals(200_000, SpotifyBroadcast.next(null, Intent(meta).putExtra("length", 200), true)!!.track.durationMs)
        // L'état arrive à part, avec le même identifiant.
        val b = SpotifyBroadcast.next(a, Intent(SpotifyBroadcast.PLAYBACK).putExtra("id", "spotify:track:1").putExtra("playing", false).putExtra("playbackPosition", 9000).putExtra("timeSent", sent), false)!!
        assertEquals("T", b.track.title); assertFalse(b.playing); assertEquals(9_000, b.position())
        // Une annonce de la veille ne fait pas croire que la musique joue.
        assertFalse(SpotifyBroadcast.next(null, Intent(meta).putExtra("playing", true).putExtra("timeSent", sent - 3_600_000), false)!!.playing)
        assertNull("un état sans titre connu n'affiche rien", SpotifyBroadcast.next(null, Intent(SpotifyBroadcast.PLAYBACK).putExtra("playing", true), true))
    }

    @Test fun `les refus sont expliques`() {
        assertTrue("installé" in SpotifyRemote.explain(CouldNotFindSpotifyApp()))
        assertTrue("Premium" in SpotifyRemote.explain(AuthenticationFailedException("x", null)))
    }
}
