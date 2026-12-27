package app.socle.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

/** Une appli annonce qu'elle ouvre (ou ferme) une session audio. */
data class SessionEvent(val time: String, val app: String, val session: Int, val open: Boolean)

/** Où en est l'égaliseur de la page Son sur Spotify. */
enum class EqLink {
    /** Rien à appliquer : Spotify n'est pas la source, ou tout est éteint. */
    OFF,
    /** Spotify n'a pas encore annoncé sa session audio. */
    WAITING,
    ACTIVE,
    /** Accroché à la dernière session connue : Socle a été relancé et ne peut pas vérifier qu'elle sert encore. */
    ASSUMED,
    FAILED,
}

/**
 * L'égaliseur de Socle sur le son de Spotify. Écoute les sessions audio annoncées par les autres applis et y accroche un effet :
 * celui de la page Son, ou celui de l'écran Test Spotify le temps d'un essai. On affiche ce qu'Android répond, rien n'est supposé.
 */
class SpotifyProbe(private val context: Context) {
    private val prefs = context.getSharedPreferences("spotify-son", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())

    val events = mutableStateListOf<SessionEvent>()
    /** Sessions ouvertes : appli vers numéro. */
    var sessions by mutableStateOf<Map<String, Int>>(emptyMap())
        private set
    /** La session de Spotify vient d'un lancement précédent de Socle. */
    var assumed by mutableStateOf(false)
        private set
    /** Essai en cours, en clair ; null si aucun. */
    var active by mutableStateOf<String?>(null)
        private set
    var link by mutableStateOf(EqLink.OFF)
        internal set
    var error by mutableStateOf<String?>(null)
        private set
    private var method by mutableStateOf(prefs.getBoolean("methodeB", false))
    /** Méthode choisie dans le Test Spotify. La page Son s'en sert aussi. */
    var classic
        get() = method
        set(v) { method = v; prefs.edit { putBoolean("methodeB", v) }; sync() }

    private var effect: AudioEffect? = null
    private var effectSession = -1
    /** Méthode demandée à la pose, même si l'autre a pris le relais. */
    private var effectClassic = false
    private var wanted: SoundSettings? = null
    private var testing = false
    private var pending = false

    val spotifySession get() = sessions[SPOTIFY]

