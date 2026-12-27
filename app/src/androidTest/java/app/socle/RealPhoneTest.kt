package app.socle

import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.AudioTrack
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.MediaScannerConnection
import android.media.audiofx.AudioEffect
import android.view.KeyEvent
import android.view.TextureView
import android.util.Log
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import app.socle.audio.EqLink
import app.socle.audio.EqMath
import app.socle.audio.EqualizerService
import app.socle.audio.SpotifyProbe
import app.socle.data.Source
import app.socle.party.Kiosk
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

/** Essais sur un Android qui tourne vraiment, avec les fichiers de essais/sons copiés dans /sdcard/Music. */
class RealPhoneTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val model get() = rule.activity.model
    private val s get() = model.state

    @Before fun ready() = wait("les trois morceaux et la file") { s.library.size == 3 && s.queue.isNotEmpty() }

    @After fun quiet() = rule.runOnUiThread { if (s.playing) model.playPause() }

    private fun wait(what: String, ms: Long = 15_000, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (!rule.runOnUiThread(ok)) {
            if (System.currentTimeMillis() > end) { shot("echec"); throw AssertionError("Pas obtenu : $what") }
            Thread.sleep(100)
        }
        rule.waitForIdle()
    }

    /** L'outil de test ne redessine l'écran que lorsqu'on le lui demande : à faire avant de regarder. */
    private fun settle(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { rule.waitForIdle(); Thread.sleep(100) }
    }

    private fun shot(name: String) { rule.waitForIdle(); capture(name) }

    private fun tap(label: String) = rule.onNodeWithContentDescription(label).performClick()

    @Test fun lectureFileEtRecherche() {
        val first = s.library.first { it.title == "Dernier bain" }
        assertEquals("R&B", first.genre)
        assertEquals("Électro", s.library.first { it.title == "Citron pressé" }.genre)

        rule.runOnUiThread { model.jump(s.queue.indexOfFirst { it.title == "Dernier bain" }) }
        wait("la lecture avance") { s.playing && s.positionMs > 1500 }
        assertTrue("durée ${s.durationMs}", s.durationMs in 24_000..26_500)
        settle(1500); shot("lecture")

        // Le nouveau réglage doit atteindre le moteur audio, sans arrêter la musique.
        val eq = (rule.activity.application as SocleApplication).eq
        rule.runOnUiThread { model.show(Screen.SOUND) }
        rule.onNodeWithText("Voix claires").performClick()
        wait("le profil") { eq.settings.gains[0] == -5f && eq.isActive }
        rule.runOnUiThread { model.autoGenre() }
        assertEquals("R&B", s.settings.preset)
        val before = s.positionMs
        wait("toujours en lecture") { s.playing && s.positionMs > before + 800 }
        shot("son")

        tap("Pause"); wait("la pause") { !s.playing }
        tap("Lecture"); wait("la reprise") { s.playing }
        rule.runOnUiThread { model.seek(23_000) }
        wait("le passage au morceau suivant", 20_000) { s.track?.title != "Dernier bain" && s.playing }

        rule.runOnUiThread { model.show(Screen.QUEUE) }
        val size = s.queue.size
        rule.runOnUiThread { model.playNow(s.library.first { it.title == "Citron pressé" }) }
        wait("la lecture depuis la recherche") { s.queue.size == size + 1 && s.track?.title == "Citron pressé" && s.positionMs > 300 }
        assertEquals("le genre suit le morceau", "Électro", s.settings.preset)
        rule.runOnUiThread { model.enqueue(first) }
        wait("l'ajout à la file") { s.queue.size == size + 2 && s.queue.last().id == first.id }
        shot("file")
    }

    private fun type(code: String) { for (k in code) { rule.onNodeWithText(k.toString()).performClick() } }

    /** Quoi qu'il arrive, l'épinglage est retiré : sinon Android refuse de fermer l'appli et l'erreur d'origine est masquée. */
    @Test fun soiree() = try { party() } catch (e: Throwable) {
        runCatching { shot("echec") }
        throw e
    } finally {
        rule.runOnUiThread { Kiosk.unpin(rule.activity) }
    }

    private fun party() {
        rule.runOnUiThread { model.maxVolume(50); model.volume(100); model.show(Screen.PARTY) }
        rule.onNodeWithText("Verrouiller").performScrollTo().performClick()
        type("1234"); wait("la confirmation du code") { s.pinMode == PinMode.CONFIRM }
        type("9999"); wait("le refus d'un code différent") { s.pinMode == PinMode.NEW }
        type("1234"); wait("la confirmation du code") { s.pinMode == PinMode.CONFIRM }
        type("1234"); wait("le verrouillage") { s.locked }
        // La demande de confirmation d'Android.
        device.wait(Until.findObject(By.res("com.android.systemui:id/screen_pinning_ok_button")), 8000)?.click()
        wait("l'épinglage") { Kiosk.pinned(context) }
        settle(1500)
        // La première fois, Android affiche par-dessus sa propre aide « plein écran ».
        device.wait(Until.findObject(By.text(Pattern.compile("got it", Pattern.CASE_INSENSITIVE))), 4000)?.click()
        settle(1000); shot("soiree")

        val am = context.getSystemService(AudioManager::class.java)
        fun percent() = am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        assertTrue("volume ${percent()}", percent() <= 50)
        repeat(4) { device.pressKeyCode(KeyEvent.KEYCODE_VOLUME_UP) }
        am.setStreamVolume(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), 0)
        settle(1000)
        assertTrue("volume ${percent()}", percent() <= 50)

        device.pressHome(); settle(1500)
        assertEquals("Socle reste à l'écran", "app.socle", device.currentPackageName)
        rule.runOnUiThread { model.show(Screen.SETTINGS) }
        assertEquals("les réglages sont fermés aux invités", Screen.PLAY, s.screen)
        rule.runOnUiThread { model.show(Screen.SOUND) }
        assertEquals("l'égaliseur est fermé aux invités", Screen.PLAY, s.screen)

        rule.onNodeWithText("Débloquer").performClick()
        type("0000"); wait("le refus d'un mauvais code") { s.pinMessage == "Code incorrect" && s.pinTyped.isEmpty() }
        shot("code")
        type("1234"); wait("la fin de la soirée") { !s.locked }
        wait("la fin de l'épinglage") { !Kiosk.pinned(context) }
        assertEquals(Screen.PARTY, s.screen)
    }

    /** On joue le rôle de Spotify : une vraie session audio, annoncée comme le fait Spotify. */
    @Test fun egaliseurSurUneAutreSession() {
        val rate = 44100
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
            .setBufferSizeInBytes(rate * 4).build()
        track.write(ShortArray(rate * 2), 0, rate * 2); track.play()
        val probe = model.probe
        fun announce(action: String) = context.sendBroadcast(
            Intent(action).putExtra(AudioEffect.EXTRA_AUDIO_SESSION, track.audioSessionId)
                .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, SpotifyProbe.SPOTIFY)
        )
        announce(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
        wait("la session annoncée") { probe.spotifySession == track.audioSessionId }
        for (classic in listOf(false, true)) {
            rule.runOnUiThread { probe.apply(track.audioSessionId, SpotifyProbe.OBVIOUS, "essai", classic) }
            assertNull("méthode ${if (classic) "B" else "A"}", probe.error)
            assertNotNull(probe.active)
        }
        rule.runOnUiThread { model.show(Screen.SPOTIFY) }
        settle(500); shot("spotify")
        announce(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        wait("la fermeture") { probe.spotifySession == null && probe.active == null }
        track.release()
    }

    /** Les réglages de la page Son, relus auprès d'Android sur la session du faux Spotify. */
    @Test fun pageSonSurSpotify() {
        fun track() = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(44100).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
            .setBufferSizeInBytes(44100 * 4).build().apply { write(ShortArray(88200), 0, 88200); play() }
        val probe = model.probe
        val one = track(); val two = track()
        fun announce(t: AudioTrack, action: String) = context.sendBroadcast(
            Intent(action).putExtra(AudioEffect.EXTRA_AUDIO_SESSION, t.audioSessionId).putExtra(AudioEffect.EXTRA_PACKAGE_NAME, SpotifyProbe.SPOTIFY)
        )
        val opened = AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION
        val closed = AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION
        fun heard(t: AudioTrack) = probe.link == EqLink.ACTIVE && probe.readBack().let { r ->
            r != null && r.first == t.audioSessionId &&
                r.second.indices.all { kotlin.math.abs(r.second[it] - EqMath.response(s.sound, EqMath.centers[it])) < .1 }
        }
        try {
            rule.runOnUiThread { model.source(Source.SPOTIFY); model.show(Screen.SOUND) }
            wait("l'attente de Spotify") { probe.link == EqLink.WAITING && EqualizerService.running }
            announce(one, opened)
            wait("le réglage posé dès l'annonce") { heard(one) }
            rule.onNodeWithText("Actif sur Spotify").assertExists()
            rule.onNodeWithText("Voix claires").performClick()
            wait("le profil") { s.settings.preset == "Voix claires" && heard(one) }
            rule.runOnUiThread { for (i in 0..60) model.setBands(listOf(1), i / 10f) }
            wait("la dernière position du curseur") { s.settings.eq[1] == 6f && heard(one) }
            rule.runOnUiThread { model.bassOn(); model.bass(9) }
            wait("le bass boost") { s.settings.bassOn && heard(one) }
            settle(300); shot("son-spotify")

            announce(two, opened); wait("la nouvelle session") { heard(two) }
            announce(one, closed); settle(500)
            assertTrue("fermer l'ancienne session ne change rien", rule.runOnUiThread<Boolean> { heard(two) })

            rule.runOnUiThread { model.show(Screen.SPOTIFY); probe.apply(two.audioSessionId, SpotifyProbe.OBVIOUS, "essai", false) }
            assertEquals(EqMath.response(SpotifyProbe.OBVIOUS, EqMath.centers[0]).toFloat(), probe.readBack()!!.second[0], .1f)
            rule.runOnUiThread { model.show(Screen.SOUND) }
            wait("le réglage revient après l'essai") { heard(two) }

            rule.runOnUiThread { model.eqOn(); model.bassOn() }
            wait("tout éteint") { probe.link == EqLink.OFF && probe.readBack() == null && !EqualizerService.running }
            rule.runOnUiThread { model.eqOn() }; wait("rallumé") { heard(two) && EqualizerService.running }
            // Éteindre et rallumer d'un coup ne doit laisser ni l'effet ni le service dans un état faux.
            rule.runOnUiThread { model.eqOn(); model.eqOn() }; settle(1000)
            wait("toujours en place") { heard(two) && EqualizerService.running }
            rule.runOnUiThread { model.source(Source.PHONE) }
            wait("Spotify redevient normal") { probe.link == EqLink.OFF && probe.readBack() == null && !EqualizerService.running }
        } finally {
            rule.runOnUiThread { model.source(Source.PHONE) }
            announce(two, closed); settle(300)
            one.release(); two.release()
        }
    }

    companion object { @JvmStatic @BeforeClass fun files() = indexFiles() }
}

