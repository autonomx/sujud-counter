package dev.sujudcounter.qibla

import dev.sujudcounter.prayer.Prayer
import dev.sujudcounter.prayer.PrayerCalculator
import dev.sujudcounter.prayer.PrayerMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * Sun position checked against the prayer calculator (itself cross-checked with Adhan) and
 * against geometry: at solar noon the sun is due south at altitude 90 - lat + declination.
 */
class SunPositionTest {

    private data class Place(val lat: Double, val lon: Double, val zone: String)
    private val vancouver = Place(49.2827, -123.1207, "America/Vancouver")
    private val tehran = Place(35.6892, 51.3890, "Asia/Tehran")
    private val dates = listOf(LocalDate.of(2026, 3, 20), LocalDate.of(2026, 6, 21), LocalDate.of(2026, 12, 21))

    @Test
    fun `sun is due south at dhuhr and on the horizon at sunrise and sunset`() {
        for (p in listOf(vancouver, tehran)) for (d in dates) {
            val t = PrayerCalculator.compute(d, p.lat, p.lon, ZoneId.of(p.zone), PrayerMethod.TEHRAN)
            val noon = SunPosition.at(t[Prayer.DHUHR].toInstant(), p.lat, p.lon)
            assertEquals("noon azimuth $p $d", 180.0, noon.azimuth, 1.0)
            for (edge in listOf(Prayer.SUNRISE, Prayer.SUNSET)) {
                val s = SunPosition.at(t[edge].toInstant(), p.lat, p.lon)
                // Sunrise = upper limb on the horizon: apparent centre about -0.2 deg.
                assertTrue("$edge altitude ${s.altitude} $p $d", s.altitude in -0.7..0.3)
            }
        }
    }

    @Test
    fun `winter solstice noon altitude is 90 - lat - 23_44`() {
        val t = PrayerCalculator.compute(LocalDate.of(2026, 12, 21), vancouver.lat, vancouver.lon, ZoneId.of(vancouver.zone), PrayerMethod.TEHRAN)
        val noon = SunPosition.at(t[Prayer.DHUHR].toInstant(), vancouver.lat, vancouver.lon)
        assertEquals(90 - vancouver.lat - 23.44, noon.altitude, 0.5)
    }

    @Test
    fun `qibla moments put the sun exactly on the qibla line`() {
        for (p in listOf(vancouver, tehran)) for (d in dates) {
            val bearing = Qibla.bearing(p.lat, p.lon)
            val moments = SunPosition.qiblaMoments(d, p.lat, p.lon, ZoneId.of(p.zone))
            for (m in moments) {
                val sun = SunPosition.at(m.time.toInstant(), p.lat, p.lon)
                val target = if (m.alignment == SunPosition.Alignment.FACE_SUN) bearing else bearing + 180
                assertEquals("$p $d $m", 0.0, Qibla.delta(sun.azimuth, target), 0.05)
                assertTrue(sun.altitude >= 3.0)
            }
        }
    }

    @Test
    fun `vancouver winter has a sun-behind-you moment after noon`() {
        val m = SunPosition.qiblaMoments(LocalDate.of(2026, 12, 21), vancouver.lat, vancouver.lon, ZoneId.of(vancouver.zone))
        println("Vancouver 2026-12-21 qibla bearing ${Qibla.bearing(vancouver.lat, vancouver.lon)}: $m")
        assertTrue(m.any { it.alignment == SunPosition.Alignment.SUN_BEHIND && it.time.hour in 12..15 })
    }

    @Test
    fun `tehran afternoon has a face-the-sun moment`() {
        val m = SunPosition.qiblaMoments(LocalDate.of(2026, 3, 20), tehran.lat, tehran.lon, ZoneId.of(tehran.zone))
        println("Tehran 2026-03-20: $m")
        assertTrue(m.any { it.alignment == SunPosition.Alignment.FACE_SUN && it.time.hour in 12..17 })
    }
}
