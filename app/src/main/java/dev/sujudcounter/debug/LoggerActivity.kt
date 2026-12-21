package dev.sujudcounter.debug

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dev.sujudcounter.detect.CameraBrightness
import dev.sujudcounter.detect.SessionLog
import java.io.File
import java.util.Locale

/**
 * Debug tool: raw sensor logger used to choose the sujud signal (not in the launcher;
 * start with `adb shell am start -n dev.sujudcounter/.debug.LoggerActivity`).
 *
 * While open it keeps the screen black (so the display's own light can't reach the
 * light sensor or the camera) and records, side by side:
 *  - every light and proximity sensor the app is allowed to read,
 *  - gravity (to spot the phone being bumped or moved),
 *  - front-camera brightness: raw mean luma plus exposure time and ISO, so scene
 *    brightness can be compared even while auto-exposure is adjusting.
 *
 * Each session is a CSV in the app's files/sessions folder and every line is also
 * written to logcat under the tag "SujudLog".
 *
 * Tap anywhere: log a numbered "mark" (and vibrate). Long-press: show the live HUD for 5 s.
 */
class LoggerActivity : ComponentActivity(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private lateinit var hud: TextView
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var camera: CameraBrightness

    private var session: SessionLog? = null
    private var askedForCamera = false
    private var markCount = 0
    private var hudUntil = 0L
    private var hudShown = false

    private val labels = HashMap<Sensor, String>()
    private val latest = LinkedHashMap<String, String>()

    private val requestCamera =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* onResume starts the session */ }

    private val tick = object : Runnable {
        override fun run() {
            session?.flush()
            val showHud = SystemClock.elapsedRealtime() < hudUntil
            if (showHud != hudShown) setHud(showHud)
            if (showHud) {
                hud.text = buildString {
                    appendLine(session?.file?.name ?: "")
                    appendLine("marks: $markCount   (tap = mark, long-press = HUD)")
                    latest.forEach { (k, v) -> appendLine("$k: $v") }
                }
            }
            handler.postDelayed(this, 250)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sensorManager = getSystemService(SensorManager::class.java)
        camera = CameraBrightness(this, ::onFrame)

        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        hud = TextView(this).apply {
            setTextColor(Color.rgb(110, 110, 110))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.TOP or Gravity.START
            setPadding(40, 120, 40, 40)
        }
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(hud)
            setOnClickListener { mark() }
            setOnLongClickListener { hudUntil = SystemClock.elapsedRealtime() + 5000; true }
        }
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        val camGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (!camGranted && !askedForCamera) {
            askedForCamera = true
            requestCamera.launch(Manifest.permission.CAMERA)
            return
        }
        startSession(camGranted)
    }

    override fun onPause() {
        stopSession()
        super.onPause()
    }

    override fun onDestroy() {
        camera.shutdown()
        super.onDestroy()
    }

    private fun startSession(withCamera: Boolean) {
        if (session != null) return
        val log = SessionLog(File(filesDir, "sessions"), prefix = "logger")
        session = log
        markCount = 0
        log.log("info", "model", android.os.Build.MODEL, "sdk", android.os.Build.VERSION.SDK_INT)

        val defaultLight = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)
        val defaultProx = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)
        val wanted = sensorManager.getSensorList(Sensor.TYPE_ALL).filter {
            it.type == Sensor.TYPE_LIGHT || it.type == Sensor.TYPE_PROXIMITY ||
                it.stringType.contains("light", ignoreCase = true) ||
                it.stringType.contains("proximity", ignoreCase = true)
        } + listOfNotNull(sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY))

        labels.clear()
        for (s in wanted.distinct()) {
            val label = when (s) {
                defaultLight -> "light"
                defaultProx -> "prox"
                else -> if (s.type == Sensor.TYPE_GRAVITY) "gravity" else "s${s.type}"
            }
            val rate = if (s.type == Sensor.TYPE_GRAVITY) SensorManager.SENSOR_DELAY_UI
                else SensorManager.SENSOR_DELAY_FASTEST
            val ok = sensorManager.registerListener(this, s, rate)
            if (ok) labels[s] = label
            log.log("sensor", label, clean(s.name), clean(s.stringType),
                "registered=$ok maxRange=${s.maximumRange}")
        }

        if (withCamera) {
            camera.start { error ->
                log.log("info", if (error == null) "camera started" else "camera failed", clean(error ?: ""))
            }
        } else {
            log.log("info", "camera permission denied")
        }
        hudUntil = SystemClock.elapsedRealtime() + 5000
        handler.post(tick)
    }

    private fun stopSession() {
        handler.removeCallbacks(tick)
        sensorManager.unregisterListener(this)
        camera.stop()
        session?.let { it.log("info", "stop"); it.close() }
        session = null
        setHud(false)
    }

    private fun mark() {
        markCount++
        session?.log("mark", markCount)
        @Suppress("DEPRECATION")
        getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createOneShot(60, 180))
    }

    /** HUD on: readable text, normal-ish brightness. HUD off: pure black, minimum brightness. */
    private fun setHud(show: Boolean) {
        hudShown = show
        hud.visibility = if (show) TextView.VISIBLE else TextView.INVISIBLE
        window.attributes = window.attributes.apply { screenBrightness = if (show) 0.3f else 0.01f }
        session?.log("hud", if (show) "on" else "off")
    }

    override fun onSensorChanged(event: SensorEvent) {
        val label = labels[event.sensor] ?: return
        val v = event.values
        val tMs = event.timestamp / 1_000_000
        when (label) {
            "gravity" -> session?.logAt(tMs, label, f(v[0]), f(v[1]), f(v[2]))
            else -> session?.logAt(tMs, label, *v.take(3).map { f(it) }.toTypedArray())
        }
        latest[label] = v.take(3).joinToString(" ") { f(it) }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
        session?.log("accuracy", labels[sensor] ?: sensor.name, accuracy)
    }

    /** cam,<mean luma 0-255>,<exposure us>,<iso>,<scene brightness>  (camera thread) */
    private fun onFrame(fr: CameraBrightness.Frame) {
        session?.logAt(fr.tMs, "cam", f(fr.luma), fr.exposureUs, fr.iso, f(fr.scene))
        val text = "luma ${f(fr.luma)} exp ${fr.exposureUs}us iso ${fr.iso} scene ${f(fr.scene)}"
        handler.post { latest["cam"] = text }
    }

    private fun f(v: Number) = String.format(Locale.US, "%.2f", v.toDouble())
    private fun clean(s: String) = s.replace(',', ';')
}
