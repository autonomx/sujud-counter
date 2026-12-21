package dev.sujudcounter.prayer

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * Shia (Ja'fari) prayer-time methods.
 *
 * Maghrib is not sunset: it is when the eastern redness has passed overhead, approximated
 * by the sun reaching [maghribAngle] degrees below the horizon. Midnight (end of the time
 * for Isha) is halfway between sunset and the next Fajr.
 */
enum class PrayerMethod(val fajrAngle: Double, val maghribAngle: Double, val ishaAngle: Double) {
    /** Institute of Geophysics, University of Tehran. Used for Iran's official timetables. */
    TEHRAN(fajrAngle = 17.7, maghribAngle = 4.5, ishaAngle = 14.0),

    /** Shia Ithna-Ashari, Leva Institute, Qum. */
    JAFARI(fajrAngle = 16.0, maghribAngle = 4.0, ishaAngle = 14.0),
}

enum class Prayer { FAJR, SUNRISE, DHUHR, ASR, SUNSET, MAGHRIB, ISHA, MIDNIGHT;

    /** Prayers that start a prayer time (and can have a reminder). */
    val notifiable get() = this in setOf(FAJR, DHUHR, ASR, MAGHRIB, ISHA)
}

data class DayTimes(val date: LocalDate, val times: Map<Prayer, ZonedDateTime>) {
    operator fun get(p: Prayer): ZonedDateTime = times.getValue(p)
}

/**
 * Prayer times from standard solar-position formulas (the same approach as the widely used
 * PrayTimes / Adhan calculators): sun declination and equation of time from the date, then
 * the hour angle at which the sun reaches each method's angle.
 *
 * Asr uses a shadow factor of 1 (Ja'fari). At high latitudes where the sun never reaches
 * the Fajr/Maghrib/Isha angle, the time is clamped with the "angle-based" rule: the
 * twilight lasts angle/60 of the night.
 */
object PrayerCalculator {

    private const val RISE_SET_ANGLE = 0.833 // refraction + sun's radius

    fun compute(
        date: LocalDate,
        latitude: Double,
        longitude: Double,
        zone: ZoneId,
        method: PrayerMethod,
    ): DayTimes {
        val today = rawTimes(date, latitude, longitude, method)
        val tomorrow = rawTimes(date.plusDays(1), latitude, longitude, method)

        // Hours after 00:00 UTC of `date` (tomorrow's are shifted by 24 h).
        val night = (tomorrow.sunrise + 24) - today.sunset
        fun clampBefore(time: Double, base: Double, angle: Double): Double {
            val portion = angle / 60.0 * night
            return if (time.isNaN() || base - time > portion) base - portion else time
        }
        fun clampAfter(time: Double, base: Double, angle: Double): Double {
            val portion = angle / 60.0 * night
            return if (time.isNaN() || time - base > portion) base + portion else time
        }
        val fajr = clampBefore(today.fajr, today.sunrise, method.fajrAngle)
        val maghrib = clampAfter(today.maghrib, today.sunset, method.maghribAngle)
        val isha = clampAfter(today.isha, today.sunset, method.ishaAngle)
        val nextFajr = clampBefore(tomorrow.fajr, tomorrow.sunrise, method.fajrAngle) + 24
        val midnight = today.sunset + (nextFajr - today.sunset) / 2

        val utcMidnight = date.atStartOfDay(ZoneOffset.UTC).toInstant()
        fun at(hours: Double): ZonedDateTime {
            val seconds = Math.round(hours * 3600.0)
            return Instant.ofEpochSecond(utcMidnight.epochSecond + seconds).atZone(zone)
        }
        return DayTimes(
            date,
            linkedMapOf(
                Prayer.FAJR to at(fajr),
                Prayer.SUNRISE to at(today.sunrise),
                Prayer.DHUHR to at(today.dhuhr),
                Prayer.ASR to at(today.asr),
                Prayer.SUNSET to at(today.sunset),
                Prayer.MAGHRIB to at(maghrib),
                Prayer.ISHA to at(isha),
                Prayer.MIDNIGHT to at(midnight),
            )
        )
    }

    /** Times in hours after 00:00 UTC of [date]; NaN where the sun never reaches the angle. */
    private class Raw(
        val fajr: Double, val sunrise: Double, val dhuhr: Double, val asr: Double,
        val sunset: Double, val maghrib: Double, val isha: Double,
    )

    private fun rawTimes(date: LocalDate, lat: Double, lon: Double, method: PrayerMethod): Raw {
        val jDate = julianDay(date) - lon / (15.0 * 24.0)

        // Local-mean-time hours at longitude `lon`; iterate twice from rough guesses.
        var t = doubleArrayOf(5.0, 6.0, 12.0, 13.0, 18.0, 18.0, 18.0)
        repeat(2) {
            val p = t.map { it / 24.0 }
            t = doubleArrayOf(
                sunAngleTime(jDate, lat, method.fajrAngle, p[0], ccw = true),
                sunAngleTime(jDate, lat, RISE_SET_ANGLE, p[1], ccw = true),
                midDay(jDate, p[2]),
                asrTime(jDate, lat, 1.0, p[3]),
                sunAngleTime(jDate, lat, RISE_SET_ANGLE, p[4], ccw = false),
                sunAngleTime(jDate, lat, method.maghribAngle, p[5], ccw = false),
                sunAngleTime(jDate, lat, method.ishaAngle, p[6], ccw = false),
            )
        }
        val toUtc = -lon / 15.0
        return Raw(
            t[0] + toUtc, t[1] + toUtc, t[2] + toUtc, t[3] + toUtc,
            t[4] + toUtc, t[5] + toUtc, t[6] + toUtc,
        )
    }

    // --- solar position -----------------------------------------------------------------

    private class Sun(val declination: Double, val equationOfTime: Double)

    private fun sunPosition(jd: Double): Sun {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * dsin(g) + 0.020 * dsin(2 * g))
        val e = 23.439 - 0.00000036 * d
        val ra = darctan2(dcos(e) * dsin(l), dcos(l)) / 15.0
        val eqt = q / 15.0 - fixHour(ra)
        val decl = darcsin(dsin(e) * dsin(l))
        return Sun(decl, eqt)
    }

    private fun midDay(jDate: Double, dayFraction: Double): Double =
        fixHour(12.0 - sunPosition(jDate + dayFraction).equationOfTime)

    /** Time when the sun is [angle] degrees below the horizon, before (ccw) or after noon. */
    private fun sunAngleTime(jDate: Double, lat: Double, angle: Double, dayFraction: Double, ccw: Boolean): Double {
        val decl = sunPosition(jDate + dayFraction).declination
        val noon = midDay(jDate, dayFraction)
        val cosH = (-dsin(angle) - dsin(decl) * dsin(lat)) / (dcos(decl) * dcos(lat))
        if (cosH < -1 || cosH > 1) return Double.NaN
        val h = darccos(cosH) / 15.0
        return noon + if (ccw) -h else h
    }

    private fun asrTime(jDate: Double, lat: Double, shadowFactor: Double, dayFraction: Double): Double {
        val decl = sunPosition(jDate + dayFraction).declination
        val angle = -darccot(shadowFactor + dtan(abs(lat - decl)))
        return sunAngleTime(jDate, lat, angle, dayFraction, ccw = false)
    }

    private fun julianDay(date: LocalDate): Double {
        var y = date.year
        var m = date.monthValue
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + date.dayOfMonth + b - 1524.5
    }

    // --- degree helpers -----------------------------------------------------------------

    private fun dsin(d: Double) = sin(Math.toRadians(d))
    private fun dcos(d: Double) = cos(Math.toRadians(d))
    private fun dtan(d: Double) = tan(Math.toRadians(d))
    private fun darcsin(x: Double) = Math.toDegrees(asin(x))
    private fun darccos(x: Double) = Math.toDegrees(acos(x))
    private fun darctan2(y: Double, x: Double) = Math.toDegrees(atan2(y, x))
    private fun darccot(x: Double) = Math.toDegrees(atan(1 / x))
    private fun fixAngle(a: Double) = a - 360.0 * floor(a / 360.0)
    private fun fixHour(h: Double) = h - 24.0 * floor(h / 24.0)
}
