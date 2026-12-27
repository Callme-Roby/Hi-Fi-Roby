package app.socle.spotify

import android.content.Context
import android.graphics.Bitmap
import app.socle.audio.SpotifyProbe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Choisit comment parler à Spotify : la connexion officielle si elle est là, sinon le lecteur vu par Android,
 * sinon les annonces de Spotify et les touches de casque, qui ne demandent aucune autorisation.
 * Le compte peut changer à tout moment : Spotify prévient, et l'interface suit.
 */
class SpotifyControl(
    context: Context, private val s: SpotifyState, private val scope: CoroutineScope,
    private val say: (String) -> Unit, private val changed: () -> Unit,
    target: String = SpotifyProbe.SPOTIFY,
) : SpotifyRemote.Events {
    private val session = SpotifySession(context, target) { if (s.link != Link.ON) show(null) }
    private val signals = SpotifyBroadcast(context) { s.heard = true; if (s.link != Link.ON) show(null) }
    private val remote = SpotifyRemote(context, this)
    private val installed = { runCatching { context.packageManager.getPackageInfo(target, 0) }.isSuccess }
    private var on = false
    private var loading: Job? = null

    private fun show(now: Now?) {
        s.now = now ?: (session.now ?: signals.now).takeIf { s.link != Link.ON }
        changed()
    }

    fun look() { s.installed = installed(); s.access = session.allowed() }

    /** À chaque retour dans Socle, si Spotify est la source choisie. */
    fun start(clientId: String) {
        on = true
        look()
        session.start()
        signals.start()
        if (clientId.isNotEmpty() && s.installed && s.link == Link.OFF) connect(clientId, ask = false)
    }

    fun stop() {
        on = false
        remote.disconnect()
        session.stop()
        signals.stop()
        s.heard = false
        s.now = null
        s.problem = null
    }

    fun connect(clientId: String, ask: Boolean) {
        s.problem = null
        s.link = Link.CONNECTING
        val mine = Any().also { waiting = it }
        remote.connect(clientId, ask)
        // La page d'accord de Spotify peut prendre du temps ; sans réponse, on le dit au lieu de tourner sans fin.
        scope.launch {
            delay(if (ask) 90_000 else 20_000)
            if (waiting === mine && s.link == Link.CONNECTING) { remote.disconnect(); s.problem = "Spotify n'a pas répondu. Ouvre Spotify une fois, puis réessaie." }
        }
    }
    private var waiting: Any? = null

    override fun connected() { s.link = Link.ON; s.problem = null; show(null) }

    override fun disconnected(why: String?) {
        loading?.cancel()
        s.link = Link.OFF
        s.account = Account.UNKNOWN
        s.problem = why
        s.loading = false
        s.shelves = emptyList()
        closeItem()
        if (on) show(null)
    }

    override fun account(account: Account) {
        val before = s.account
        s.account = account
        if (account != Account.PREMIUM) closeItem()
        if (before != account) {
            say(if (account == Account.PREMIUM) "Compte Spotify Premium détecté" else "Compte Spotify gratuit détecté")
            if (s.shelves.isEmpty()) load()
        }
    }

    override fun now(now: Now?) = show(now)
    override fun refused() = say("Spotify a refusé cette action")

    fun load() {
        loading?.cancel()
        loading = scope.launch {
            s.loading = true
            s.shelves = remote.shelves().orEmpty()
            s.loading = false
        }
    }

    /** Premium : on ouvre la playlist pour choisir un titre. Gratuit : on la lance, Spotify choisit l'ordre. */
    fun open(item: Item) {
        if (!s.premium || !item.folder) return remote.playItem(item)
        s.opened = item
        s.tracks = emptyList()
        loading?.cancel()
        loading = scope.launch {
            s.loading = true
            s.tracks = remote.children(item, 100).orEmpty()
            s.loading = false
        }
    }

    fun closeItem() { s.opened = null; s.tracks = emptyList() }

    fun playAll() { s.opened?.let(remote::playItem) }
    fun playAt(index: Int) { s.opened?.let { remote.playAt(it, index) } }
    fun enqueue(item: Item) = remote.enqueue(item)

    private val official get() = s.link == Link.ON
    private val seen get() = session.now != null

    fun playPause() { if (s.now?.playing == true) pause() else if (official) remote.play() else if (seen) session.play() else wake() }
    fun pause() { if (official) remote.pause() else if (seen) session.pause() else if (signals.now?.playing == true) signals.pause() }
    fun next() { if (official) remote.next() else if (seen) session.next() else signals.next() }
    fun previous() { if (official) remote.previous() else if (seen) session.previous() else signals.previous() }

    /** Une touche de casque n'a pas de réponse : si rien ne joue ensuite, on le dit. */
    private fun wake() {
        signals.play()
        scope.launch { delay(3000); if (on && !signals.sounding) say("Spotify n'a pas repris : relance le morceau dans Spotify") }
    }

    fun seek(ms: Long) {
        s.now = s.now?.copy(positionMs = ms, at = android.os.SystemClock.elapsedRealtime())
        if (official) remote.seek(ms) else session.seek(ms)
    }
    fun shuffle() { if (official) remote.shuffle(s.now?.shuffle != true) }
    fun repeat() { if (official) remote.repeatOne(s.now?.repeatOne != true) }

    suspend fun image(address: String, large: Boolean): Bitmap? {
        session.cover?.let { (id, b) -> if (id == address) return b }
        return if (address.startsWith("spotify:image:")) remote.image(address, large) else null
    }
}
