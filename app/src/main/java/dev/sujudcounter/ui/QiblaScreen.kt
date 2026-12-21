package dev.sujudcounter.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sujudcounter.R
import dev.sujudcounter.prayer.PrayerFormat
import dev.sujudcounter.qibla.Compass
import dev.sujudcounter.qibla.Qibla
import dev.sujudcounter.settings.AppSettings
import dev.sujudcounter.settings.SettingsStore
import kotlin.math.abs
import kotlin.math.roundToInt

private const val ALIGNED_DEG = 3.0

@Composable
fun QiblaScreen(compass: Compass, settings: AppSettings, store: SettingsStore, onBack: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }

    val correction = settings.calibrationHere()?.offset ?: 0.0
    DisposableEffect(settings.latitude, settings.longitude, correction) {
        if (settings.hasLocation) compass.setLocation(settings.latitude!!, settings.longitude!!, correction)
        compass.start()
        onDispose { compass.stop() }
    }

    GradientBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                TopBar(stringResource(R.string.qibla), onBack)
                LocationBar(settings)
            }
            Gap(8)
            PrimaryTabRow(selectedTabIndex = tab, containerColor = androidx.compose.ui.graphics.Color.Transparent) {
                listOf(R.string.tab_compass, R.string.tab_map, R.string.tab_sun).forEachIndexed { i, label ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(stringResource(label), fontSize = 16.sp) })
                }
            }
            if (!settings.hasLocation) return@Column
            when (tab) {
                0 -> CompassTab(compass, settings)
                1 -> QiblaMapTab(settings.latitude!!, settings.longitude!!)
                2 -> SunTab(compass, settings, store)
            }
        }
    }
}

@Composable
private fun CompassTab(compass: Compass, settings: AppSettings) {
    val locale = LocalConfiguration.current.locales[0]
    var showGuide by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    fun n(v: Number) = PrayerFormat.number(v, locale)
    val r by compass.reading.collectAsStateWithLifecycle()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Gap()
        if (!compass.available) {
            Text(stringResource(R.string.no_compass), color = Palette.Warning)
            return@Column
        }
        val bearing = Qibla.bearing(settings.latitude!!, settings.longitude!!)
        val heading = r.heading
        val delta = heading?.let { Qibla.delta(bearing, it) }
        val aligned = delta != null && abs(delta) <= ALIGNED_DEG && !r.interference

        LaunchedEffect(aligned) { if (aligned) haptics.performHapticFeedback(HapticFeedbackType.LongPress) }

        CompassDial(
            heading = (heading ?: 0.0).toFloat(),
            qiblaBearing = bearing.toFloat(),
            aligned = aligned,
            modifier = Modifier.fillMaxWidth(0.85f).aspectRatio(1f),
            labels = listOf("N", "E", "S", "W"),
        )
        Gap()
        Text(
            when {
                delta == null -> ""
                aligned -> stringResource(R.string.facing_qibla)
                delta > 0 -> stringResource(R.string.turn_right, n(delta.roundToInt()))
                else -> stringResource(R.string.turn_left, n((-delta).roundToInt()))
            },
            color = if (aligned) Palette.Good else Palette.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold,
        )
        Text(
            stringResource(if (r.trueNorth) R.string.qibla_bearing else R.string.qibla_bearing_magnetic, n(bearing.roundToInt())),
            color = Palette.TextDim, fontSize = 16.sp,
        )
        Gap()

        Card {
            if (r.correction != 0.0) {
                Text(stringResource(R.string.compass_sun_corrected, n((r.correction * 10).roundToInt() / 10.0)), color = Palette.Good)
            }
            Text(
                r.accuracyDeg?.let { stringResource(R.string.compass_accuracy, n(it.roundToInt())) }
                    ?: stringResource(R.string.compass_accuracy_unknown),
                color = if (r.needsCalibration) Palette.Warning else Palette.Text,
            )
            if (r.needsCalibration) Warning(stringResource(R.string.needs_calibration))
            if (r.interference) Warning(stringResource(R.string.interference))
            if (r.awkwardTilt) Warning(stringResource(R.string.hold_flat))
            r.declination?.let {
                Text(stringResource(R.string.declination_note, n((it * 10).roundToInt() / 10.0)), color = Palette.TextDim, fontSize = 14.sp)
            }
            Text(
                stringResource(R.string.distance_kaaba, n(Qibla.distanceKm(settings.latitude, settings.longitude).roundToInt())),
                color = Palette.TextDim, fontSize = 14.sp,
            )
            Text(stringResource(R.string.compass_tip), color = Palette.TextDim, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
        }
        Gap()
        OutlinedButton(onClick = { showGuide = true }) { Text(stringResource(R.string.compass_guide)) }
        Gap(24)
    }
    if (showGuide) CalibrationDialog { showGuide = false }
}

@Composable
fun Warning(text: String) {
    Text(text, color = Palette.Warning, fontSize = 14.sp, textAlign = TextAlign.Start, modifier = Modifier.padding(top = 6.dp))
}
