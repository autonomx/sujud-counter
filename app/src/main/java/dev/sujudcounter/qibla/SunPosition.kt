package dev.sujudcounter.qibla

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * Sun direction from date, time and place (US Naval Observatory approximation;
 * azimuth accurate to about 0.05 degree). Independent of the phone's magnetometer, so it can
 * show the Qibla, or measure how far off the compass is.
 */
object SunPosition {

    data class Position(
        /** Degrees clockwise from true north. */
        val azimuth: Double,
        /** Degrees above the horizon, corrected for refraction near the horizon. */
        val altitude: Double,
    )

    fun at(instant: Instant, lat: Double, lon: Double): Position {
        // US Naval Observatory low-precision solar coordinates (about 0.01 degree for this
        // century), the same as the prayer-time calculator uses.
        val d = instant.toEpochMilli() / 86_400_000.0 + 2440587.5 - 2451545.0
        val g = Math.toRadians(fix(357.529 + 0.98560028 * d, 360.0))
        val q = fix(280.459 + 0.98564736 * d, 360.0)
        val l = Math.toRadians(fix(q + 1.915 * sin(g) + 0.020 * sin(2 * g), 360.0))
        val e = Math.toRadians(23.439 - 0.00000036 * d)
        val raDeg = fix(Math.toDegrees(atan2(cos(e) * sin(l), cos(l))), 360.0)
        val decl = asin(sin(e) * sin(l))
        // Equation of time in degrees, wrapped to -180..180.
        val eqtDeg = fix(q - raDeg + 180, 360.0) - 180

        val utHours = fix(d + 0.5, 1.0) * 24
        val ha = Math.toRadians(utHours * 15 + eqtDeg + lon - 180)
        val phi = Math.toRadians(lat)

        val cosZenith = (sin(phi) * sin(decl) + cos(phi) * cos(decl) * cos(ha)).coerceIn(-1.0, 1.0)
        val altitude = 90 - Math.toDegrees(acos(cosZenith))
        val azimuth = Qibla.normalize(
            Math.toDegrees(atan2(sin(ha), cos(ha) * sin(phi) - tan(decl) * cos(phi))) + 180
        )
        return Position(azimuth, altitude + refraction(altitude))
    }

    private fun fix(x: Double, m: Double) = x - m * floor(x / m)

    /** Saemundsson's formula (from true altitude), degrees; held constant below the horizon. */
    private fun refraction(alt: Double): Double {
        val a = alt.coerceAtLeast(-0.9)
        return 1.02 / tan(Math.toRadians(a + 10.3 / (a + 5.11))) / 60
    }

    enum class Alignment {
        /** Face the sun and you face the Qibla. */
        FACE_SUN,
        /** Sun directly behind you (your shadow points to the Qibla). */
        SUN_BEHIND,
    }

    data class QiblaMoment(val time: ZonedDateTime, val alignment: Alignment, val sunAltitude: Double)

    /**
     * Moments on [date] when the sun's azimuth equals the Qibla bearing (or its opposite)
     * while the sun is at least [minAltitude] degrees up.
     */
    fun qiblaMoments(date: LocalDate, lat: Double, lon: Double, zone: ZoneId, minAltitude: Double = 3.0): List<QiblaMoment> {
        val bearing = Qibla.bearing(lat, lon)
        val start = date.atStartOfDay(zone).toInstant()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant()
        val result = mutableListOf<QiblaMoment>()
        for ((alignment, target) in listOf(Alignment.FACE_SUN to bearing, Alignment.SUN_BEHIND to Qibla.normalize(bearing + 180))) {
            fun f(t: Instant) = Qibla.delta(at(t, lat, lon).azimuth, target)
            var t0 = start
            var f0 = f(t0)
            while (t0.isBefore(end)) {
                val t1 = t0.plusSeconds(120)
                val f1 = f(t1)
                // A real crossing (not the +-180 wrap): sign change with both values small.
                if (f0 * f1 <= 0 && abs(f0) < 30 && abs(f1) < 30) {
                    var a = t0; var b = t1; var fa = f0
                    repeat(20) {
                        val mid = a.plusMillis((b.toEpochMilli() - a.toEpochMilli()) / 2)
                        val fm = f(mid)
                        if (fa * fm <= 0) b = mid else { a = mid; fa = fm }
                    }
                    val alt = at(a, lat, lon).altitude
                    if (alt >= minAltitude) result += QiblaMoment(a.atZone(zone), alignment, alt)
                }
                t0 = t1; f0 = f1
            }
        }
        return result.sortedBy { it.time }
    }

    /** Sun altitude at which the phone can usefully be aimed at it. */
    fun isUp(p: Position) = p.altitude > 2

    @Suppress("unused")
    private fun asinDeg(x: Double) = Math.toDegrees(asin(x))
}
