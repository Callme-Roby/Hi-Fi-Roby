package app.socle

import app.socle.audio.EqChain
import app.socle.audio.EqMath
import app.socle.audio.SoundSettings
import app.socle.data.Presets
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class EqTest {
    private val rate = 48000

    private fun sine(hz: Double, level: Double, frames: Int, rate: Int) =
        DoubleArray(frames * 2) { sin(2 * PI * hz * (it / 2) / rate) * level }

    /** Gain mesuré sur un vrai signal, en dB, une fois le son établi. */
    private fun measure(s: SoundSettings, hz: Double, rate: Int = this.rate): Double {
        val x = sine(hz, .1, rate, rate)
        EqChain(rate, 2).apply { apply(s, instantly = true); process(x, rate) }
        val tail = x.drop(rate)
        return 20 * log10(sqrt(tail.sumOf { it * it } / tail.size) / (.1 / sqrt(2.0)))
    }

    @Test fun `la courbe donne les memes valeurs que la maquette`() {
        val s = SoundSettings(true, Presets.profiles.first { it.name == "Soirée" }.gains, true, 6)
        for ((hz, expected) in EXPECTED) assertEquals("à $hz Hz", expected, EqMath.response(s, hz), 1e-6)
    }

    @Test fun `le son suit la courbe affichee`() {
        for (p in Presets.profiles + Presets.genres) {
            val s = SoundSettings(true, p.gains, true, 5)
            for (hz in listOf(40.0, 100.0, 300.0, 1000.0, 3000.0)) {
                val expected = EqMath.response(s, hz) + EqMath.preampDb(s)
                assertEquals("${p.name} à $hz Hz", expected, measure(s, hz), .4)
            }
        }
    }

    @Test fun `coupe neutre ou eteinte, le son n'est pas touche`() {
        val before = sine(440.0, .999, 5000, rate)
        for (s in listOf(SoundSettings(true), SoundSettings(false, List(10) { 9f }))) {
            val x = before.copyOf()
            EqChain(rate, 2).apply { apply(s, instantly = true); process(x, 5000) }
            assertArrayEquals(before, x, 0.0)
        }
    }

    @Test fun `le limiteur empeche la saturation`() {
        val s = SoundSettings(true, List(10) { 12f }, true, 10)
        for (hz in listOf(50.0, 90.0, 1000.0, 7000.0)) {
            val x = sine(hz, 1.0, rate, rate)
            EqChain(rate, 2).apply { apply(s, instantly = true); process(x, rate) }
            assertTrue("$hz Hz : ${x.maxOf { abs(it) }}", x.all { abs(it) <= 1.0000001 })
        }
    }

    @Test fun `les frequences d'echantillonnage basses restent stables`() {
        for (r in listOf(8000, 16000, 22050, 32000, 44100, 96000)) {
            val s = SoundSettings(true, List(10) { if (it % 2 == 0) 12f else -12f }, true, 10)
            val x = sine(300.0, .5, r, r)
            EqChain(r, 2).apply { apply(s, instantly = true); process(x, r) }
            assertTrue("$r Hz", x.all { it.isFinite() && abs(it) <= 1.0000001 })
        }
    }

    @Test fun `changer de reglage en cours de route ne craque pas`() {
        val x = sine(200.0, .2, rate, rate)
        val chain = EqChain(rate, 1)
        val mono = DoubleArray(rate) { x[it * 2] }
        chain.apply(SoundSettings(true), instantly = true)
        val a = mono.copyOfRange(0, 24000); val b = mono.copyOfRange(24000, 48000)
        chain.process(a, 24000)
        chain.apply(SoundSettings(true, List(10) { 12f }))
        chain.process(b, 24000)
        val whole = a + b
        // Un craquement serait un saut bien plus grand que la pente normale du signal.
        val jump = (1 until whole.size).maxOf { abs(whole[it] - whole[it - 1]) }
        assertTrue("saut de $jump", jump < .05)
    }

    @Test fun `deplacer un groupe garde la forme de la courbe`() {
        val eq = listOf(-7f, -6f, -5f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
        assertEquals(listOf(-1f, 0f, 1f), moveBands(eq, listOf(0, 1, 2), 0f).take(3))
        assertEquals(12f, moveBands(eq, listOf(3), 50f)[3])
        assertEquals(1.5f, moveBands(eq, listOf(3), 1.4f)[3])
    }

    private companion object {
        val EXPECTED = listOf(40.0 to 9.51548321413214, 100.0 to 6.6754728752601515, 1000.0 to -1.0476994266193826, 8000.0 to 3.911317952558657)
    }
}
