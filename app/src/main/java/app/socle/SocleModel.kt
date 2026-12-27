package app.socle

import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.socle.audio.PlaybackService
import app.socle.audio.SpotifyProbe
import app.socle.audio.SystemAudio
import app.socle.data.Guests
import app.socle.data.Playlist
import app.socle.data.Playlists
import app.socle.data.Presets
import app.socle.data.Profile
import app.socle.data.SavedQueue
import app.socle.data.Settings
import app.socle.data.Source
import app.socle.data.Track
import app.socle.party.Guard
import app.socle.party.Kiosk
import app.socle.party.PartyLock
import app.socle.spotify.Item
import app.socle.spotify.SpotifyControl
import app.socle.spotify.SpotifyListener
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Relie l'interface au lecteur, au son du téléphone et au verrouillage. */
class SocleModel(app: Application) : AndroidViewModel(app), SocleActions, Player.Listener {
    private val socle = app as SocleApplication
    private val store = socle.store
    val covers = socle.covers
    val probe = socle.probe
    val state = SocleState()
    private val party = PartyLock(store.party) { store.party = it }

    /** L'écran affiché, le temps qu'il est visible. */
    var activity: Activity? = null
    var pickers: Pickers? = null

    private val spotify = SpotifyControl(app, state.spotify, viewModelScope, ::say, ::readSpotify)
    private val audio = SystemAudio(app, { state.volume = it }, { state.output = it })
    private val future: ListenableFuture<MediaController>
    private var player: MediaController? = null
    private var libraryReady = false
    private var failures = 0
    private data class EqStep(val eq: List<Float>, val preset: String, val auto: Boolean)
    private val history = ArrayDeque<EqStep>()

    init {
        state.settings = store.settings
        socle.onSpotify = state.onSpotify
        state.locked = party.locked
        state.hasCode = party.hasCode
        applyGuard()
        applySound()
        covers.spotify = spotify::image
        audio.start()
        applyCap()
        future = MediaController.Builder(app, SessionToken(app, ComponentName(app, PlaybackService::class.java))).buildAsync()
        future.addListener({
            runCatching { future.get() }
                .onSuccess { c ->
                    player = c
                    c.addListener(this)
                    applyModes()
                    readQueue()
                    readPlayback()
                    restoreQueue()
                }
                .onFailure { say("Le lecteur n'a pas pu démarrer") }
        }, app.mainExecutor)
        viewModelScope.launch {
            while (isActive) {
                delay(250)
                if (state.onSpotify) state.spotify.now?.let { state.positionMs = it.position() }
                else player?.takeIf { it.isPlaying }?.let(::readPosition)
                if (state.locked) state.pinned = Kiosk.pinned(app)
                state.guarded = Guard.on
            }
        }
        refresh()
    }

    override fun onCleared() {
        saveQueue()
        covers.spotify = null
        spotify.stop()
        audio.stop()
        MediaController.releaseFuture(future)
    }

    // ---- Réglages gardés

    private fun edit(change: (Settings) -> Settings) {
        state.settings = change(state.settings)
        store.settings = state.settings
        socle.onSpotify = state.onSpotify
    }

    override fun show(screen: Screen) {
        if (state.locked) when {
            screen == Screen.PARTY -> return ask(PinMode.OUT)
            screen == Screen.SETTINGS || screen == Screen.SPOTIFY || screen == Screen.LINK -> return say("Réglages réservés à l'hôte")
            screen == Screen.SOUND && !state.settings.guests.eq -> return say("L'hôte a bloqué l'égaliseur")
        }
        state.screen = screen
        if (screen != Screen.SPOTIFY) probe.endTest()
        if (screen == Screen.PARTY) state.mayBlockNotifications = Kiosk.mayBlockNotifications(socle)
    }

    override fun visual(on: Boolean) { state.visual = on }

    override fun say(message: String) {
        state.toast = message
        state.toastKey += 1
    }

    // ---- Fichiers du téléphone

    private var scan: Job? = null

    /** À chaque retour dans l'appli : autorisations, nouveaux fichiers, épinglage. */
    fun refresh() {
        state.allowed = socle.library.allowed()
        state.mayBlockNotifications = Kiosk.mayBlockNotifications(socle)
        state.volume = audio.percent()
        if (state.onSpotify) spotify.start(clientId) else spotify.look()
        applySound()
        if (scan?.isActive == true) return
        scan = viewModelScope.launch {
            state.scanning = !libraryReady
            state.library = withContext(Dispatchers.IO) {
                runCatching { socle.library.scan() }.getOrDefault(emptyList())
            }
            state.scanning = false
            libraryReady = true
            readQueue()
            restoreQueue()
        }
    }

