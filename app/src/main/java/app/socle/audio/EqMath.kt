package app.socle.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Réglage de son complet, tel que l'écran Son le décrit. */
data class SoundSettings(
    val on: Boolean = false,
    val gains: List<Float> = List(10) { 0f },
    val bassOn: Boolean = false,
    val bass: Int = 0,
)

object EqMath {
    const val Q = 1.41
    const val SHELF_HZ = 100.0
    val centers = DoubleArray(10) { 31.25 * 2.0.pow(it) }

    /** Gain en dB à la fréquence [f]. Même formule que la courbe de la maquette. */
    fun response(s: SoundSettings, f: Double): Double {
        var g = 0.0
        if (s.on) s.gains.forEachIndexed { i, v ->
            if (v != 0f) {
                val a = 10.0.pow(v / 40.0)
                val x = f / centers[i] - centers[i] / f
                val n = x * x
                g += 10 * log10((n + (a / Q).pow(2)) / (n + (1 / (a * Q)).pow(2)))
            }
        }
        if (s.bassOn) {
            val a = 10.0.pow(s.bass / 40.0)
            val w = f / SHELF_HZ
            val r = sqrt(2.0) * sqrt(a)
            val n = (a - w * w).pow(2) + (r * w).pow(2)
            val d = (1 - a * w * w).pow(2) + (r * w).pow(2)
            g += 10 * log10(a * a * n / d)
        }
        return g
    }

    /** On baisse un peu l'ensemble quand un réglage pousse fort, pour éviter la saturation. */
    fun preampDb(s: SoundSettings): Double {
        var peak = 0.0
        for (i in 0 until 60) peak = max(peak, response(s, 25 * 2.0.pow(i / 6.0)))
        return -peak * .6
    }
}

/** Un filtre du second ordre, pour deux canaux ou plus. */
internal class Biquad(private val hz: Double, private val shelf: Boolean, channels: Int) {
    private var b0 = 1.0; private var b1 = 0.0; private var b2 = 0.0
    private var a1 = 0.0; private var a2 = 0.0
    private val s1 = DoubleArray(channels)
    private val s2 = DoubleArray(channels)
    private var gain = 0.0
    var idle = true
        private set

    fun set(gainDb: Double, rate: Int) {
        if (hz >= rate * .49) { idle = true; return }
        if (abs(gainDb - gain) < 1e-4) return
        gain = gainDb
        idle = false
        val a = 10.0.pow(gainDb / 40)
        val w = 2 * PI * hz / rate
        val c = cos(w)
        val a0: Double
        if (shelf) {
            val k = 2 * sqrt(a) * (sin(w) / 2 * sqrt(2.0))
            a0 = (a + 1) + (a - 1) * c + k
            b0 = a * ((a + 1) - (a - 1) * c + k) / a0
            b1 = 2 * a * ((a - 1) - (a + 1) * c) / a0
            b2 = a * ((a + 1) - (a - 1) * c - k) / a0
            a1 = -2 * ((a - 1) + (a + 1) * c) / a0
            a2 = ((a + 1) + (a - 1) * c - k) / a0
        } else {
            val al = sin(w) / (2 * EqMath.Q)
            a0 = 1 + al / a
            b0 = (1 + al * a) / a0
            b1 = -2 * c / a0
            b2 = (1 - al * a) / a0
            a1 = b1
            a2 = (1 - al / a) / a0
        }
    }

    /** À 0 dB le filtre ne change rien : une fois sa mémoire vidée, on peut le sauter sans craquement. */
    fun rest() {
        if (gain == 0.0 && s1.all { abs(it) < 1e-9 } && s2.all { abs(it) < 1e-9 }) idle = true
    }

    fun reset() { s1.fill(0.0); s2.fill(0.0) }

    fun run(x: Double, ch: Int): Double {
        val y = b0 * x + s1[ch]
        s1[ch] = b1 * x - a1 * y + s2[ch]
        s2[ch] = b2 * x - a2 * y
        return y
    }
}

/** Chaîne de la maquette : dix filtres, bass boost, puis limiteur. Travaille sur des valeurs entre -1 et 1. */
class EqChain(private val rate: Int, private val channels: Int) {
    private val bands = Array(10) { Biquad(EqMath.centers[it], false, channels) }
    private val shelf = Biquad(EqMath.SHELF_HZ, true, channels)
    private val now = DoubleArray(12)
    private val target = DoubleArray(12)
    private val glide = 1 - exp(-BLOCK / (rate * .03))
    private val release = 1 - exp(-1 / (rate * .15))
    private var reduction = 1.0
    private var applied: SoundSettings? = null

    fun apply(s: SoundSettings, instantly: Boolean = false) {
        if (s === applied) return
        for (i in 0 until 10) target[i] = if (s.on) s.gains[i].toDouble() else 0.0
        target[10] = if (s.bassOn) s.bass.toDouble() else 0.0
        target[11] = EqMath.preampDb(s)
        if (instantly) target.copyInto(now)
        applied = s
    }

    fun reset() { bands.forEach { it.reset() }; shelf.reset(); reduction = 1.0; target.copyInto(now) }

    /** [x] contient des échantillons entrelacés, [frames] instants. Modifié sur place. */
    fun process(x: DoubleArray, frames: Int) {
        var f = 0
        while (f < frames) {
            val end = minOf(f + BLOCK, frames)
            for (i in now.indices) {
                val d = target[i] - now[i]
                now[i] = if (abs(d) < .001) target[i] else now[i] + d * glide
            }
            for (i in 0 until 10) { bands[i].set(now[i], rate); bands[i].rest() }
            shelf.set(now[10], rate); shelf.rest()
            val pre = if (now[11] == 0.0) 1.0 else 10.0.pow(now[11] / 20)
            while (f < end) {
                var peak = 0.0
                for (c in 0 until channels) {
                    val k = f * channels + c
                    var v = x[k] * pre
                    for (b in bands) if (!b.idle) v = b.run(v, c)
                    if (!shelf.idle) v = shelf.run(v, c)
                    x[k] = v
                    peak = max(peak, abs(v))
                }
                // Limiteur : retient les crêtes, puis relâche en douceur.
                if (peak * reduction > 1) reduction = 1 / peak
                else if (reduction < 1) reduction = if (reduction > .99999) 1.0 else reduction + (1 - reduction) * release
                // Au relâchement, on ne doit pas repasser au-dessus de la limite.
                if (peak * reduction > 1) reduction = 1 / peak
                if (reduction < 1) for (c in 0 until channels) x[f * channels + c] *= reduction
                f++
            }
        }
    }

    private companion object { const val BLOCK = 64 }
}
