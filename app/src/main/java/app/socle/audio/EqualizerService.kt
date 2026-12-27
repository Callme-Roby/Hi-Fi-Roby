package app.socle.audio

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import app.socle.MainActivity
import app.socle.R
import app.socle.SocleApplication

/**
 * L'effet posé sur Spotify vit dans Socle. Sans ce service, Android endormirait Socle en arrière-plan :
 * le réglage tomberait, et la prochaine session de Spotify passerait inaperçue.
 */
class EqualizerService : Service() {
    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Égaliseur sur Spotify", NotificationManager.IMPORTANCE_LOW))
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Socle règle le son de Spotify")
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .setOngoing(true).setSilent(true).build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        runCatching { ServiceCompat.startForeground(this, 7, n, type) }.onFailure { stopSelf() }
        return START_NOT_STICKY
    }

    /** Socle est balayé de la liste des applis : le son de Spotify redevient normal. */
    override fun onTaskRemoved(rootIntent: Intent?) = (application as SocleApplication).probe.follow(null)

    override fun onCreate() { super.onCreate(); running = true }
    override fun onDestroy() { running = false; asked = false; super.onDestroy() }

    companion object {
        private const val CHANNEL = "egaliseur"
        @Volatile var running = false
            private set
        /** Le démarrage prend un instant : on retient la demande, pas seulement le résultat. */
        private var asked = false

        /** Android ne permet de démarrer que si Socle est à l'écran ; sinon on réessaie à son retour. */
        fun keep(context: Context, on: Boolean) {
            if (on == asked) return
            asked = on
            val i = Intent(context, EqualizerService::class.java)
            runCatching { if (on) context.startService(i) else context.stopService(i) }.onFailure { asked = false }
        }
    }
}
