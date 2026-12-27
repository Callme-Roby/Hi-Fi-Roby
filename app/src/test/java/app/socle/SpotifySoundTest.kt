package app.socle

import android.app.Application
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import app.socle.audio.EqLink
import app.socle.audio.SoundSettings
import app.socle.audio.SpotifyProbe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** La session de Spotify retenue d'un lancement à l'autre. L'effet lui-même est essayé sur un vrai Android. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SpotifySoundTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private fun announce(p: SpotifyProbe, open: Boolean, id: Int) = p.received(
        Intent(if (open) AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION else AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
            .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, SpotifyProbe.SPOTIFY).putExtra(AudioEffect.EXTRA_AUDIO_SESSION, id)
    )
    private fun boot(n: Int) = Settings.Global.putInt(app.contentResolver, Settings.Global.BOOT_COUNT, n)

    @Test fun `la session survit a un redemarrage de Socle, pas du telephone`() {
        boot(4)
        announce(SpotifyProbe(app), true, 77)
        val again = SpotifyProbe(app)
        assertEquals(77, again.spotifySession); assertTrue(again.assumed)
        announce(again, true, 78)
        assertEquals(78, again.spotifySession); assertFalse(again.assumed)
        boot(5)
        assertNull(SpotifyProbe(app).spotifySession)
        boot(4)
        announce(again, false, 78)
        assertNull("une session fermée est oubliée", SpotifyProbe(app).spotifySession)
    }

    @Test fun `sans session, la page le dit`() {
        val p = SpotifyProbe(app)
        p.follow(null); assertEquals(EqLink.OFF, p.link)
        p.follow(SoundSettings(on = true)); assertEquals(EqLink.WAITING, p.link)
        p.follow(SoundSettings(on = false, bassOn = false)); assertEquals(EqLink.OFF, p.link)
        p.follow(SoundSettings(bassOn = true, bass = 5)); assertEquals(EqLink.WAITING, p.link)
    }

    @Test fun `la methode choisie est gardee`() {
        SpotifyProbe(app).classic = true
        assertTrue(SpotifyProbe(app).classic)
    }
}
