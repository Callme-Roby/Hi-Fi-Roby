package app.socle.spotify

import android.content.Context
import android.graphics.Bitmap
import com.spotify.android.appremote.api.ConnectionParams
import com.spotify.android.appremote.api.Connector
import com.spotify.android.appremote.api.ContentApi
import com.spotify.android.appremote.api.SpotifyAppRemote
import com.spotify.android.appremote.api.error.AuthenticationFailedException
import com.spotify.android.appremote.api.error.CouldNotFindSpotifyApp
import com.spotify.android.appremote.api.error.NotLoggedInException
import com.spotify.android.appremote.api.error.OfflineModeException
import com.spotify.android.appremote.api.error.SpotifyConnectionTerminatedException
import com.spotify.android.appremote.api.error.SpotifyDisconnectedException
import com.spotify.android.appremote.api.error.UnsupportedFeatureVersionException
import com.spotify.android.appremote.api.error.UserNotAuthorizedException
import com.spotify.protocol.client.CallResult
import com.spotify.protocol.mappers.gson.GsonMapper
import com.spotify.protocol.types.Image
import com.spotify.protocol.types.ImageUri
import com.spotify.protocol.types.ListItem
import com.spotify.protocol.types.ListItems
import com.spotify.protocol.types.PlayerState
import com.spotify.protocol.types.Repeat
import app.socle.data.Track
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * La connexion officielle à l'appli Spotify. Elle seule dit si le compte est gratuit ou Premium,
 * et donne les playlists. Elle demande un identifiant créé sur le site développeur de Spotify.
 */
class SpotifyRemote(private val context: Context, private val events: Events) {
    interface Events {
        fun connected()
        /** [why] est null si c'est Socle qui a coupé. */
        fun disconnected(why: String?)
        fun account(account: Account)
        fun now(now: Now?)
        fun refused()
    }

    private var remote: SpotifyAppRemote? = null
    // Une réponse en retard, d'une connexion abandonnée, ne compte plus.
    private var attempt = 0

    /** [ask] : Spotify peut afficher sa page d'accord. */
    fun connect(clientId: String, ask: Boolean) {
        drop()
        val mine = attempt
        val params = ConnectionParams.Builder(clientId).setRedirectUri(REDIRECT).showAuthView(ask)
            .setJsonMapper(GsonMapper.create()).build()
        SpotifyAppRemote.connect(context, params, object : Connector.ConnectionListener {
            override fun onConnected(r: SpotifyAppRemote) {
                if (mine != attempt) return SpotifyAppRemote.disconnect(r)
                remote = r
                events.connected()
                r.userApi.subscribeToCapabilities().setEventCallback {
                    if (mine == attempt) events.account(if (it.canPlayOnDemand) Account.PREMIUM else Account.FREE)
                }
                r.playerApi.subscribeToPlayerState().setEventCallback { if (mine == attempt) events.now(now(it)) }
            }

            override fun onFailure(error: Throwable) {
                if (mine != attempt) return
                drop()
                events.disconnected(explain(error))
            }
        })
    }

    fun disconnect() { drop(); events.disconnected(null) }

    private fun drop() {
        attempt++
        remote?.let(SpotifyAppRemote::disconnect)
        remote = null
    }

    private fun run(call: (SpotifyAppRemote) -> CallResult<*>) {
        val r = remote ?: return
        call(r).setErrorCallback { events.refused() }
    }

    fun play() = run { it.playerApi.resume() }
    fun pause() = run { it.playerApi.pause() }
    fun next() = run { it.playerApi.skipNext() }
    fun previous() = run { it.playerApi.skipPrevious() }
    fun seek(ms: Long) = run { it.playerApi.seekTo(ms) }
    fun shuffle(on: Boolean) = run { it.playerApi.setShuffle(on) }
    fun repeatOne(on: Boolean) = run { it.playerApi.setRepeat(if (on) Repeat.ONE else Repeat.ALL) }
    fun playItem(i: Item) = run { it.contentApi.playContentItem(i.raw()) }
    fun playAt(list: Item, index: Int) = run { it.playerApi.skipToIndex(list.uri, index) }
    fun enqueue(i: Item) = run { it.playerApi.queue(i.uri) }

