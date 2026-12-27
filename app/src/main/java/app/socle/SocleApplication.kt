package app.socle

import android.app.Application
import app.socle.audio.EqProcessor
import app.socle.audio.SpotifyProbe
import app.socle.data.Covers
import app.socle.data.Library
import app.socle.data.Store

class SocleApplication : Application() {
    val eq = EqProcessor()
    val store by lazy { Store(this) }
    val library by lazy { Library(this) }
    val covers by lazy { Covers(this) }
    val probe by lazy { SpotifyProbe(this) }

    /** Spotify est la source choisie : le lecteur de Socle se tait. */
    @Volatile var onSpotify = false

    override fun onCreate() {
        super.onCreate()
        // Écoute dès le lancement : Spotify n'annonce sa session qu'au moment où il l'ouvre.
        probe.listen()
    }
}