/** Le visuel, dans l'appli lancée normalement : l'outil de test Compose arrêterait l'horloge entre deux images. */
class VisualTest {
    @get:Rule val rule = ActivityScenarioRule(MainActivity::class.java)

    private fun <T> ui(block: (MainActivity) -> T): T {
        var out: Result<T>? = null
        rule.scenario.onActivity { out = runCatching { block(it) } }
        return out!!.getOrThrow()
    }

    private fun texture(v: View): TextureView? = v as? TextureView
        ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { texture(g.getChildAt(it)) } }

    private fun pixels() = ui { texture(it.window.decorView)?.getBitmap(64, 64) }
        ?.let { b -> IntArray(64 * 64).also { b.getPixels(it, 0, 64, 0, 0, 64, 64) } }

    /** Temps que met l'interface à répondre, dix fois de suite. */
    private fun waits() = (1..10).map { Thread.sleep(100); val t = System.nanoTime(); ui { }; (System.nanoTime() - t) / 1_000_000 }

    @Test fun visuelChrome() {
        val end = System.currentTimeMillis() + 15_000
        while (!ui { it.model.state.library.size == 3 && it.model.state.queue.isNotEmpty() }) {
            assertTrue("morceaux absents", System.currentTimeMillis() < end); Thread.sleep(200)
        }
        ui { a -> a.model.jump(a.model.state.queue.indexOfFirst { it.title == "Dernier bain" }) }
        Thread.sleep(3000)
        val without = waits()
        ui { it.model.visual(true) }
        Thread.sleep(6000); capture("visuel")
        val first = pixels()
        assertNotNull("le visuel n'est pas affiché", first)
        assertTrue("image unie", first!!.distinct().size > 200)
        Thread.sleep(1500)
        assertFalse("image figée", first.contentEquals(pixels()))
        // Le visuel ne doit pas ralentir les boutons.
        // Ici, pas de puce graphique : tout est lent. On compare donc avec la pochette seule, et on refuse tout blocage.
        val with = waits()
        Log.i("Socle", "Attente de l'interface en ms, sans visuel : $without, avec : $with")
        assertTrue("interface ralentie : $without puis $with", with.sorted()[5] < without.sorted()[5] + 500 && with.max() < 3000)

        ui { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        Thread.sleep(3500); capture("visuel-couche")
        ui { it.model.visual(false) }
        for (screen in listOf(Screen.PLAY, Screen.SOUND, Screen.QUEUE, Screen.PARTY, Screen.SETTINGS)) {
            ui { it.model.show(screen) }
            Thread.sleep(900); capture("couche-" + screen.name.lowercase())
        }
        ui { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        Thread.sleep(2500)
        ui { it.model.show(Screen.QUEUE) }
        Thread.sleep(1000); capture("mini-lecteur")
        ui { if (it.model.state.playing) it.model.playPause() }
    }

    companion object { @JvmStatic @BeforeClass fun files() = indexFiles() }
}

private val instrumentation = InstrumentationRegistry.getInstrumentation()
private val context get() = instrumentation.targetContext
private val device by lazy { UiDevice.getInstance(instrumentation) }

private fun capture(name: String) {
    val dir = context.getExternalFilesDir("captures")!!
    instrumentation.uiAutomation.takeScreenshot()?.let { b ->
        val small = Bitmap.createScaledBitmap(b.copy(Bitmap.Config.ARGB_8888, false), b.width / 2, b.height / 2, true)
        File(dir, "$name.jpg").outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 70, it) }
    }
}

private fun indexFiles() {
    val done = CountDownLatch(3)
    val paths = arrayOf("a.mp3", "b.m4a", "c.flac").map { "/sdcard/Music/$it" }.toTypedArray()
    MediaScannerConnection.scanFile(context, paths, null) { _, uri -> if (uri != null) done.countDown() }
    assertTrue("fichiers non indexés", done.await(30, TimeUnit.SECONDS))
}