    private suspend fun <T> answer(ms: Long = 10_000, call: (SpotifyAppRemote) -> CallResult<T>): T? {
        val r = remote ?: return null
        return withTimeoutOrNull(ms) {
            suspendCancellableCoroutine { c ->
                call(r).setResultCallback { if (c.isActive) c.resume(it) }.setErrorCallback { if (c.isActive) c.resume(null) }
            }
        }
    }

    suspend fun image(uri: String, large: Boolean): Bitmap? =
        answer { it.imagesApi.getImage(ImageUri(uri), if (large) Image.Dimension.LARGE else Image.Dimension.THUMBNAIL) }

    /** Null : Spotify n'a pas répondu. */
    suspend fun shelves(): List<Shelf>? {
        val roots = answer { it.contentApi.getRecommendedContentItems(ContentApi.ContentType.DEFAULT) }?.list() ?: return null
        val loose = roots.filter { it.playable }
        return buildList {
            if (loose.isNotEmpty()) add(Shelf("Pour toi", loose))
            for (r in roots.filter { !it.playable && it.folder }.take(8)) {
                val inside = children(r, 20).orEmpty().filter { it.playable }
                if (inside.isNotEmpty()) add(Shelf(r.title, inside))
            }
        }
    }

    suspend fun children(i: Item, max: Int): List<Item>? = answer { it.contentApi.getChildrenOfItem(i.raw(), max, 0) }?.list()

    private fun ListItems.list() = items.orEmpty().filterNotNull().map {
        Item(it.id.orEmpty(), it.uri.orEmpty(), it.title.orEmpty(), it.subtitle.orEmpty(), it.imageUri?.raw?.takeIf(String::isNotEmpty), it.playable, it.hasChildren)
    }

    private fun Item.raw() = ListItem(id, uri, ImageUri(image.orEmpty()), title, subtitle, playable, folder)

    companion object {
        /** À déclarer à l'identique sur le site développeur de Spotify. */
        const val REDIRECT = "app.socle://spotify"

        internal fun now(p: PlayerState): Now? {
            val t = p.track ?: return null
            val o = p.playbackOptions
            val r = p.playbackRestrictions
            return Now(
                Track(
                    t.uri.orEmpty(), t.name.orEmpty(), t.artists.orEmpty().mapNotNull { it.name }.joinToString(", ").ifEmpty { t.artist?.name.orEmpty() },
                    t.duration, album = t.album?.name, cover = t.imageUri?.raw ?: "spotify:sans-image",
                ),
                playing = !p.isPaused, positionMs = p.playbackPosition,
                can = if (r == null) Can() else Can(r.canSkipNext, r.canSkipPrev, r.canSeek, r.canToggleShuffle, r.canRepeatTrack),
                shuffle = o?.isShuffling == true, repeatOne = o?.repeatMode == Repeat.ONE,
                speed = p.playbackSpeed.takeIf { it > 0 } ?: 1f,
            )
        }

        internal fun explain(e: Throwable): String = when (e) {
            is CouldNotFindSpotifyApp -> "Spotify n'est pas installé sur ce téléphone."
            is NotLoggedInException -> "Personne n'est connecté dans l'appli Spotify. Connecte-toi, puis réessaie."
            is UserNotAuthorizedException -> "Spotify n'a pas donné son accord. Touche « Connecter » et accepte."
            is AuthenticationFailedException ->
                "Spotify a refusé l'identifiant. Vérifie-le, ainsi que l'adresse, le nom et l'empreinte déclarés chez Spotify, " +
                    "et que le compte qui l'a créé est bien Premium."
            is OfflineModeException -> "Spotify est en mode hors connexion. Désactive-le, puis réessaie."
            is UnsupportedFeatureVersionException -> "Cette version de Spotify est trop ancienne. Mets-la à jour."
            is SpotifyDisconnectedException, is SpotifyConnectionTerminatedException -> "Spotify a coupé la connexion."
            else -> "Spotify n'a pas accepté la connexion : ${e.message ?: e.javaClass.simpleName}"
        }
    }
}
