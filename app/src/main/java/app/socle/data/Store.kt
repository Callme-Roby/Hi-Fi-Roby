package app.socle.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Ce que l'hôte autorise pendant la soirée. */
@Serializable
data class Guests(
    val skip: Boolean = true,
    val eq: Boolean = false,
    val exit: Boolean = false,
    val dnd: Boolean = true,
)

enum class Source { PHONE, SPOTIFY }

/** Tous les réglages gardés d'une fois sur l'autre. Valeurs de départ : celles de la maquette. */
@Serializable
data class Settings(
    val eq: List<Float> = Presets.profiles[0].gains,
    /** Nom du profil en cours, vide si le réglage est personnalisé. */
    val preset: String = Presets.profiles[0].name,
    val eqOn: Boolean = true,
    val bassOn: Boolean = false,
    val bass: Int = 5,
    val fine: Boolean = false,
    val mine: List<Profile> = emptyList(),
    val genresTab: Boolean = false,
    val auto: Boolean = false,
    val shuffle: Boolean = false,
    val repeatOne: Boolean = false,
    val color: String = "#f0a43c",
    val theme: String = "",
    val guests: Guests = Guests(),
    val maxVolume: Int = 75,
    /** D'où vient la musique : les fichiers du téléphone, ou l'appli Spotify. */
    val source: Source = Source.PHONE,
    /** Identifiant créé par l'hôte sur le site développeur de Spotify. Il ne quitte pas le téléphone. */
    val spotifyClientId: String = "",
    val playlistId: String = "",
    val playlistName: String = "",
    /** Fichiers ajoutés à la main, un par un. */
    val added: List<Track> = emptyList(),
    /** Boucle vidéo choisie pour un morceau : adresse du morceau vers adresse de la vidéo. */
    val clips: Map<String, String> = emptyMap(),
)

@Serializable
data class SavedQueue(val ids: List<String> = emptyList(), val index: Int = 0, val positionMs: Long = 0)

/** État de la soirée, gardé même si l'appli est fermée de force ou le téléphone redémarré. */
@Serializable
data class SavedParty(
    val salt: String = "",
    val hash: String = "",
    val locked: Boolean = false,
    val bad: Int = 0,
    val waitUntil: Long = 0,
    /** Mode « ne pas déranger » d'avant la soirée, à remettre à la fin. */
    val previousFilter: Int = 0,
)

class Store(context: Context) {
    private val prefs = context.getSharedPreferences("socle", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private inline fun <reified T> read(key: String, default: T): T =
        prefs.getString(key, null)?.let { runCatching { json.decodeFromString<T>(it) }.getOrNull() } ?: default

    var settings: Settings
        get() = read("reglages", Settings()).let { if (it.eq.size == 10) it else it.copy(eq = Settings().eq) }
        set(v) = prefs.edit { putString("reglages", json.encodeToString(v)) }

    var queue: SavedQueue
        get() = read("file", SavedQueue())
        set(v) = prefs.edit { putString("file", json.encodeToString(v)) }

    var party: SavedParty
        get() = read("soiree", SavedParty())
        // commit : l'état de verrouillage doit être écrit tout de suite.
        set(v) = prefs.edit(commit = true) { putString("soiree", json.encodeToString(v)) }
}
