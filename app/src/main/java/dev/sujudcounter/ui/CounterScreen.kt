package dev.sujudcounter.ui

import android.Manifest
import android.content.pm.PackageManager
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sujudcounter.MainActivity
import dev.sujudcounter.R
import dev.sujudcounter.detect.SujudDetector
import dev.sujudcounter.prayer.PrayerFormat
import dev.sujudcounter.qibla.Qibla
import dev.sujudcounter.settings.AppSettings
import dev.sujudcounter.settings.SettingsStore
import dev.sujudcounter.settings.TextWeight

@Composable
fun CounterScreen(
    activity: MainActivity,
    settings: AppSettings,
    store: SettingsStore,
    onBack: () -> Unit,
    onOpen: (Screen) -> Unit,
) {
    val engine = activity.engine
    val state by engine.state.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    var showSettings by remember { mutableStateOf(false) }

    var cameraGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(activity, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { cameraGranted = it }
    LaunchedEffect(Unit) { if (!cameraGranted) askCamera.launch(Manifest.permission.CAMERA) }
    LaunchedEffect(settings.maxRakaat) { engine.maxRakaat = settings.maxRakaat }

    // Detect only while this screen is resumed.
    LifecycleResumeEffect(cameraGranted) {
        engine.setActive(cameraGranted)
        onPauseOrDispose { engine.setActive(false) }
    }

    // Keep the screen on, show over the lock screen, and apply the brightness setting.
    DisposableEffect(settings.brightness) {
        val window = activity.window
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        activity.setShowWhenLocked(true)
        window.attributes = window.attributes.apply {
            screenBrightness = settings.brightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
        onDispose {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity.setShowWhenLocked(false)
            window.attributes = window.attributes.apply {
                screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
        }
    }

    // Compass for the Qibla arrow.
    val compass = activity.compass
    val correction = settings.calibrationHere()?.offset ?: 0.0
    DisposableEffect(settings.latitude, settings.longitude, correction) {
        if (settings.hasLocation) {
            compass.setLocation(settings.latitude!!, settings.longitude!!, correction)
            compass.start()
        }
        onDispose { if (settings.hasLocation) compass.stop() }
    }
    val reading by compass.reading.collectAsStateWithLifecycle()

    val rakaat = settings.startNumber + state.sujud / 2
    val weight = when (settings.textWeight) {
        TextWeight.LIGHT -> FontWeight.Light
        TextWeight.NORMAL -> FontWeight.Normal
        TextWeight.BOLD -> FontWeight.Bold
    }

    GradientBackground {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = { onOpen(Screen.PRAYER) }) {
                    Icon(Icons.Filled.CalendarMonth, stringResource(R.string.prayer_schedule), tint = Palette.Text, modifier = Modifier.size(30.dp))
                }
                IconButton(onClick = { showSettings = true }) {
                    Icon(Icons.Filled.Settings, stringResource(R.string.settings), tint = Palette.Text, modifier = Modifier.size(30.dp))
                }
            }

            Spacer(Modifier.weight(0.3f))
            Text(
                PrayerFormat.number(rakaat, locale),
                color = Palette.Text, fontSize = (240 * settings.textScale).sp, fontWeight = weight,
                maxLines = 1, softWrap = false, lineHeight = (250 * settings.textScale).sp,
            )
            Text(stringResource(R.string.rakaat_label), color = Palette.TextDim, fontSize = 40.sp, fontWeight = weight)
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.sujud_count, PrayerFormat.number(state.sujud, locale)),
                color = Palette.Text, fontSize = 36.sp, fontWeight = weight,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                statusText(state, cameraGranted),
                color = if (state.maxReached) Palette.Warning else Palette.TextDim,
                fontSize = 17.sp, textAlign = TextAlign.Center,
            )
            if (!cameraGranted) {
                Button(onClick = { askCamera.launch(Manifest.permission.CAMERA) }) { Text(stringResource(R.string.grant_camera)) }
            }

            Spacer(Modifier.weight(0.4f))
            if (settings.hasLocation && compass.available) {
                val bearing = Qibla.bearing(settings.latitude!!, settings.longitude!!)
                val heading = reading.heading
                QiblaArrow(
                    rotation = heading?.let { Qibla.delta(bearing, it).toFloat() },
                    modifier = Modifier.size(64.dp),
                )
                Text(stringResource(R.string.qibla), color = Palette.TextDim, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.weight(0.3f))

            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), Palette.BackBg, Palette.BackFg, Modifier.weight(1f), onBack)
                PillButton(
                    if (state.paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    stringResource(if (state.paused) R.string.resume else R.string.pause),
                    Palette.PauseBg, Palette.PauseFg, Modifier.weight(1f),
                ) { engine.setPaused(!state.paused) }
                PillButton(Icons.Filled.Refresh, stringResource(R.string.reset), Palette.ResetBg, Palette.ResetFg, Modifier.weight(1f)) {
                    engine.reset()
                }
            }
        }
    }

    if (showSettings) SettingsSheet(settings, store, onDismiss = { showSettings = false })
}

@Composable
private fun statusText(state: dev.sujudcounter.detect.CounterEngine.State, cameraGranted: Boolean): String = when {
    !cameraGranted -> stringResource(R.string.camera_needed)
    state.cameraError != null -> stringResource(R.string.camera_failed, state.cameraError)
    state.maxReached -> stringResource(R.string.status_max_reached)
    state.paused -> stringResource(R.string.status_paused)
    else -> when (state.detector) {
        SujudDetector.State.NOT_FLAT -> stringResource(R.string.status_place_phone)
        SujudDetector.State.ARMING -> stringResource(R.string.status_hold_still)
        SujudDetector.State.UP -> stringResource(R.string.status_ready)
        SujudDetector.State.DOWN -> stringResource(R.string.status_sujud)
    }
}

@Composable
private fun PillButton(icon: ImageVector, label: String, bg: Color, fg: Color, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.height(64.dp),
        shape = RoundedCornerShape(32.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
        colors = ButtonDefaults.buttonColors(containerColor = bg, contentColor = fg),
    ) {
        Icon(icon, null, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 18.sp, maxLines = 1, softWrap = false)
    }
}