    private val boot get() = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)

    init {
        // Un numéro de session ne vaut que jusqu'au redémarrage du téléphone.
        val id = prefs.getInt("session", 0)
        if (id > 0 && prefs.getInt("demarrage", -2) == boot) { sessions = mapOf(SPOTIFY to id); assumed = true }
    }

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
            if (effectSession == id) { drop(); testing = false; active = null; error = null }
        }
        if (app == SPOTIFY) {
            assumed = false
            prefs.edit { putInt("session", spotifySession ?: 0); putInt("demarrage", boot) }
            sync()
        }
    }

    fun installed(): Boolean = runCatching { context.packageManager.getPackageInfo(SPOTIFY, 0) }.isSuccess

    fun version(): String? =
        runCatching { context.packageManager.getPackageInfo(SPOTIFY, 0).versionName }.getOrNull()

    // ---- La page Son

    /** Réglage à garder sur Spotify ; null quand Spotify n'est pas la source. */
    fun follow(s: SoundSettings?) {
        wanted = s?.takeIf { it.on || it.bassOn }
        EqualizerService.keep(context, wanted != null)
        // Un curseur envoie des dizaines de valeurs par seconde : on les regroupe.
        if (effect == null || wanted == null) return sync()
        if (!pending) { pending = true; main.postDelayed({ pending = false; sync() }, 40) }
    }

    private fun sync() {
        if (testing) return
        val s = wanted
        val id = spotifySession
        if (s == null || id == null) {
            drop()
            error = null
            link = if (s == null) EqLink.OFF else EqLink.WAITING
            return
        }
        val kept = effect?.takeIf { effectSession == id && effectClassic == classic }
        if (kept == null || runCatching { update(kept, s) }.isFailure) {
            val first = runCatching { attach(id, s, classic) }
            // Si la méthode choisie est refusée, l'autre peut passer.
            if (first.isFailure && runCatching { attach(id, s, !classic) }.isFailure) {
                error = reason(first.exceptionOrNull())
                link = EqLink.FAILED
                return
            }
            effectClassic = classic
        }
        error = null
        link = if (assumed) EqLink.ASSUMED else EqLink.ACTIVE
    }

    // ---- Le Test Spotify

    /** [session] 0 = tout le son du téléphone : obsolète dans Android, dépend du modèle. */
    fun apply(session: Int, s: SoundSettings, label: String, classic: Boolean) {
        testing = true
        active = null
        error = null
        runCatching { attach(session, s, classic) }
            .onSuccess {
                active = "$label, ${if (classic) "méthode B" else "méthode A"}, " +
                    if (session == 0) "tout le téléphone" else "session $session"
            }
            .onFailure { error = reason(it) }
    }

    /** Fin de l'essai : le réglage de la page Son reprend sa place. */
    fun endTest() {
        if (!testing) return
        testing = false
        drop()
        active = null
        error = null
        sync()
    }

    // ---- L'effet lui-même

    private fun reason(t: Throwable?) = t?.message ?: t?.javaClass?.simpleName ?: "raison inconnue"

    private fun drop() {
        runCatching { effect?.release() }
        effect = null
        effectSession = -1
    }

    private fun attach(session: Int, s: SoundSettings, classic: Boolean) {
        drop()
        try {
            val e = if (classic) Equalizer(1000, session).also { update(it, s) } else precise(session, s)
            effect = e
            effectSession = session
            val r = e.setEnabled(true)
            check(r == AudioEffect.SUCCESS && e.enabled) { "Android a refusé d'activer l'effet (code $r)" }
            check(e.hasControl()) { TAKEN }
            e.setControlStatusListener { from, ours ->
                if (from === effect && !testing) {
                    if (ours) sync() else { error = TAKEN; link = EqLink.FAILED }
                }
            }
        } catch (t: Throwable) {
            drop()
            throw t
        }
    }

    private fun band(s: SoundSettings, i: Int): DynamicsProcessing.EqBand {
        val cut = if (i == 9) 20000f else (EqMath.centers[i] * 2.0.pow(.5)).toFloat()
        return DynamicsProcessing.EqBand(true, cut, EqMath.response(s, EqMath.centers[i]).toFloat())
    }

    /** Méthode A : DynamicsProcessing, dix bandes comme dans Socle. */
    private fun precise(session: Int, s: SoundSettings): AudioEffect {
        val eq = DynamicsProcessing.Eq(true, true, 10)
        for (i in 0 until 10) eq.setBand(i, band(s, i))
        val config = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2, true, 10, false, 0, false, 0, true,
        )
            .setPreEqAllChannelsTo(eq)
            .setInputGainAllChannelsTo(EqMath.preampDb(s).toFloat())
            .setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, true, 0, 2f, 100f, 10f, -1f, 0f))
            .build()
        return DynamicsProcessing(1000, session, config)
    }

    /** Change le réglage sans reposer l'effet : la musique ne saute pas. */
    private fun update(e: AudioEffect, s: SoundSettings) {
        when (e) {
            is DynamicsProcessing -> {
                e.setInputGainAllChannelsTo(EqMath.preampDb(s).toFloat())
                for (i in 0 until 10) e.setPreEqBandAllChannelsTo(i, band(s, i))
            }
            // Méthode B : l'égaliseur classique d'Android, souvent cinq bandes.
            is Equalizer -> {
                val (lo, hi) = e.bandLevelRange.let { it[0].toInt() to it[1].toInt() }
                val less = EqMath.preampDb(s)
                for (b in 0 until e.numberOfBands) {
                    val hz = e.getCenterFreq(b.toShort()) / 1000.0
                    e.setBandLevel(b.toShort(), ((EqMath.response(s, hz) + less) * 100).roundToInt().coerceIn(lo, hi).toShort())
                }
            }
        }
        check(e.hasControl()) { TAKEN }
    }

    /** Ce que l'effet contient vraiment, relu auprès d'Android : session et gains des dix bandes. */
    internal fun readBack(): Pair<Int, List<Float>>? =
        (effect as? DynamicsProcessing)?.let { e -> effectSession to List(10) { e.getPreEqBandByChannelIndex(0, it).gain } }

    /** À coller dans un message pour que je comprenne ce qui s'est passé. */
    fun report(): String = buildString {
        appendLine("Test Spotify, Socle ${app.socle.BuildConfig.VERSION_NAME}")
        appendLine("Téléphone : ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("Spotify : ${version() ?: "non installé"}")
        appendLine("Session Spotify : ${spotifySession ?: "non détectée"}${if (assumed) " (dernière connue)" else ""}")
        appendLine("Effet d'essai : ${active ?: "aucun"}")
        appendLine("Page Son sur Spotify : $link, méthode ${if (classic) "B" else "A"}")
        error?.let { appendLine("Erreur : $it") }
        appendLine("Annonces reçues : ${events.size}")
        events.forEach { appendLine("${it.time} ${if (it.open) "ouverture" else "fermeture"} ${it.app} session ${it.session}") }
    }

    companion object {
        const val SPOTIFY = "com.spotify.music"
        private const val TAKEN = "Une autre appli garde la main sur cet effet"
        /** Réglage volontairement extrême, pour entendre sans doute possible si l'effet marche. */
        val OBVIOUS = SoundSettings(on = true, gains = listOf(-12f, -12f, -12f, -12f, -12f, -6f, 0f, 0f, 0f, 0f))
    }
}
