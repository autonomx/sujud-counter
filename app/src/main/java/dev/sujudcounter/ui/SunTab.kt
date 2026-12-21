package dev.sujudcounter.ui

import android.Manifest
import android.content.pm.PackageManager
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sujudcounter.R
import dev.sujudcounter.prayer.PrayerFormat
import dev.sujudcounter.qibla.Compass
import dev.sujudcounter.qibla.Qibla
import dev.sujudcounter.qibla.SunPosition
import dev.sujudcounter.settings.AppSettings
import dev.sujudcounter.settings.Calibration
import dev.sujudcounter.settings.SettingsStore
import dev.sujudcounter.settings.distanceM
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/** Elevation mismatch above which we doubt the user is aiming at the sun. */
private const val MAX_ELEVATION_MISMATCH = 6.0

@Composable
fun SunTab(compass: Compass, settings: AppSettings, store: SettingsStore) {
    val locale = LocalConfiguration.current.locales[0]
    val zone = ZoneId.systemDefault()
    val lat = settings.latitude!!
    val lon = settings.longitude!!
    fun n(v: Number) = PrayerFormat.number(v, locale)
    var aiming by remember { mutableStateOf(false) }
    var savedMessage by remember { mutableStateOf<String?>(null) }

    val now by produceState(Instant.now()) { while (true) { delay(15_000); value = Instant.now() } }
    val sun = SunPosition.at(now, lat, lon)
    val today = LocalDate.now(zone)
    val days = remember(today, lat, lon) {
        listOf(today, today.plusDays(1)).map { it to SunPosition.qiblaMoments(it, lat, lon, zone) }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(stringResource(R.string.sun_intro), color = Palette.TextDim, fontSize = 14.sp)
        Gap()
        Card {
            Text(
                if (SunPosition.isUp(sun)) stringResource(R.string.sun_now, n(sun.azimuth.roundToInt()), n(sun.altitude.roundToInt()))
                else stringResource(R.string.sun_below),
                color = Palette.Text,
            )
        }
        Gap()
        days.forEachIndexed { i, (_, moments) ->
            Card {
                Text(
                    stringResource(if (i == 0) R.string.qibla_times_today else R.string.qibla_times_tomorrow),
                    color = Palette.Mint, fontWeight = FontWeight.Bold,
                )
                if (moments.isEmpty()) Text(stringResource(R.string.no_sun_alignment), color = Palette.TextDim, fontSize = 14.sp)
                moments.forEach { m ->
                    val t = PrayerFormat.time(m.time, locale)
                    val past = i == 0 && m.time.toInstant().isBefore(now)
                    Text(
                        stringResource(
                            if (m.alignment == SunPosition.Alignment.FACE_SUN) R.string.sun_ahead else R.string.sun_behind, t
                        ),
                        color = if (past) Palette.TextDim else Palette.Text, fontSize = 16.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
            Gap()
        }

        Card {
            Text(stringResource(R.string.calibrate_with_sun), color = Palette.Mint, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.calibrate_with_sun_help), color = Palette.TextDim, fontSize = 14.sp)
            val here = settings.calibrationHere()
            if (here != null) {
                Gap(8)
                Text(
                    stringResource(
                        R.string.calibration_saved, n((here.offset * 10).roundToInt() / 10.0),
                        DateUtils.getRelativeTimeSpanString(here.time).toString(),
                    ),
                    color = Palette.Good,
                )
                TextButton(onClick = { store.update { s -> s.copy(calibrations = s.calibrations - here) } }) {
                    Text(stringResource(R.string.remove))
                }
            }
            savedMessage?.let { Text(it, color = Palette.Good, modifier = Modifier.padding(top = 6.dp)) }
            Gap(8)
            Button(onClick = { aiming = true }, enabled = SunPosition.isUp(sun) && compass.available) {
                Text(stringResource(R.string.calibrate_with_sun))
            }
            if (!SunPosition.isUp(sun)) Text(stringResource(R.string.sun_not_up), color = Palette.TextDim, fontSize = 13.sp)
        }
        Gap(24)
    }

    if (aiming) {
        val savedText = stringResource(R.string.sun_calibrated)
        SunAimDialog(compass, lat, lon, onDismiss = { aiming = false }) { offset ->
            store.update { s ->
                // Replace any calibration close to this spot.
                val others = s.calibrations.filter { distanceM(lat, lon, it.latitude, it.longitude) > Calibration.RADIUS_M }
                s.copy(calibrations = (others + Calibration(lat, lon, offset, System.currentTimeMillis())).takeLast(20))
            }
            savedMessage = savedText.format(PrayerFormat.number((offset * 10).roundToInt() / 10.0, locale))
            aiming = false
        }
    }
}

/**
 * Full-screen back-camera view with a target ring. The user puts the sun in the ring and
 * taps the button; the compass correction is (true sun azimuth - measured camera heading).
 */
@Composable
private fun SunAimDialog(compass: Compass, lat: Double, lon: Double, onDismiss: () -> Unit, onCalibrated: (Double) -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    fun n(v: Number) = PrayerFormat.number(v, locale)
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val r by compass.reading.collectAsStateWithLifecycle()
    val now by produceState(Instant.now()) { while (true) { delay(1000); value = Instant.now() } }
    val sun = SunPosition.at(now, lat, lon)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }
            if (granted) CameraPreview(Modifier.fillMaxSize())
            // Target ring in the centre of the preview.
            Canvas(Modifier.size(120.dp).align(Alignment.Center)) {
                drawCircle(Palette.Mint, size.minDimension / 2, style = Stroke(6f))
                drawLine(Palette.Mint, Offset(center.x - 20, center.y), Offset(center.x + 20, center.y), 3f)
                drawLine(Palette.Mint, Offset(center.x, center.y - 20), Offset(center.x, center.y + 20), 3f)
            }
            Column(
                Modifier.fillMaxWidth().statusBarsPadding().background(Color(0xAA000000)).padding(16.dp),
            ) {
                Text(stringResource(R.string.sun_aim_title), color = Palette.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.sun_aim_help), color = Palette.TextDim, fontSize = 14.sp)
            }
            val camHeading = r.rawCameraHeading
            val elevationMismatch = sun.altitude - r.cameraElevation
            Column(
                Modifier.fillMaxWidth().align(Alignment.BottomCenter).navigationBarsPadding()
                    .background(Color(0xAA000000)).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(
                        R.string.sun_aim_status,
                        n(sun.azimuth.roundToInt()), n(sun.altitude.roundToInt()),
                        n((camHeading ?: 0.0).roundToInt()), n(r.cameraElevation.roundToInt()),
                    ),
                    color = Palette.Text, fontSize = 14.sp,
                )
                if (abs(elevationMismatch) > MAX_ELEVATION_MISMATCH) {
                    Warning(stringResource(R.string.sun_aim_mismatch, n(abs(elevationMismatch).roundToInt())))
                }
                if (r.interference) Warning(stringResource(R.string.interference))
                Gap(8)
                Row {
                    OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                    HGap(12)
                    Button(
                        enabled = camHeading != null && abs(elevationMismatch) <= MAX_ELEVATION_MISMATCH,
                        onClick = { camHeading?.let { onCalibrated(Qibla.delta(sun.azimuth, it)) } },
                    ) { Text(stringResource(R.string.sun_aim_button)) }
                }
            }
        }
    }
}

@Composable
private fun CameraPreview(modifier: Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember { PreviewView(context) }
    DisposableEffect(owner) {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
        future.addListener({
            provider = future.get()
            runCatching { provider?.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview) }
        }, ContextCompat.getMainExecutor(context))
        onDispose { provider?.unbind(preview) }
    }
    AndroidView(factory = { view }, modifier = modifier)
}
