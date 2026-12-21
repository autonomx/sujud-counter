package dev.sujudcounter.detect

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.ComponentActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale

/**
 * Runs sujud detection: front-camera brightness + gravity -> [SujudDetector], with
 * vibration feedback and a per-session CSV log (files/sessions/counter-*.csv).
 *
 * Sensing runs only while the counter screen is visible ([setActive]) and not paused and
 * not stopped by the maximum-rakaat limit. The count survives pauses and screen changes.
 */
class CounterEngine(private val activity: ComponentActivity) : SensorEventListener {

    data class State(
        val sujud: Int = 0,
        val detector: SujudDetector.State = SujudDetector.State.NOT_FLAT,
        val paused: Boolean = false,
        val maxReached: Boolean = false,
        val cameraError: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** Completed rakaat after which counting stops; 0 = unlimited. */
    @Volatile var maxRakaat: Int = 0

    private val detector = SujudDetector()
    private val camera = CameraBrightness(activity, ::onFrame)
    private val sensorManager = activity.getSystemService(SensorManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var active = false
    private var sensing = false
    private var session: SessionLog? = null

    private val flushTick = object : Runnable {
        override fun run() {
            session?.flush()
            main.postDelayed(this, 1000)
        }
    }

    fun setActive(value: Boolean) {
        active = value
        update()
    }

    fun setPaused(value: Boolean) {
        _state.value = _state.value.copy(paused = value)
        session?.log("pause", value)
        update()
    }

    /** Back to zero (new prayer). */
    fun reset() {
        detector.resetCount()
        _state.value = _state.value.copy(sujud = 0, paused = false, maxReached = false)
        session?.log("reset")
        update()
    }

    fun shutdown() {
        setActive(false)
        camera.shutdown()
    }

    private fun update() {
        val s = _state.value
        val shouldSense = active && !s.paused && !s.maxReached
        if (shouldSense && !sensing) startSensing() else if (!shouldSense && sensing) stopSensing()
    }

    private fun startSensing() {
        sensing = true
        val log = SessionLog(File(activity.filesDir, "sessions"), prefix = "counter")
        session = log
        log.log("info", "counter start", "sujud=${detector.sujudCount}")
        sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
        camera.start { error ->
            _state.value = _state.value.copy(cameraError = error)
            if (error != null) log.log("info", "camera failed", error.replace(',', ';'))
        }
        main.post(flushTick)
    }

    private fun stopSensing() {
        sensing = false
        main.removeCallbacks(flushTick)
        sensorManager.unregisterListener(this)
        camera.stop()
        detector.suspend()
        session?.let { it.log("info", "counter stop", "sujud=${detector.sujudCount}"); it.close() }
        session = null
        _state.value = _state.value.copy(detector = detector.state)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val tMs = event.timestamp / 1_000_000
        val z = event.values[2]
        session?.logAt(tMs, "gravity", f(event.values[0]), f(event.values[1]), f(z))
        if (detector.onGravity(tMs, z)) {
            session?.log("state", detector.state)
            _state.value = _state.value.copy(detector = detector.state)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit

    /** Camera thread. */
    private fun onFrame(frame: CameraBrightness.Frame) {
        session?.logAt(frame.tMs, "cam", f(frame.luma), frame.exposureUs, frame.iso, f(frame.scene))
        val before = detector.sujudCount
        if (!detector.onScene(frame.tMs, frame.scene)) return
        val after = detector.sujudCount
        session?.log("state", detector.state, "sujud=$after", "baseline=${f(detector.baseline)}")
        val max = maxRakaat
        val reachedMax = max > 0 && after >= max * 2
        if (after > before) vibrate(if (reachedMax) Buzz.MAX else if (after % 2 == 0) Buzz.RAKAAT else Buzz.SUJUD)
        main.post {
            _state.value = _state.value.copy(sujud = after, detector = detector.state, maxReached = reachedMax || _state.value.maxReached)
            if (reachedMax) update()
        }
    }

    private enum class Buzz { SUJUD, RAKAAT, MAX }

    private fun vibrate(kind: Buzz) {
        @Suppress("DEPRECATION")
        val v = activity.getSystemService(Vibrator::class.java) ?: return
        v.vibrate(
            when (kind) {
                Buzz.SUJUD -> VibrationEffect.createOneShot(90, 200)
                Buzz.RAKAAT -> VibrationEffect.createWaveform(longArrayOf(0, 90, 120, 90), -1)
                Buzz.MAX -> VibrationEffect.createWaveform(longArrayOf(0, 90, 120, 90, 120, 400), -1)
            }
        )
    }

    private fun f(v: Number) = String.format(Locale.US, "%.2f", v.toDouble())
}
