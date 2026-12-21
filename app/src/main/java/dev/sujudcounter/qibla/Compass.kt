package dev.sujudcounter.qibla

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A more trustworthy compass than a raw magnetometer heading:
 *
 *  1. Uses the fused rotation-vector sensor (gyro + accelerometer + magnetometer), which is
 *     far steadier than the magnetometer alone.
 *  2. Converts magnetic north to TRUE north with the World Magnetic Model declination for
 *     the user's location (about -10 degrees in eastern Canada: ignoring it points the Qibla
 *     ~10 degrees off).
 *  3. Works with the phone flat (screen up) or upright (heading of the back camera).
 *  4. Reports how much to trust it: the sensor's own heading-accuracy estimate, its
 *     calibration status, and whether the magnetic field strength differs from what the
 *     Earth's field should be here (metal, speakers, magnetic cases distort the reading).
 */
class Compass(context: Context) : SensorEventListener {

    data class Reading(
        /** Degrees clockwise from true north (magnetic if no location is known), or null until the first sample. */
        val heading: Double? = null,
        val trueNorth: Boolean = false,
        val declination: Double? = null,
        /** Sensor's own 1-sigma heading-accuracy estimate in degrees, if it provides one. */
        val accuracyDeg: Double? = null,
        /** SensorManager.SENSOR_STATUS_* for the magnetometer-based sensors. */
        val calibration: Int = SensorManager.SENSOR_STATUS_UNRELIABLE,
        /** Measured / expected magnetic field strength; far from 1 means interference. */
        val fieldRatio: Double? = null,
        /** Angle between the screen normal and vertical: 0 = flat, 90 = upright. */
        val tiltDeg: Double = 0.0,
        /** Direction the BACK CAMERA points (any tilt), degrees from true north, corrected. */
        val cameraHeading: Double? = null,
        /** Same without the saved sun correction: what sun calibration compares against. */
        val rawCameraHeading: Double? = null,
        /** How far above the horizon the back camera points, degrees. */
        val cameraElevation: Double = 0.0,
        /** Saved sun-calibration correction applied to [heading] and [cameraHeading], degrees. */
        val correction: Double = 0.0,
    ) {
        val interference get() = fieldRatio != null && abs(fieldRatio - 1.0) > 0.25
        val needsCalibration
            get() = calibration <= SensorManager.SENSOR_STATUS_ACCURACY_LOW ||
                (accuracyDeg != null && accuracyDeg > 20)
        /** Between flat and upright the heading is ill-defined. */
        val awkwardTilt get() = tiltDeg in 35.0..55.0
    }

    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val rotation = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val magnetic = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    private val _reading = MutableStateFlow(Reading())
    val reading: StateFlow<Reading> = _reading.asStateFlow()

    val available get() = rotation != null

    private var geomagnetic: GeomagneticField? = null
    private val r = FloatArray(9)
    private val remapped = FloatArray(9)
    private val orientation = FloatArray(3)
    private var sinAvg = 0.0
    private var cosAvg = 0.0
    private var hasAvg = false
    private var camSin = 0.0
    private var camCos = 0.0
    private var hasCam = false
    private var fieldAvg = 0.0
    private var users = 0

    @Volatile private var correction = 0.0

    /**
     * [correction]: degrees to add to the compass heading at this spot, measured by sun
     * calibration (0 if none). Indoor magnetic distortion is local, so it is per location.
     */
    fun setLocation(lat: Double, lon: Double, correction: Double = 0.0, altitudeM: Double = 0.0) {
        geomagnetic = GeomagneticField(lat.toFloat(), lon.toFloat(), altitudeM.toFloat(), System.currentTimeMillis())
        this.correction = correction
        _reading.value = _reading.value.copy(declination = geomagnetic?.declination?.toDouble(), correction = correction)
    }

    /** Reference-counted so several screens can share one compass. */
    fun start() {
        if (users++ > 0) return
        hasAvg = false
        hasCam = false
        rotation?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        magnetic?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    fun stop() {
        if (users == 0 || --users > 0) return
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> onRotation(event.values)
            Sensor.TYPE_MAGNETIC_FIELD -> onField(event.values)
        }
    }

    private fun onRotation(v: FloatArray) {
        SensorManager.getRotationMatrixFromVector(r, v)
        // r[8] is the world-Z component of the device's Z axis (screen normal).
        val tilt = Math.toDegrees(acos(r[8].toDouble().coerceIn(-1.0, 1.0)))
        val matrix = if (tilt > 45) {
            // Upright: report the direction the back of the phone faces.
            SensorManager.remapCoordinateSystem(r, SensorManager.AXIS_X, SensorManager.AXIS_Z, remapped)
            remapped
        } else r
        SensorManager.getOrientation(matrix, orientation)
        var heading = Math.toDegrees(orientation[0].toDouble())
        val decl = geomagnetic?.declination?.toDouble()
        if (decl != null) heading += decl

        // Circular low-pass filter (averaging sin/cos avoids the 359 -> 0 jump).
        val rad = Math.toRadians(heading)
        if (!hasAvg) {
            sinAvg = sin(rad); cosAvg = cos(rad); hasAvg = true
        } else {
            sinAvg += ALPHA * (sin(rad) - sinAvg)
            cosAvg += ALPHA * (cos(rad) - cosAvg)
        }
        val smooth = Qibla.normalize(Math.toDegrees(atan2(sinAvg, cosAvg)))
        val accuracy = if (v.size >= 5 && v[4] >= 0) Math.toDegrees(v[4].toDouble()) else null

        // Back camera looks along the device's -Z axis; in world coordinates (X east, Y north,
        // Z up) that is -(r[2], r[5], r[8]).
        var camAz = Math.toDegrees(atan2(-r[2].toDouble(), -r[5].toDouble()))
        if (decl != null) camAz += decl
        val camRad = Math.toRadians(camAz)
        if (!hasCam) {
            camSin = sin(camRad); camCos = cos(camRad); hasCam = true
        } else {
            camSin += ALPHA * (sin(camRad) - camSin)
            camCos += ALPHA * (cos(camRad) - camCos)
        }
        val camSmooth = Qibla.normalize(Math.toDegrees(atan2(camSin, camCos)))
        val camElevation = Math.toDegrees(kotlin.math.asin((-r[8]).toDouble().coerceIn(-1.0, 1.0)))
        val corr = correction

        _reading.value = _reading.value.copy(
            heading = Qibla.normalize(smooth + corr),
            cameraHeading = Qibla.normalize(camSmooth + corr),
            rawCameraHeading = camSmooth,
            cameraElevation = camElevation,
            correction = corr,
            trueNorth = decl != null,
            declination = decl,
            accuracyDeg = accuracy,
            tiltDeg = tilt,
        )
    }

    private fun onField(v: FloatArray) {
        val strength = sqrt((v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).toDouble())
        fieldAvg = if (fieldAvg == 0.0) strength else fieldAvg + 0.1 * (strength - fieldAvg)
        val expected = geomagnetic?.fieldStrength?.div(1000.0) // nT -> uT
        _reading.value = _reading.value.copy(fieldRatio = expected?.let { fieldAvg / it })
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
        if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD || sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
            _reading.value = _reading.value.copy(calibration = accuracy)
        }
    }

    private companion object {
        const val ALPHA = 0.15
    }
}
