package app.socle.visual

import android.content.Context
import android.graphics.Matrix
import android.net.Uri
import android.view.TextureView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import kotlin.math.max

/** Boucle vidéo choisie par Roby pour un morceau : muette, recadrée au carré. */
class ClipView(context: Context, private val onFailure: () -> Unit) : TextureView(context), Player.Listener {
    private val player = ExoPlayer.Builder(context).build().also {
        it.trackSelectionParameters = it.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
        it.repeatMode = Player.REPEAT_MODE_ONE
        it.addListener(this)
        it.setVideoTextureView(this)
    }
    private var size = VideoSize.UNKNOWN
    private var uri: String? = null

    fun show(uri: String, playing: Boolean) {
        if (uri != this.uri) {
            this.uri = uri
            player.setMediaItem(MediaItem.fromUri(Uri.parse(uri)))
            player.prepare()
        }
        player.playWhenReady = playing
    }

    fun release() = player.release()

    override fun onVideoSizeChanged(videoSize: VideoSize) { size = videoSize; fit() }
    override fun onPlayerError(error: PlaybackException) = onFailure()

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); fit() }

    private fun fit() {
        val w = width.toFloat(); val h = height.toFloat()
        val vw = size.width * size.pixelWidthHeightRatio; val vh = size.height.toFloat()
        if (w == 0f || h == 0f || vw == 0f || vh == 0f) return
        val k = max(w / vw, h / vh)
        setTransform(Matrix().apply { setScale(vw * k / w, vh * k / h, w / 2, h / 2) })
    }
}
