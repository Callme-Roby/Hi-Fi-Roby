package app.socle.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/** Branche [EqChain] dans le lecteur de fichiers : le son passe ici avant d'aller à l'enceinte. */
class EqProcessor : BaseAudioProcessor() {
    @Volatile var settings = SoundSettings()

    private var chain: EqChain? = null
    private var buffer = DoubleArray(0)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        chain = EqChain(inputAudioFormat.sampleRate, inputAudioFormat.channelCount)
            .also { it.apply(settings, instantly = true) }
    }

    override fun onReset() { chain = null }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val c = chain ?: return
        val n = inputBuffer.remaining() / 2
        if (n == 0) return
        if (buffer.size < n) buffer = DoubleArray(n)
        val out = replaceOutputBuffer(n * 2)
        for (i in 0 until n) buffer[i] = inputBuffer.getShort() / 32768.0
        c.apply(settings)
        c.process(buffer, n / inputAudioFormat.channelCount)
        for (i in 0 until n) out.putShort((buffer[i] * 32768).roundToInt().coerceIn(-32768, 32767).toShort())
        out.flip()
    }
}