    override fun askPermission() { pickers?.permission() }

    override fun addFiles() { if (!refuseChoice()) pickers?.audio() }

    fun filesPicked(uris: List<Uri>) {
        val good = uris.filter { it.isUsable() }
        if (good.isEmpty()) return
        viewModelScope.launch {
            val tracks = withContext(Dispatchers.IO) { good.map { socle.library.describe(it) } }
            edit { it.copy(added = Playlists.merge(tracks, it.added)) }
            val p = player ?: return@launch
            val at = p.mediaItemCount
            p.addMediaItems(tracks.map(::item))
            p.seekTo(at, 0)
            start(p)
        }
    }

    override fun toggleClip() {
        if (state.onSpotify) return
        val t = state.track ?: return
        if (state.clip != null) edit { it.copy(clips = it.clips - t.id) } else pickers?.video()
    }

    fun clipPicked(uri: Uri) {
        val t = state.track ?: return
        socle.library.keep(uri)
        edit { it.copy(clips = it.clips + (t.id to uri.toString())) }
    }

    override fun clipFailed() {
        val t = state.track ?: return
        if (state.clip == null) return
        edit { it.copy(clips = it.clips - t.id) }
        say("Cette vidéo ne peut pas être lue")
    }

    // ---- Lecture

    private fun item(t: Track) = MediaItem.Builder()
        .setMediaId(t.id)
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(t.title).setArtist(t.artist).setAlbumTitle(t.album)
                .setGenre(t.genre).setDurationMs(t.durationMs.takeIf { it > 0 })
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC).setIsPlayable(true).setIsBrowsable(false).build()
        )
        .build()

    private fun start(p: Player) {
        if (p.playbackState == Player.STATE_IDLE) p.prepare()
        p.play()
    }

    private fun restoreQueue() {
        val p = player ?: return
        if (!libraryReady || p.mediaItemCount > 0) return
        val all = Playlists.merge(state.library, state.settings.added)
        if (all.isEmpty()) return
        val byId = all.associateBy { it.id }
        val saved = store.queue
        val kept = saved.ids.mapNotNull { byId[it] }
        if (kept.isEmpty()) {
            edit { it.copy(playlistId = Playlists.ALL, playlistName = "Tous tes titres") }
            p.setMediaItems(all.map(::item))
        } else {
            val current = saved.ids.getOrNull(saved.index)
            val at = kept.indexOfFirst { it.id == current }
            p.setMediaItems(kept.map(::item), at.coerceAtLeast(0), if (at >= 0) saved.positionMs else 0)
        }
        p.prepare()
    }

    fun saveQueue() {
        val p = player ?: return
        if (state.queue.isEmpty()) return
        store.queue = SavedQueue(state.queue.map { it.id }, state.index, p.currentPosition.coerceAtLeast(0))
    }

    private fun readQueue() {
        val p = player ?: return
        val byId = Playlists.merge(state.library, state.settings.added).associateBy { it.id }
        state.queue = List(p.mediaItemCount) { i ->
            val m = p.getMediaItemAt(i)
            byId[m.mediaId] ?: m.mediaMetadata.let {
                Track(
                    m.mediaId, it.title?.toString() ?: "Sans titre", it.artist?.toString() ?: "Artiste inconnu",
                    it.durationMs ?: 0, it.genre?.toString(),
                )
            }
        }
        state.index = p.currentMediaItemIndex
    }

    private fun readPlayback() {
        val p = player ?: return
        if (state.onSpotify) return
        // « En lecture » dès l'appui, même pendant le court chargement du fichier.
        state.playing = p.playWhenReady && p.playbackState != Player.STATE_ENDED && p.playbackState != Player.STATE_IDLE &&
            p.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE
        readPosition(p)
    }

    private fun readPosition(p: Player) {
        state.durationMs = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: state.track?.durationMs ?: 0
        state.positionMs = p.currentPosition.coerceAtLeast(0)
    }

    override fun onEvents(player: Player, events: Player.Events) {
        if (events.contains(Player.EVENT_TIMELINE_CHANGED)) readQueue()
        if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) {
            state.index = player.currentMediaItemIndex
            followGenre()
        }
        readPlayback()
        if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_PLAY_WHEN_READY_CHANGED)) {
            saveQueue()
        }
        if (player.isPlaying) failures = 0
    }

    override fun onPlayerError(error: PlaybackException) {
        val p = player ?: return
        val name = state.track?.title
        say(if (name != null) "« $name » ne peut pas être lu" else "Ce fichier ne peut pas être lu")
        // On passe au suivant, sans tourner en rond si aucun fichier ne marche.
        failures++
        if (p.playWhenReady && failures < minOf(p.mediaItemCount, 10)) {
            jumpNext(p)
            p.prepare()
        } else {
            p.pause()
        }
    }

    private fun applyModes() {
        val p = player ?: return
        p.shuffleModeEnabled = state.settings.shuffle
        // Sans « répéter ce morceau », la file reprend au début, comme dans la maquette.
        p.repeatMode = if (state.settings.repeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_ALL
    }

    override fun playPause() {
        if (state.onSpotify) return spotify.playPause()
        val p = player ?: return
        if (p.mediaItemCount == 0) return show(Screen.QUEUE)
        if (state.playing) p.pause() else start(p)
    }

    private fun jumpNext(p: Player) {
        if (p.hasNextMediaItem()) p.seekToNextMediaItem() else p.seekTo(0, 0)
    }

    override fun next() {
        if (refuseChoice()) return
        if (state.onSpotify) return spotify.next()
        val p = player ?: return
        if (p.mediaItemCount == 0) return
        jumpNext(p)
    }

    override fun previous() {
        if (refuseChoice()) return
        if (state.onSpotify) return spotify.previous()
        val p = player ?: return
        if (p.mediaItemCount == 0) return
        when {
            p.currentPosition > 4000 -> p.seekTo(0)
            p.hasPreviousMediaItem() -> p.seekToPreviousMediaItem()
            else -> p.seekTo(p.mediaItemCount - 1, 0)
        }
    }

    override fun seek(ms: Long) {
        if (state.skipBlocked) return
        state.positionMs = ms
        if (state.onSpotify) spotify.seek(ms) else player?.seekTo(ms)
    }

    override fun shuffle() {
        if (refuseChoice()) return
        if (state.onSpotify) return spotify.shuffle()
        edit { it.copy(shuffle = !it.shuffle) }
        applyModes()
    }

    override fun repeat() {
        if (refuseChoice()) return
        if (state.onSpotify) return spotify.repeat()
        edit { it.copy(repeatOne = !it.repeatOne) }
        applyModes()
    }

    override fun volume(percent: Int) {
        audio.set(percent)
        state.volume = audio.percent()
    }

    private fun refuseChoice(): Boolean {
        if (state.skipBlocked) say("L'hôte a bloqué le choix des morceaux")
        return state.skipBlocked
    }

    override fun jump(index: Int) {
        val p = player ?: return
        if (refuseChoice() || index !in 0 until p.mediaItemCount) return
        p.seekTo(index, 0)
        start(p)
    }

    override fun playNow(track: Track) {
        val p = player ?: return
        if (refuseChoice()) return
        val at = if (p.mediaItemCount == 0) 0 else p.currentMediaItemIndex + 1
        p.addMediaItem(at, item(track))
        p.seekTo(at, 0)
        start(p)
    }

    override fun enqueue(track: Track) {
        val p = player ?: return
        if (refuseChoice()) return
        p.addMediaItem(item(track))
        if (p.playbackState == Player.STATE_IDLE) p.prepare()
        say("Ajouté à la file")
    }

    override fun open(playlist: Playlist) {
        val p = player ?: return
        if (refuseChoice()) return
        edit { it.copy(playlistId = playlist.id, playlistName = playlist.name) }
        val first = if (state.settings.shuffle) playlist.tracks.indices.random() else 0
        p.setMediaItems(playlist.tracks.map(::item), first, 0)
        start(p)
    }

    // ---- Son

    private fun applySound() {
        socle.eq.settings = state.sound
        probe.follow(state.sound.takeIf { state.onSpotify })
    }

    private fun editSound(change: (Settings) -> Settings) { edit(change); applySound() }

    private fun followGenre() {
        if (!state.settings.auto || state.onSpotify) return
        val g = Presets.genres.find { it.name == state.track?.genre } ?: return
        editSound { it.copy(eq = g.gains, preset = g.name) }
    }

    override fun markEq() {
        state.settings.run { history.addLast(EqStep(eq, preset, auto)) }
        if (history.size > 40) history.removeFirst()
        state.canUndo = true
    }

    override fun undo() {
        val h = history.removeLastOrNull() ?: return
        editSound { it.copy(eq = h.eq, preset = h.preset, auto = h.auto) }
        state.canUndo = history.isNotEmpty()
    }

    override fun eqOn() = editSound { it.copy(eqOn = !it.eqOn) }
    override fun eqTab(genres: Boolean) = edit { it.copy(genresTab = genres) }
    override fun eqFine(fine: Boolean) = edit { it.copy(fine = fine) }
    override fun bassOn() = editSound { it.copy(bassOn = !it.bassOn) }
    override fun bass(value: Int) = editSound { it.copy(bass = value.coerceIn(1, 10)) }

    override fun preset(name: String) {
        val p = (Presets.profiles + Presets.genres + state.settings.mine).find { it.name == name } ?: return
        markEq()
        editSound { it.copy(eq = p.gains, preset = p.name, auto = false, eqOn = true) }
    }

    override fun autoGenre() {
        if (state.onSpotify) return say("Spotify ne donne pas le genre des morceaux : choisis-le ici")
        markEq()
        val on = !state.settings.auto
        editSound { it.copy(auto = on, eqOn = true) }
        followGenre()
        say(
            when {
                !on -> "Genre automatique désactivé"
                state.track?.genre != null -> "L'égaliseur suit le genre de chaque morceau"
                else -> "Genre inconnu pour ce morceau, réglage conservé"
            }
        )
    }

    override fun setBands(bands: List<Int>, value: Float) =
        editSound { it.copy(eq = moveBands(it.eq, bands, value), preset = "", auto = false, eqOn = true) }

    override fun saveProfile(name: String): Boolean {
        val n = name.trim().take(24)
        if (n.isEmpty()) return false
        if ((Presets.profiles + Presets.genres).any { it.name.equals(n, true) }) {
            say("Ce nom est déjà pris")
            return false
        }
        edit { s -> s.copy(mine = s.mine.filter { it.name != n } + Profile(n, s.eq), preset = n, genresTab = false) }
        say("Profil enregistré")
        return true
    }

    override fun deleteProfile() = edit { s -> s.copy(mine = s.mine.filter { it.name != s.preset }, preset = "") }

    // ---- Soirée

    override fun guests(change: (Guests) -> Guests) = edit { it.copy(guests = change(it.guests)) }

    override fun maxVolume(percent: Int) = edit { it.copy(maxVolume = percent) }

    private fun applyCap() { audio.cap = if (state.locked) state.settings.maxVolume else 100 }

    override fun allowNotificationBlock() =
        launch(Intent(AndroidSettings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), "Cherche « Accès Ne pas déranger » dans les réglages du téléphone")

    override fun openSecuritySettings() =
        launch(Intent(AndroidSettings.ACTION_SECURITY_SETTINGS), "Ouvre les réglages de sécurité du téléphone")

    override fun openGuardSettings() =
        launch(Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS), "Ouvre les réglages d'accessibilité du téléphone")

    override fun openAppPage() = launch(
        Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", socle.packageName, null)),
        "Ouvre la fiche de Socle dans les réglages du téléphone",
    )

    /** Page propre à Xiaomi ; à défaut, la fiche de l'appli y mène. */
    override fun openWindowPermission() {
        val i = Intent("miui.intent.action.APP_PERM_EDITOR").putExtra("extra_pkgname", socle.packageName)
        if (runCatching { activity!!.startActivity(i) }.isFailure) openAppPage()
    }

    private fun applyGuard() { Guard.active = state.locked && !state.settings.guests.exit }

    private fun launch(i: Intent, otherwise: String) {
        runCatching { activity!!.startActivity(i) }.onFailure { say(otherwise) }
    }

    private var first = ""
    private var lockAfterCode = false
    private var pinJob: Job? = null

    private fun ask(mode: PinMode, message: String = "") {
        state.pinTyped = ""
        state.pinMessage = message
        state.pinMode = mode
    }

    private fun closePin() {
        state.pinMode = null
        state.pinTyped = ""
        first = ""
    }

    override fun lock() {
        if (party.hasCode) return doLock()
        lockAfterCode = true
        ask(PinMode.NEW, "Quatre chiffres, demandés pour finir la soirée.")
    }

    override fun changeCode() { lockAfterCode = false; ask(PinMode.NEW) }

    override fun key(k: String) {
        when (k) {
            "Annuler" -> return closePin()
            "Effacer" -> { state.pinTyped = state.pinTyped.dropLast(1); return }
        }
        if (state.pinMode == PinMode.OUT && party.waitSeconds() > 0) return countdown()
        if (state.pinTyped.length > 3 || pinJob?.isActive == true) return
        state.pinTyped += k
        if (state.pinTyped.length == 4) pinJob = viewModelScope.launch { delay(140); check() }
    }

    private var countdownJob: Job? = null

    private fun countdown() {
        if (countdownJob?.isActive == true) return
        countdownJob = viewModelScope.launch {
            while (state.pinMode == PinMode.OUT) {
                val s = party.waitSeconds()
                if (s == 0) { state.pinMessage = "Tu peux réessayer"; break }
                state.pinMessage = "Encore $s s à attendre"
                delay(500)
            }
        }
    }

    private suspend fun check() {
        val typed = state.pinTyped
        if (typed.length < 4) return
        when (state.pinMode) {
            PinMode.NEW -> { first = typed; ask(PinMode.CONFIRM) }
            PinMode.CONFIRM ->
                if (typed != first) {
                    ask(PinMode.NEW, "Les deux codes sont différents, recommence.")
                    state.pinShake++
                } else {
                    withContext(Dispatchers.Default) { party.setCode(typed) }
                    state.hasCode = true
                    closePin()
                    if (lockAfterCode) doLock() else say("Code changé")
                    lockAfterCode = false
                }
            PinMode.OUT -> when (withContext(Dispatchers.Default) { party.tryUnlock(typed) }) {
                PartyLock.Result.OPEN -> endParty()
                PartyLock.Result.WRONG -> { wrong(); state.pinMessage = "Code incorrect" }
                PartyLock.Result.WAIT -> {
                    wrong()
                    state.pinMessage = "Cinq essais ratés, attends 30 secondes."
                    delay(1500)
                    countdown()
                }
            }
            null -> Unit
        }
    }

    private fun wrong() { state.pinShake++; state.pinTyped = "" }

    private fun doLock() {
        val g = state.settings.guests
        val before = if (g.dnd) Kiosk.silence(socle) else 0
        party.lock(before)
        state.locked = true
        applyCap()
        state.screen = Screen.PLAY
        probe.endTest()
        val a = activity
        Guard.armed = g.exit || a == null
        if (!g.exit && a != null) Kiosk.pin(a)
        applyGuard()
        val warning = if (g.dnd && before == 0) "Soirée lancée, mais les notifications ne sont pas bloquées : autorisation manquante" else null
        when {
            warning != null -> say(warning)
            g.exit -> say("Mode soirée activé")
        }
        if (!g.exit) watchPin(quiet = warning != null)
    }

    /** Android demande une confirmation : on vérifie ce qui a été répondu avant d'annoncer quoi que ce soit. */
    private fun watchPin(quiet: Boolean = false) {
        viewModelScope.launch {
            repeat(40) {
                if (!state.locked) return@launch
                if (Kiosk.pinned(socle)) {
                    Guard.armed = true
                    if (!quiet) say(if (Guard.on) "Mode soirée activé, sorties bloquées" else "Socle est épinglé à l'écran")
                    return@launch
                }
                delay(500)
            }
            Guard.armed = true
            if (state.locked && !Guard.on) say("Épinglage non confirmé : on peut encore sortir de Socle")
        }
    }

    private fun endParty() {
        val before = party.state.previousFilter
        Guard.active = false
        activity?.let(Kiosk::unpin)
        Kiosk.restore(socle, before)
        state.locked = false
        state.pinned = false
        applyCap()
        closePin()
        state.screen = Screen.PARTY
        say("Soirée terminée")
    }

    /** Si quelqu'un a retiré l'épinglage puis revient, on le redemande ; avec la garde, c'est inutile. */
    fun resumed() {
        refresh()
        if (state.locked && !state.settings.guests.exit && !Guard.on) activity?.let {
            if (!Kiosk.pinned(it)) { Kiosk.pin(it); watchPin() }
        }
    }

    // ---- Réglages

    override fun color(hex: String) = edit { it.copy(color = hex, theme = "") }
    override fun theme(name: String) = edit { s ->
        s.copy(theme = name, color = app.socle.ui.Themes.find { it.name == name }!!.accent)
    }

    // ---- Spotify

    private val clientId get() = state.settings.spotifyClientId.ifEmpty { BuildConfig.SPOTIFY_CLIENT_ID }

    override fun source(source: Source) {
        if (source == state.settings.source) return
        if (source == Source.SPOTIFY) {
            player?.pause()
            edit { it.copy(source = source) }
            state.playing = false
            state.positionMs = 0
            state.durationMs = 0
            spotify.start(clientId)
        } else {
            spotify.pause()
            spotify.stop()
            edit { it.copy(source = source) }
            readPlayback()
        }
        applySound()
    }

    private fun readSpotify() {
        if (!state.onSpotify) return
        val now = state.spotify.now
        state.playing = now?.playing == true
        state.durationMs = now?.track?.durationMs ?: 0
        state.positionMs = now?.position() ?: 0
    }

    private fun refuseExit(): Boolean {
        if (state.exitBlocked) say("Sortie bloquée par l'hôte")
        return state.exitBlocked
    }

    override fun searchSpotify(query: String) {
        if (refuseExit() || refuseChoice()) return
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:" + Uri.encode(query.trim()))).setPackage(SpotifyProbe.SPOTIFY)
        launch(i, "Spotify ne s'est pas ouvert")
    }

    override fun allowSpotifyControl() {
        val name = ComponentName(socle, SpotifyListener::class.java).flattenToString()
        val direct = Intent("android.settings.NOTIFICATION_LISTENER_DETAIL_SETTINGS")
            .putExtra("android.provider.extra.NOTIFICATION_LISTENER_COMPONENT_NAME", name)
        if (runCatching { activity!!.startActivity(direct) }.isFailure)
            launch(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS), "Cherche « Accès aux notifications » dans les réglages du téléphone")
    }

    override fun connectSpotify(clientId: String) {
        val id = clientId.trim()
        if (!Regex("[0-9a-fA-F]{32}").matches(id)) return say("L'identifiant fait 32 caractères, chiffres et lettres de a à f")
        edit { it.copy(spotifyClientId = id) }
        spotify.connect(id, ask = true)
    }

    override fun disconnectSpotify() {
        edit { it.copy(spotifyClientId = "") }
        spotify.stop()
        if (state.onSpotify) spotify.start(this.clientId)
    }

    override fun copy(what: String, text: String) {
        socle.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(what, text))
        say("$what : copié")
    }

    override fun reloadSpotify() = spotify.load()
    override fun openItem(item: Item) { if (!refuseChoice()) spotify.open(item) }
    override fun closeItem() = spotify.closeItem()
    override fun playOpened() { if (!refuseChoice()) spotify.playAll() }
    override fun playOpenedAt(index: Int) { if (!refuseChoice()) spotify.playAt(index) }
    override fun enqueueItem(item: Item) { if (!refuseChoice()) { spotify.enqueue(item); say("Ajouté à la file de Spotify") } }

    // ---- Test Spotify

    override fun openSpotify() {
        if (refuseExit()) return
        player?.pause()
        val i = socle.packageManager.getLaunchIntentForPackage(SpotifyProbe.SPOTIFY)
            ?: return say("Spotify n'est pas installé")
        launch(i, "Spotify ne s'est pas ouvert")
    }

    override fun openSystemEqualizer() {
        val i = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
            .putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, probe.spotifySession ?: 0)
        // Android exige « ForResult » pour que l'égaliseur sache quelle appli l'appelle.
        runCatching { activity!!.startActivityForResult(i, 1) }
            .onFailure { say("Ce téléphone n'a pas d'égaliseur à ouvrir") }
    }

    override fun copyReport() {
        socle.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("Test Spotify", probe.report()))
        say("Rapport copié, colle-le dans ta réponse")
    }
}

/** Déplace un groupe de bandes : au demi-décibel près, entre -12 et +12, en gardant la forme de la courbe. */
fun moveBands(eq: List<Float>, bands: List<Int>, value: Float): List<Float> {
    val target = (value.coerceIn(-12f, 12f) * 2).roundToInt() / 2f
    val d = target - bands.map { eq[it] }.average().toFloat()
    return eq.mapIndexed { i, v ->
        if (i in bands) ((v + d).coerceIn(-12f, 12f) * 2).roundToInt() / 2f else v
    }
}
