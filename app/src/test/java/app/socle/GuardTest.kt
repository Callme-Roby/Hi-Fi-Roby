package app.socle

import android.app.Application
import android.os.Looper
import app.socle.party.Guard
import app.socle.party.GuardService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** Quand la garde agit, et quand elle ne doit surtout pas agir. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class GuardTest {
    private val service: GuardService = Robolectric.buildService(GuardService::class.java).create().get()
    private val actions get() = shadowOf(service).globalActionsPerformed
    private fun later(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Before fun ready() {
        Guard.active = false; Guard.armed = true; Guard.resumed = true; Guard.focused = true
        Guard.service = service
    }

    @After fun clean() { Guard.active = false; Guard.service = null }

    @Test fun rienHorsSoiree() {
        Guard.focused = false; Guard.resumed = false; later(3000)
        assertTrue(actions.isEmpty())
    }

    @Test fun refermeLesVolets() {
        Guard.active = true; Guard.focused = false; later(200)
        assertTrue(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE in actions)
        Guard.focused = true
        val n = actions.size
        later(3000)
        assertEquals("la garde s'arrête une fois Socle revenu", n, actions.size)
    }

    @Test fun rameneSocleDevant() {
        Guard.active = true; Guard.resumed = false; later(100)
        assertEquals("app.socle.MainActivity", shadowOf(service).nextStartedActivity.component!!.className)
    }

    @Test fun attendLaReponseALEpinglage() {
        Guard.armed = false; Guard.active = true; Guard.focused = false; later(3000)
        assertTrue(actions.isEmpty())
        Guard.armed = true; later(100)
        assertTrue(actions.isNotEmpty())
    }

    @Test fun laissePasserLesAppels() {
        service.getSystemService(android.media.AudioManager::class.java).mode = android.media.AudioManager.MODE_RINGTONE
        Guard.active = true; Guard.resumed = false; later(5000)
        assertTrue(shadowOf(service).nextStartedActivity == null && actions.isEmpty())
        service.getSystemService(android.media.AudioManager::class.java).mode = android.media.AudioManager.MODE_NORMAL
        later(1000)
        assertTrue(shadowOf(service).nextStartedActivity != null)
    }
}
