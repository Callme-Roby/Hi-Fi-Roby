package app.socle.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

/** Où sort le son. */
data class Output(val name: String, val bluetooth: Boolean)

/** Volume du téléphone et nom de l'enceinte. Le curseur de Socle et les touches du téléphone règlent la même chose. */
class SystemAudio(
    private val context: Context,
    private val onVolume: (Int) -> Unit,
    private val onOutput: (Output) -> Unit,
) {
    private val am = context.getSystemService(AudioManager::class.java)
    private val max get() = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)

    /** Volume à ne pas dépasser, en %. */
    var cap = 100
        set(v) { field = v; clamp() }

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { clamp(); onVolume(percent()) }
    }
    private val devices = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(a: Array<out AudioDeviceInfo>) = refresh()
        override fun onAudioDevicesRemoved(a: Array<out AudioDeviceInfo>) = refresh()
    }

    fun start() {
        // Diffusion du système : aucune autre appli ne peut l'envoyer ici.
        ContextCompat.registerReceiver(
            context, volumeReceiver, IntentFilter("android.media.VOLUME_CHANGED_ACTION"),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        am.registerAudioDeviceCallback(devices, Handler(Looper.getMainLooper()))
        refresh()
    }

    fun stop() {
        context.unregisterReceiver(volumeReceiver)
        am.unregisterAudioDeviceCallback(devices)
    }

    fun percent() = (am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / max).roundToInt()

    fun set(percent: Int) {
        val p = percent.coerceIn(0, cap)
        var step = (p * max / 100f).roundToInt()
        if (p > 0 && step == 0) step = 1
        runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, minOf(step, capStep()), 0) }
    }

    private fun capStep() = if (cap >= 100) max else (cap * max / 100).coerceAtLeast(1)

    private fun clamp() {
        if (am.getStreamVolume(AudioManager.STREAM_MUSIC) > capStep()) {
            runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, capStep(), 0) }
        }
    }

    private fun refresh() {
        onVolume(percent())
        val all = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val bt = all.firstOrNull { it.type in BLUETOOTH }
        val wired = all.firstOrNull { it.type in WIRED }
        onOutput(
            when {
                bt != null -> Output(bt.productName?.toString().orEmpty().ifBlank { "Bluetooth" }, true)
                wired != null -> Output("Prise filaire", false)
                else -> Output("Téléphone", false)
            }
        )
    }

    private companion object {
        // 26 et 27 : casque et enceinte Bluetooth LE (Android 12 et plus).
        val BLUETOOTH = setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, 26, 27)
        val WIRED = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_AUX_LINE,
        )
    }
}
