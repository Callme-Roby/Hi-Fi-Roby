package app.socle.visual

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/** Quatre couleurs dominantes de la pochette, distinctes entre elles. Même calcul que la maquette. */
object Palette {
    /** 12 valeurs : rouge, vert, bleu de chaque couleur, entre 0 et 1. */
    fun from(bitmap: Bitmap): FloatArray {
        val small = Bitmap.createScaledBitmap(bitmap, 48, 48, true).let {
            if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it
        }
        val px = IntArray(48 * 48)
        small.getPixels(px, 0, 48, 0, 0, 48, 48)
        return from(px)
    }

    private class Bin(val c: DoubleArray, val w: Double)

    fun from(pixels: IntArray): FloatArray {
        val bins = HashMap<Int, DoubleArray>()
        for (p in pixels) {
            val r = p shr 16 and 255; val g = p shr 8 and 255; val b = p and 255
            val k = (r shr 5 shl 6) or (g shr 5 shl 3) or (b shr 5)
            val s = bins.getOrPut(k) { DoubleArray(4) }
            s[0] += r.toDouble(); s[1] += g.toDouble(); s[2] += b.toDouble(); s[3] += 1.0
        }
        val all = bins.values.map { b ->
            val c = DoubleArray(3) { b[it] / b[3] / 255 }
            val hi = c.max(); val sat = if (hi > 0) (hi - c.min()) / hi else 0.0
            Bin(c, b[3].pow(.75) * (.2 + sat) * hi * hi)
        }.sortedByDescending { it.w }
        val kept = all.filter { it.w > all[0].w * .16 }.ifEmpty { all.take(1) }
        val out = ArrayList<DoubleArray>()
        for (gap in doubleArrayOf(.42, .28, .16, .06)) for (l in kept) {
            if (out.size < 4 && out.all { p -> distance(p, l.c) > gap }) out += l.c
        }
        while (out.size < 4) out += out.last().map { it + (1 - it) * .45 }.toDoubleArray()
        return out.flatMap { c ->
            val hi = c.max(); val g = hi + (1 - hi) * .8
            c.map { (if (hi > 0) (it / hi).pow(1.25) * g else 0.0).toFloat() }
        }.toFloatArray()
    }

    /** Sans pochette : quatre nuances bâties sur la couleur d'accent. */
    fun fromAccent(r: Float, g: Float, b: Float): FloatArray {
        fun mix(t: Float, k: Float) = listOf(r, g, b).map { it + (t - it) * k }
        val turn = listOf(r * .85f + g * .15f, g * .45f + b * .1f, b * .8f + r * .2f)
        return (listOf(r, g, b) + mix(1f, .6f) + turn + mix(0f, .35f))
            .map { min(1f, max(0f, it)) }.toFloatArray()
    }

    private fun distance(a: DoubleArray, b: DoubleArray) =
        sqrt((0..2).sumOf { (a[it] - b[it]).pow(2) })
}
