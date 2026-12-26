package app.socle.party

import android.app.Activity
import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context

/**
 * Ce qu'Android accepte sans configuration spéciale : l'épinglage d'écran.
 * On peut en sortir par un geste ; le blocage complet (device owner) n'est pas utilisé ici.
 */
object Kiosk {
    fun pinned(c: Context) =
        c.getSystemService(ActivityManager::class.java).lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE

    /** Android affiche sa propre demande de confirmation. */
    fun pin(a: Activity): Boolean = runCatching { if (!pinned(a)) a.startLockTask() }.isSuccess

    fun unpin(a: Activity) { runCatching { if (pinned(a)) a.stopLockTask() } }

    private fun nm(c: Context) = c.getSystemService(NotificationManager::class.java)

    fun mayBlockNotifications(c: Context) = nm(c).isNotificationPolicyAccessGranted

    /** Renvoie le mode d'avant, à remettre à la fin ; 0 si rien n'a été changé. */
    fun silence(c: Context): Int {
        if (!mayBlockNotifications(c)) return 0
        val before = nm(c).currentInterruptionFilter
        // « Alarmes seulement » coupe les notifications mais laisse la musique, contrairement à « silence total ».
        nm(c).setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)
        return if (before == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) NotificationManager.INTERRUPTION_FILTER_ALL else before
    }

    fun restore(c: Context, before: Int) {
        if (before != 0 && mayBlockNotifications(c)) nm(c).setInterruptionFilter(before)
    }
}
