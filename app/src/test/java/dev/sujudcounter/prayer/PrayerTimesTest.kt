package dev.sujudcounter.prayer

import com.batoulapps.adhan.CalculationMethod
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.Madhab
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Cross-checks our calculator against the Adhan library (independent implementation) for the
 * times both compute the same way: Fajr and Isha at our angles, sunrise, Dhuhr, Asr (factor 1),
 * sunset. Maghrib (4-4.5 deg) and midnight are Shia-specific and checked for consistency.
 */
class PrayerTimesTest {

    private data class Place(val name: String, val lat: Double, val lon: Double, val zone: String)

    private val places = listOf(
        Place("Tehran", 35.6892, 51.3890, "Asia/Tehran"),
        Place("Qom", 34.6416, 50.8746, "Asia/Tehran"),
        Place("Toronto", 43.6532, -79.3832, "America/Toronto"),
        Place("Vancouver", 49.2827, -123.1207, "America/Vancouver"),
        Place("Karbala", 32.6160, 44.0249, "Asia/Baghdad"),
    )
    private val dates = listOf(LocalDate.of(2026, 3, 20), LocalDate.of(2026, 6, 21), LocalDate.of(2026, 12, 21))

    private fun adhan(p: Place, date: LocalDate, method: PrayerMethod): PrayerTimes {
        val params = CalculationMethod.OTHER.parameters
        params.fajrAngle = method.fajrAngle
        params.ishaAngle = method.ishaAngle
        params.madhab = Madhab.SHAFI
        return PrayerTimes(Coordinates(p.lat, p.lon), DateComponents(date.year, date.monthValue, date.dayOfMonth), params)
    }

    private fun minutesApart(a: ZonedDateTime, b: java.util.Date) =
        Duration.between(a.toInstant(), b.toInstant()).toSeconds().let { Math.abs(it) / 60.0 }

    @Test
    fun `matches adhan within 2 minutes for both Shia methods`() {
        for (method in PrayerMethod.entries) for (p in places) for (d in dates) {
            val ours = PrayerCalculator.compute(d, p.lat, p.lon, ZoneId.of(p.zone), method)
            val ref = adhan(p, d, method)
            // Vancouver's June Fajr at 17.7 deg falls under high-latitude rules, which differ by design.
            val skipFajr = p.name == "Vancouver" && d.monthValue == 6
            val checks = buildList {
                if (!skipFajr) add(Triple("fajr", ours[Prayer.FAJR], ref.fajr))
                add(Triple("sunrise", ours[Prayer.SUNRISE], ref.sunrise))
                add(Triple("dhuhr", ours[Prayer.DHUHR], ref.dhuhr))
                add(Triple("asr", ours[Prayer.ASR], ref.asr))
                add(Triple("sunset", ours[Prayer.SUNSET], ref.maghrib))
                if (!(p.name == "Vancouver" && d.monthValue == 6)) add(Triple("isha", ours[Prayer.ISHA], ref.isha))
            }
            for ((name, mine, theirs) in checks) {
                val diff = minutesApart(mine, theirs)
                assertTrue("$method ${p.name} $d $name: ours $mine vs adhan $theirs ($diff min)", diff <= 2.0)
            }
        }
    }

    @Test
    fun `maghrib follows sunset by 15 to 30 minutes and midnight is halfway to fajr`() {
        for (method in PrayerMethod.entries) for (p in places.filter { it.name != "Vancouver" }) for (d in dates) {
            val zone = ZoneId.of(p.zone)
            val t = PrayerCalculator.compute(d, p.lat, p.lon, zone, method)
            val gap = Duration.between(t[Prayer.SUNSET], t[Prayer.MAGHRIB]).toMinutes()
            assertTrue("$method ${p.name} $d maghrib gap $gap", gap in 13..32)

            val nextFajr = PrayerCalculator.compute(d.plusDays(1), p.lat, p.lon, zone, method)[Prayer.FAJR]
            val half = t[Prayer.SUNSET].plus(Duration.between(t[Prayer.SUNSET], nextFajr).dividedBy(2))
            assertEquals(0.0, Duration.between(half, t[Prayer.MIDNIGHT]).toSeconds() / 60.0, 1.0)
        }
    }

    @Test
    fun `times are in order`() {
        for (p in places) for (d in dates) {
            val t = PrayerCalculator.compute(d, p.lat, p.lon, ZoneId.of(p.zone), PrayerMethod.TEHRAN).times.values.toList()
            for (i in 1 until t.size) assertTrue("${p.name} $d order at $i", t[i].isAfter(t[i - 1]))
        }
    }

    @Test
    fun `tehran equinox noon and day length match first principles`() {
        // Tehran clocks are UTC+3:30 (meridian 52.5 E). Solar noon = 12:00 + 4 min per degree
        // east of the city (52.5 - 51.389) + equation of time (~ +7.3 min around 21 March).
        val t = PrayerCalculator.compute(LocalDate.of(2026, 3, 21), 35.6892, 51.3890, ZoneId.of("Asia/Tehran"), PrayerMethod.TEHRAN)
        val noon = t[Prayer.DHUHR].toLocalTime().toSecondOfDay() / 60.0
        assertEquals(12 * 60 + 4 * (52.5 - 51.389) + 7.3, noon, 1.0)
        // At the equinox the day is ~12 h, plus ~8-10 min from refraction and the sun's radius.
        val day = Duration.between(t[Prayer.SUNRISE], t[Prayer.SUNSET]).toMinutes()
        assertTrue("day length $day min", day in 725..735)
    }
}
