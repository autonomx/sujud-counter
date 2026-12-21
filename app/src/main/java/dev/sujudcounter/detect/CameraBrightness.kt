package dev.sujudcounter.detect

import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.os.SystemClock
import android.util.Size
import androidx.activity.ComponentActivity
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

/**
 * Front-camera brightness meter. Delivers one [Frame] per camera frame (~30 fps) on a
 * background thread.
 *
 * scene = mean luma / (exposure ms * ISO/100): roughly proportional to the light reaching
 * the camera, independent of what auto-exposure is doing.
 */
class CameraBrightness(
    private val activity: ComponentActivity,
    private val onFrame: (Frame) -> Unit,
) {
    data class Frame(val tMs: Long, val luma: Double, val exposureUs: Long, val iso: Int, val scene: Double)

    private val executor = Executors.newSingleThreadExecutor()
    private var provider: ProcessCameraProvider? = null
    private var running = false

    @Volatile private var exposureNs = 0L
    @Volatile private var iso = 0

    @OptIn(ExperimentalCamera2Interop::class)
    fun start(onResult: (error: String?) -> Unit) {
        running = true
        val future = ProcessCameraProvider.getInstance(activity)
        future.addListener({
            if (!running) return@addListener // stopped before the provider was ready
            val p = future.get()
            provider = p
            val builder = ImageAnalysis.Builder()
                .setResolutionSelector(
                    ResolutionSelector.Builder().setResolutionStrategy(
                        ResolutionStrategy(Size(320, 240), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                    ).build()
                )
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            Camera2Interop.Extender(builder).setSessionCaptureCallback(
                object : CameraCaptureSession.CaptureCallback() {
                    override fun onCaptureCompleted(
                        s: CameraCaptureSession, r: CaptureRequest, result: TotalCaptureResult
                    ) {
                        result.get(CaptureResult.SENSOR_EXPOSURE_TIME)?.let { exposureNs = it }
                        result.get(CaptureResult.SENSOR_SENSITIVITY)?.let { iso = it }
                    }
                }
            )
            val analysis = builder.build()
            analysis.setAnalyzer(executor) { analyze(it) }
            try {
                p.unbindAll()
                p.bindToLifecycle(activity, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
                onResult(null)
            } catch (e: Exception) {
                onResult(e.toString())
            }
        }, ContextCompat.getMainExecutor(activity))
    }

    fun stop() {
        running = false
        provider?.unbindAll()
    }

    fun shutdown() {
        stop()
        executor.shutdown()
    }

    private fun analyze(image: ImageProxy) {
        val plane = image.planes[0]
        val buf = plane.buffer
        val rowStride = plane.rowStride
        val pixStride = plane.pixelStride
        var sum = 0L
        var n = 0
        var y = 0
        while (y < image.height) {
            var x = 0
            while (x < image.width) {
                sum += buf.get(y * rowStride + x * pixStride).toInt() and 0xFF
                n++
                x += 4
            }
            y += 4
        }
        image.close()
        val luma = if (n > 0) sum.toDouble() / n else 0.0
        val exp = exposureNs
        val sens = iso
        val scene = if (exp > 0 && sens > 0) luma / (exp / 1e6) / (sens / 100.0) else -1.0
        onFrame(Frame(SystemClock.elapsedRealtime(), luma, exp / 1000, sens, scene))
    }
}
