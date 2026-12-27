package app.socle.data

import kotlinx.serialization.Serializable

/** Un morceau du téléphone. [id] est l'adresse Android du fichier (content://…). */
@Serializable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long = 0,
    /** L'un des dix genres de Socle, ou null si le fichier n'en dit rien. */
    val genre: String? = null,
    val album: String? = null,
    val albumId: Long = 0,
    val addedAt: Long = 0,
    /** Adresse de la pochette si ce n'est pas celle du morceau (Spotify). */
    val cover: String? = null,
) {
    val image get() = cover ?: id
}

data class Playlist(val id: String, val name: String, val tracks: List<Track>)

object Playlists {
    const val ALL = "tout"

    /**
     * Android n'a plus de playlists communes à toutes les applis.
     * Socle en construit à partir de tes fichiers : tout, récents, ajoutés à la main, genres, albums.
     */
    fun from(library: List<Track>, added: List<Track>): List<Playlist> {
        val all = merge(library, added)
        if (all.isEmpty()) return emptyList()
        return buildList {
            add(Playlist(ALL, "Tous tes titres", all))
            if (added.isNotEmpty()) add(Playlist("ajouts", "Ma musique", added))
            if (library.size > 20) {
                add(Playlist("recents", "Ajouts récents", library.sortedByDescending { it.addedAt }.take(50)))
            }
            for (g in Presets.genres) {
                val l = all.filter { it.genre == g.name }
                if (l.size >= 4) add(Playlist("genre:${g.name}", g.name, l))
            }
            library.filter { it.album != null }.groupBy { it.albumId }.values
                .filter { it.size >= 2 }
                .sortedBy { flat(it.first().album!!) }
                .forEach { add(Playlist("album:${it.first().albumId}", it.first().album!!, it)) }
        }
    }

    fun merge(library: List<Track>, added: List<Track>): List<Track> =
        (library + added).distinctBy { it.id }

    fun search(all: List<Track>, query: String, max: Int = 30): List<Track> {
        val words = flat(query.trim()).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return all.asSequence()
            .filter { t ->
                val hay = flat("${t.title} ${t.artist} ${t.album.orEmpty()} ${t.genre.orEmpty()}")
                words.all { it in hay }
            }
            .take(max).toList()
    }
}

/** 72 000 ms devient « 1:12 ». */
fun clock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}
