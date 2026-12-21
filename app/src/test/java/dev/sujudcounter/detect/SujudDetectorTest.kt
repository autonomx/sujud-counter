package dev.sujudcounter.detect

import org.junit.Assert.assertEquals
import org.junit.Test

class SujudDetectorTest {

    /** Replays a Sujud Logger CSV (gravity + camera rows, in file order) through the detector. */
    private fun replay(resource: String, detector: SujudDetector = SujudDetector()): List<Long> {
        val stream = javaClass.classLoader!!.getResourceAsStream(resource)
            ?: error("missing test resource $resource")
        val sujudAt = mutableListOf<Long>()
        stream.bufferedReader().useLines { lines ->
            lines.drop(1).forEach { line ->
                val c = line.split(',')
                val t = c[0].toLongOrNull() ?: return@forEach
                when (c[2]) {
                    "gravity" -> detector.onGravity(t, c[5].toFloat())
                    "cam" -> {
                        val before = detector.sujudCount
                        detector.onScene(t, c[6].toDouble())
                        if (detector.sujudCount > before) sujudAt += t
                    }
                }
            }
        }
        return sujudAt
    }

    /**
     * 2026-12-21, S25 Ultra, screen black, normal room light that brightened partway through.
     * The phone is put down at ~45 s (must not count), then 3 rakaat = 6 sujud in pairs.
     * A ~10 s half-shaded stretch at 71–81 s must not count.
     */
    @Test
    fun `three rakaat session counts six sujud and ignores putting the phone down`() {
        val detector = SujudDetector()
        val at = replay("sessions/2026-12-21-three-rakaat.csv", detector)

        assertEquals(6, detector.sujudCount)
        assertEquals(3, detector.rakaatCount)
        // Each sujud is counted on the way up; expected rise times in seconds (±1.5 s).
        val expected = listOf(65.5, 71.6, 98.6, 105.8, 122.0, 129.3)
        expected.zip(at).forEach { (want, gotMs) ->
            assertEquals("sujud counted at ${gotMs / 1000.0}s", want, gotMs / 1000.0, 1.5)
        }
    }

    /**
     * 2026-12-21, recorded by the counter itself at the phone's own brightness (auto, ~97%).
     * 2 rakaat = 4 sujud; each went down to 7-9 % of the room level.
     */
    @Test
    fun `two rakaat counter session at normal brightness counts four sujud`() {
        val detector = SujudDetector()
        val at = replay("sessions/2026-12-21-two-rakaat-counter.csv", detector)

        assertEquals(4, detector.sujudCount)
        assertEquals(2, detector.rakaatCount)
        listOf(12.3, 19.0, 30.9, 36.2).zip(at).forEach { (want, gotMs) ->
            assertEquals("sujud counted at ${gotMs / 1000.0}s", want, gotMs / 1000.0, 1.0)
        }
    }

    @Test
    fun `nothing counts while the phone is not lying flat`() {
        val d = SujudDetector()
        var t = 0L
        repeat(300) { d.onGravity(t, 5.0f); d.onScene(t, if (it % 60 < 30) 2.0 else 0.1); t += 33 }
        assertEquals(SujudDetector.State.NOT_FLAT, d.state)
        assertEquals(0, d.sujudCount)
    }

    @Test
    fun `a brief shadow shorter than the minimum is ignored`() {
        val d = SujudDetector()
        var t = 0L
        fun run(ms: Long, scene: Double) {
            val end = t + ms
            while (t < end) { d.onGravity(t, 9.8f); d.onScene(t, scene); t += 33 }
        }
        run(5_000, 2.0)   // flat, armed, baseline 2.0
        run(500, 0.1)     // hand passing over: 0.5 s
        run(3_000, 2.0)
        assertEquals(0, d.sujudCount)
        run(2_000, 0.1)   // real sujud
        run(1_000, 2.0)
        assertEquals(1, d.sujudCount)
    }

    @Test
    fun `half shade while leaning over the phone is not a sujud`() {
        val d = SujudDetector()
        var t = 0L
        fun run(ms: Long, scene: Double) {
            val end = t + ms
            while (t < end) { d.onGravity(t, 9.8f); d.onScene(t, scene); t += 33 }
        }
        run(5_000, 2.0)
        run(8_000, 1.0)   // 50 % of baseline for 8 s
        run(2_000, 2.0)
        assertEquals(0, d.sujudCount)
    }
}
