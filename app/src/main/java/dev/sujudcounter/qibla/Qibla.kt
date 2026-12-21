package dev.sujudcounter.qibla

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object Qibla {
    const val KAABA_LAT = 21.422487
    const val KAABA_LON = 39.826206
    private const val EARTH_RADIUS_KM = 6371.0

    /** Great-circle initial bearing from (lat, lon) to the Kaaba, degrees clockwise from true north. */
    fun bearing(lat: Double, lon: Double): Double {
        val phi1 = Math.toRadians(lat)
        val phi2 = Math.toRadians(KAABA_LAT)
        val dLambda = Math.toRadians(KAABA_LON - lon)
        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        return normalize(Math.toDegrees(atan2(y, x)))
    }

    fun distanceKm(lat: Double, lon: Double): Double {
        val dPhi = Math.toRadians(KAABA_LAT - lat)
        val dLambda = Math.toRadians(KAABA_LON - lon)
        val a = sin(dPhi / 2) * sin(dPhi / 2) +
            cos(Math.toRadians(lat)) * cos(Math.toRadians(KAABA_LAT)) * sin(dLambda / 2) * sin(dLambda / 2)
        return 2 * EARTH_RADIUS_KM * asin(sqrt(a))
    }

    fun normalize(deg: Double): Double = ((deg % 360) + 360) % 360

    /** Signed smallest difference target - current, in (-180, 180]. Positive = turn right. */
    fun delta(target: Double, current: Double): Double {
        val d = normalize(target - current)
        return if (d > 180) d - 360 else d
    }
}
