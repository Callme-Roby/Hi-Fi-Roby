package app.socle.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

/** Une appli annonce qu'elle ouvre (ou ferme) une session audio. */
data class SessionEvent(val time: String, val app: String, val session: Int, val open: Boolean)

/**
 * Preuve technique de l'écran Test Spotify : écoute les sessions audio annoncées par les autres applis,
 * et essaie d'y accrocher un égaliseur. Aucun résultat n'est supposé : on affiche ce qu'Android répond.
 */
class SpotifyProbe(private val context: Context) {
    val events = mutableStateListOf<SessionEvent>()
    /** Sessions ouvertes : appli vers numéro. */
    var sessions by mutableStateOf<Map<String, Int>>(emptyMap())
        private set
    /** Effet en place, en clair ; null si aucun. */
    var active by mutableStateOf<String?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    private var effect: AudioEffect? = null
    private var effectSession = -1

    val spotifySession get() = sessions[SPOTIFY]

    fun listen() {
        val f = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        }
        // Doit être ouvert aux autres applis : c'est Spotify qui envoie l'annonce.
        ContextCompat.registerReceiver(context, object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) = received(i)
        }, f, ContextCompat.RECEIVER_EXPORTED)
    }

    internal fun received(i: Intent) {
        val app = i.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME) ?: "inconnue"
        val id = i.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1)
        if (id <= 0) return
        val open = i.action == AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION
        val time = SimpleDateFormat("HH:mm:ss", Locale.FRANCE).format(Date())
        events.add(0, SessionEvent(time, app.take(80), id, open))
        while (events.size > 20) events.removeAt(events.lastIndex)
        if (open) sessions = sessions + (app to id)
        else if (sessions[app] == id) {
            sessions = sessions - app
            if (effectSession == id) remove()
        }
    }

    fun installed(): Boolean = runCatching { context.packageManager.getPackageInfo(SPOTIFY, 0) }.isSuccess

    fun version(): String? =
        runCatching { context.packageManager.getPackageInfo(SPOTIFY, 0).versionName }.getOrNull()

    /** [session] 0 = tout le son du téléphone : obsolète dans Android, dépend du modèle. */
    fun apply(session: Int, s: SoundSettings, label: String, classic: Boolean) {
        remove()
        try {
            val e = if (classic) classic(session, s) else precise(session, s)
            effect = e
            effectSession = session
            val r = e.setEnabled(true)
            if (r != AudioEffect.SUCCESS || !e.enabled) throw IllegalStateException("Android a refusé d'activer l'effet (code $r)")
            if (!e.hasControl()) throw IllegalStateException("Une autre appli garde la main sur cet effet")
            active = "$label, ${if (classic) "méthode B" else "méthode A"}, " +
                if (session == 0) "tout le téléphone" else "session $session"
        } catch (t: Throwable) {
            remove()
            error = t.message ?: t.javaClass.simpleName
        }
    }

    fun remove() {
        runCatching { effect?.release() }
        effect = null
        effectSession = -1
        active = null
        error = null
    }

    /** Méthode A : DynamicsProcessing, dix bandes comme dans Socle. */
    private fun precise(session: Int, s: SoundSettings): AudioEffect {
        val eq = DynamicsProcessing.Eq(true, true, 10)
        for (i in 0 until 10) {
            val cut = if (i == 9) 20000f else (EqMath.centers[i] * 2.0.pow(.5)).toFloat()
            eq.setBand(i, DynamicsProcessing.EqBand(true, cut, EqMath.response(s, EqMath.centers[i]).toFloat()))
        }
        val config = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2, true, 10, false, 0, false, 0, true,
        )
            .setPreEqAllChannelsTo(eq)
            .setInputGainAllChannelsTo(EqMath.preampDb(s).toFloat())
            .setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, true, 0, 2f, 100f, 10f, -1f, 0f))
            .build()
        return DynamicsProcessing(1000, session, config)
    }

    /** Méthode B : l'égaliseur classique d'Android, souvent cinq bandes. */
    private fun classic(session: Int, s: SoundSettings): AudioEffect {
        val e = Equalizer(1000, session)
        val (lo, hi) = e.bandLevelRange.let { it[0].toInt() to it[1].toInt() }
        for (b in 0 until e.numberOfBands) {
            val hz = e.getCenterFreq(b.toShort()) / 1000.0
            e.setBandLevel(b.toShort(), (EqMath.response(s, hz) * 100).roundToInt().coerceIn(lo, hi).toShort())
        }
        return e
    }

    /** À coller dans un message pour que je comprenne ce qui s'est passé. */
    fun report(): String = buildString {
        appendLine("Test Spotify, Socle ${app.socle.BuildConfig.VERSION_NAME}")
        appendLine("Téléphone : ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("Spotify : ${version() ?: "non installé"}")
        appendLine("Session Spotify : ${spotifySession ?: "non détectée"}")
        appendLine("Effet : ${active ?: "aucun"}")
        error?.let { appendLine("Erreur : $it") }
        appendLine("Annonces reçues : ${events.size}")
        events.forEach { appendLine("${it.time} ${if (it.open) "ouverture" else "fermeture"} ${it.app} session ${it.session}") }
    }

    companion object {
        const val SPOTIFY = "com.spotify.music"
        /** Réglage volontairement extrême, pour entendre sans doute possible si l'effet marche. */
        val OBVIOUS = SoundSettings(on = true, gains = listOf(-12f, -12f, -12f, -12f, -12f, -6f, 0f, 0f, 0f, 0f))
    }
}
