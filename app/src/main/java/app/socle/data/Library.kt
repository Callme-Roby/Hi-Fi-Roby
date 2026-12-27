package app.socle.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns

/** Trouve les fichiers audio du téléphone. */
class Library(private val context: Context) {

    val permission: String =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    fun allowed() = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    fun scan(): List<Track> {
        if (!allowed()) return emptyList()
        val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val columns = mutableListOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DATE_ADDED,
        )
        val inline = Build.VERSION.SDK_INT >= 30
        if (inline) columns += MediaStore.Audio.Media.GENRE
        val genres = if (inline) emptyMap() else genresBefore30()
        val out = ArrayList<Track>()
        context.contentResolver.query(
            base, columns.toTypedArray(), "${MediaStore.Audio.Media.IS_MUSIC} != 0", null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE",
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                out += Track(
                    id = ContentUris.withAppendedId(base, id).toString(),
                    title = c.getString(1).orEmpty().ifBlank { "Sans titre" },
                    artist = artist(c.getString(2)),
                    durationMs = c.getLong(3),
                    album = c.getString(4)?.takeIf { it.isNotBlank() && it != MediaStore.UNKNOWN_STRING },
                    albumId = c.getLong(5),
                    addedAt = c.getLong(6),
                    genre = GenreMapper.map(if (inline) c.getString(7) else genres[id]),
                )
            }
        }
        return out
    }

    /** Avant Android 11, le genre se lit dans une table à part. */
    private fun genresBefore30(): Map<Long, String> {
        val out = HashMap<Long, String>()
        val r = context.contentResolver
        r.query(
            MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME), null, null, null,
        )?.use { g ->
            while (g.moveToNext()) {
                val name = g.getString(1) ?: continue
                r.query(
                    MediaStore.Audio.Genres.Members.getContentUri("external", g.getLong(0)),
                    arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID), null, null, null,
                )?.use { m -> while (m.moveToNext()) out[m.getLong(0)] = name }
            }
        }
        return out
    }

    /** Un fichier choisi à la main : on garde le droit de le relire plus tard. */
    fun describe(uri: Uri): Track {
        keep(uri)
        var name = "Sans titre"
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) name = it.getString(0).orEmpty().substringBeforeLast('.').ifBlank { name }
            }
        }
        val m = MediaMetadataRetriever()
        try {
            m.setDataSource(context, uri)
            fun get(k: Int) = m.extractMetadata(k)?.takeIf { it.isNotBlank() }
            return Track(
                id = uri.toString(),
                title = get(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: name,
                artist = artist(get(MediaMetadataRetriever.METADATA_KEY_ARTIST), "Ma musique"),
                durationMs = get(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0,
                genre = GenreMapper.map(get(MediaMetadataRetriever.METADATA_KEY_GENRE)),
                album = get(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                addedAt = System.currentTimeMillis() / 1000,
            )
        } catch (_: Exception) {
            return Track(uri.toString(), name, "Ma musique")
        } finally {
            m.release()
        }
    }

    fun keep(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun artist(s: String?, fallback: String = "Artiste inconnu") =
        s?.takeIf { it.isNotBlank() && it != MediaStore.UNKNOWN_STRING } ?: fallback
}
