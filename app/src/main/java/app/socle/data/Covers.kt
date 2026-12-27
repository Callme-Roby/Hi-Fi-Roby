package app.socle.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext

/** Charge les pochettes contenues dans les fichiers. */
class Covers(private val context: Context) {
    private val cache = object : LruCache<String, Bitmap>(48 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount / 1024 + 1
    }
    private val none = LruCache<String, Boolean>(4000)

    // Peu de lectures à la fois, pour que le défilement reste fluide.
    @OptIn(ExperimentalCoroutinesApi::class)
    private val io: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(3)

    private fun key(id: String, large: Boolean) = if (large) "g:$id" else "p:$id"

    fun cached(id: String, large: Boolean): Bitmap? = cache.get(key(id, large))

    /** Pour les captures de test. */
    fun put(id: String, b: Bitmap) {
        cache.put(key(id, true), b)
        cache.put(key(id, false), b)
    }

    /** Où demander les pochettes de Spotify. */
    var spotify: (suspend (String, Boolean) -> Bitmap?)? = null

    suspend fun load(id: String, large: Boolean): Bitmap? {
        cached(id, large)?.let { return it }
        if (id.startsWith("spotify:")) return spotify?.invoke(id, large)?.also { cache.put(key(id, large), it) }
        if (none.get(id) == true) return null
        return withContext(io) {
            val b = if (large) embedded(id, 1080) else thumbnail(id) ?: embedded(id, 192)
            if (b == null) none.put(id, true) else cache.put(key(id, large), b)
            b
        }
    }

    private fun thumbnail(id: String): Bitmap? {
        if (Build.VERSION.SDK_INT < 29) return null
        return runCatching { context.contentResolver.loadThumbnail(Uri.parse(id), Size(192, 192), null) }.getOrNull()
    }

    private fun embedded(id: String, target: Int): Bitmap? {
        val m = MediaMetadataRetriever()
        return try {
            m.setDataSource(context, Uri.parse(id))
            val bytes = m.embeddedPicture
            if (bytes == null) {
                // Certains albums n'ont qu'une image à côté des fichiers : Android sait la retrouver.
                if (target > 192 && Build.VERSION.SDK_INT >= 29) runCatching {
                    context.contentResolver.loadThumbnail(Uri.parse(id), Size(target, target), null)
                }.getOrNull() else null
            } else {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
                var s = 1
                while (minOf(o.outWidth, o.outHeight) / (s * 2) >= target) s *= 2
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = s })
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { m.release() }
        }
    }
}
