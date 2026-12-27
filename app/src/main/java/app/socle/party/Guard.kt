package app.socle.party

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.TextView
import app.socle.MainActivity

/**
 * La garde de la soirée. Une appli ne peut pas empêcher les gestes d'Android, mais un service d'accessibilité,
 * activé par l'hôte, a le droit de refermer les volets et de ramener Socle devant.
 *
 * Le service ne reçoit aucun événement et ne lit pas l'écran : c'est Socle qui remarque qu'il n'est plus devant.
 * Appels et écran éteint ou verrouillé : la garde ne fait rien.
 */
object Guard {
    internal var service: GuardService? = null
    val on get() = service != null

    /** Vrai pendant une soirée où les invités n'ont pas le droit de sortir. */
    var active = false
        set(v) { field = v; check() }
    /** Socle est l'appli affichée. */
    var resumed = false
        set(v) { field = v; check() }
    /** Rien n'est posé par-dessus Socle : volet de notifications, réglages rapides, menu d'extinction. */
    var focused = false
        set(v) { field = v; check() }
    /** Faux tant que l'hôte n'a pas répondu à la demande d'épinglage, qui s'affiche elle aussi par-dessus. */
    var armed = true
        set(v) { field = v; check() }

    private val handler = Handler(Looper.getMainLooper())
    private var turn = 0
    private var coverAt = COVER
    private var running = false
    private val step = Runnable { step() }

    private val home get() = !active || resumed && (focused || !armed)

    internal fun check() {
        if (home) {
            if (running) { running = false; handler.removeCallbacks(step) }
            service?.uncover()
        } else if (!running && service != null) {
            running = true; turn = 0; coverAt = COVER; handler.post(step)
        }
    }

    /**
     * On a touché l'écran de garde. On le retire quatre secondes : si c'est une question d'Android qui attend
     * dessous (l'aide « plein écran », par exemple), il faut pouvoir y répondre.
     */
    internal fun touched() {
        val s = service ?: return
        s.uncover()
        if (resumed) s.back() else s.bringBack()
        turn = 1; coverAt = 28
    }

    private fun step() {
        val s = service
        if (s == null || home) { running = false; s?.uncover(); return }
        if (s.mustStayAside()) {
            s.uncover(); turn = 0
            handler.postDelayed(step, 700)
            return
        }
        if (!resumed) {
            if (turn % 4 == 0) s.bringBack()
        } else when (turn) {
            0, 1, 2 -> s.closePanels()
            // Certains téléphones ont leur propre volet, qui n'obéit qu'à la touche Retour.
            4, 6 -> s.back()
            // Dans les applis récentes, Android considère parfois que Socle est encore devant.
            3, 5 -> s.bringBack()
            else -> if (turn % 6 == 0) s.closePanels()
        }
        // Le téléphone résiste : on couvre l'écran plutôt que de laisser le reste accessible.
        if (turn == coverAt) s.cover()
        turn++
        handler.postDelayed(step, if (turn > 30) 1000 else 150)
    }

    private const val COVER = 8
}

class GuardService : AccessibilityService() {
    private var cover: View? = null

    override fun onServiceConnected() { Guard.service = this; Guard.check() }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean { gone(); return false }
    override fun onDestroy() { gone(); super.onDestroy() }

    private fun gone() {
        uncover()
        if (Guard.service === this) Guard.service = null
    }

    internal fun mustStayAside(): Boolean =
        !getSystemService(PowerManager::class.java).isInteractive ||
            getSystemService(KeyguardManager::class.java).isKeyguardLocked ||
            getSystemService(AudioManager::class.java).mode != AudioManager.MODE_NORMAL

    internal fun bringBack() {
        runCatching {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NO_ANIMATION),
            )
        }
    }

    internal fun closePanels() {
        if (Build.VERSION.SDK_INT >= 31) performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        else @Suppress("DEPRECATION") sendBroadcast(Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS))
    }

    internal fun back() { performGlobalAction(GLOBAL_ACTION_BACK) }

    internal fun cover() {
        if (cover != null) return
        val v = TextView(this).apply {
            text = "Soirée en cours\n\nTouche l'écran pour revenir à Socle"
            textSize = 20f
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xFF17181A.toInt())
            gravity = Gravity.CENTER
            setOnClickListener { Guard.touched() }
        }
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            // Sans prendre la main : Socle peut ainsi remarquer qu'il est de nouveau devant.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE,
        ).apply { title = "SocleGarde" }
        runCatching { (getSystemService(Context.WINDOW_SERVICE) as WindowManager).addView(v, p); cover = v }
    }

    internal fun uncover() {
        cover?.let { runCatching { (getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeViewImmediate(it) } }
        cover = null
    }
}
