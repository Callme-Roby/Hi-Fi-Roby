package app.socle

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import app.socle.audio.Output
import app.socle.audio.SpotifyProbe
import app.socle.data.Covers
import app.socle.data.Presets
import app.socle.data.Settings
import app.socle.data.Track
import app.socle.ui.SocleApp
import app.socle.visual.Palette
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Dessine chaque écran, couché et debout, dans app/build/captures. Sert à comparer avec la maquette. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class ScreensTest {
    @get:Rule val rule = createComposeRule()

    private val names = listOf(
        "Dernier bain" to "Les Heures Claires", "Citron pressé" to "Mona Vasco", "Minuit vingt" to "Atelier Nocturne",
        "Grand plongeon" to "Bassin Olympique", "Face B" to "Diamant Neuf",
    )
    private val demo = names.mapIndexed { i, (t, a) ->
        Track("test:$i", t, a, listOf(204L, 176, 231, 192, 218)[i] * 1000, "R&B", "Album", 1)
    }

    private fun state(change: SocleState.() -> Unit = {}) = SocleState().apply {
        settings = Settings(playlistId = "tout", playlistName = "Tous tes titres")
        library = demo; queue = demo; allowed = true
        durationMs = 204_000; positionMs = 72_000; volume = 60
        output = Output("LN01A", true); mayBlockNotifications = true
        change()
    }

    private fun shoot(name: String, s: SocleState) {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val covers = Covers(app)
        listOf(0xFFE8452F, 0xFFFF8F1C, 0xFF4A1541, 0xFF17A3A8, 0xFFF4708D).forEachIndexed { i, c ->
            if (i != 4) covers.put("test:$i", Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).also {
                Canvas(it).apply { drawColor(c.toInt()); drawCircle(100f, 100f, 60f, Paint().apply { color = Color.WHITE }) }
            })
        }
        rule.setContent { SocleApp(s, object : SocleActions {}, covers, SpotifyProbe(app)) }
        rule.onRoot().captureRoboImage("build/captures/$name.png")
    }

    private fun wide() = RuntimeEnvironment.setQualifiers("fr-w891dp-h411dp-land-xhdpi")
    private fun tall() = RuntimeEnvironment.setQualifiers("fr-w411dp-h891dp-port-xhdpi")

    private fun both(name: String, wide: Boolean, change: SocleState.() -> Unit) {
        if (wide) wide() else tall()
        shoot((if (wide) "land-" else "port-") + name, state(change))
    }

    @Test fun lectureCouche() = both("play", true) {}
    @Test fun lectureDebout() = both("play", false) {}
    @Test fun sonCouche() = both("son", true) { screen = Screen.SOUND }
    @Test fun sonDebout() = both("son", false) { screen = Screen.SOUND }
    @Test fun fileCouche() = both("file", true) { screen = Screen.QUEUE }
    @Test fun fileDebout() = both("file", false) { screen = Screen.QUEUE }
    @Test fun soireeCouche() = both("fete", true) { screen = Screen.PARTY }
    @Test fun soireeDebout() = both("fete", false) { screen = Screen.PARTY }
    @Test fun reglagesCouche() = both("reg", true) { screen = Screen.SETTINGS }
    @Test fun reglagesDebout() = both("reg", false) { screen = Screen.SETTINGS }
    @Test fun spotifyCouche() = both("spotify", true) { screen = Screen.SPOTIFY }
    @Test fun spotifyDebout() = both("spotify", false) { screen = Screen.SPOTIFY }
    @Test fun codeCouche() = both("pin", true) { pinMode = PinMode.NEW; pinMessage = "Quatre chiffres, demandés pour finir la soirée." }
    @Test fun codeDebout() = both("pin", false) { pinMode = PinMode.NEW; pinMessage = "Quatre chiffres, demandés pour finir la soirée." }

    @Test fun dixBandes() = both("son10", false) {
        screen = Screen.SOUND
        settings = settings.copy(fine = true, genresTab = true, eq = Presets.genres[2].gains, preset = "Électro", bassOn = true)
    }
    @Test fun sansAcces() = both("vide", true) { queue = emptyList(); library = emptyList(); allowed = false; output = Output("Téléphone", false) }
    @Test fun disqueParDefaut() = both("disque", true) { index = 4; locked = true; settings = settings.copy(theme = "Deezer", color = "#a238ff") }
    @Test fun petitEcran() {
        RuntimeEnvironment.setQualifiers("fr-w640dp-h360dp-land-xhdpi")
        shoot("petit-play", state())
    }
    @Test fun petitEcranSon() {
        RuntimeEnvironment.setQualifiers("fr-w360dp-h640dp-port-xhdpi")
        shoot("petit-son", state { screen = Screen.SOUND })
    }

    @Test fun `quatre couleurs tirees de la pochette`() {
        val px = IntArray(48 * 48) { if (it % 48 < 24) 0xFFE02020.toInt() else 0xFF2040E0.toInt() }
        val p = Palette.from(px)
        assertEquals(12, p.size)
        assertTrue(p.all { it in 0f..1f })
        assertTrue("rouge puis bleu, ou l'inverse", (p[0] > .8f && p[5] > .8f) || (p[2] > .8f && p[3] > .8f))
        // Une image toute noire ne doit pas faire planter le calcul.
        assertTrue(Palette.from(IntArray(48 * 48) { 0xFF000000.toInt() }).all { it.isFinite() })
    }
}
