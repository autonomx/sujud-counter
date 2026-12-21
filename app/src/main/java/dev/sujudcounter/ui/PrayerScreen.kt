package dev.sujudcounter.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.sujudcounter.R
import dev.sujudcounter.prayer.Prayer
import dev.sujudcounter.prayer.PrayerAlarms
import dev.sujudcounter.prayer.PrayerCalculator
import dev.sujudcounter.prayer.PrayerFormat
import dev.sujudcounter.prayer.PrayerMethod
import dev.sujudcounter.settings.AppSettings
import dev.sujudcounter.settings.SettingsStore
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

@Composable
fun PrayerScreen(settings: AppSettings, store: SettingsStore, onBack: () -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val zone = ZoneId.systemDefault()
    var date by rememberSaveable { mutableStateOf(LocalDate.now(zone)) }
    var showMethod by remember { mutableStateOf(false) }
    val now by produceState(ZonedDateTime.now(zone)) {
        while (true) { delay(20_000); value = ZonedDateTime.now(zone) }
    }

    var canNotify by remember { mutableStateOf(PrayerAlarms.canNotify(context)) }
    var canExact by remember { mutableStateOf(PrayerAlarms.canScheduleExact(context)) }
    LifecycleResumeEffect(Unit) {
        canNotify = PrayerAlarms.canNotify(context)
        canExact = PrayerAlarms.canScheduleExact(context)
        onPauseOrDispose {}
    }
    var pendingToggle by remember { mutableStateOf<Prayer?>(null) }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        canNotify = ok
        pendingToggle?.let { p -> if (ok) toggle(store, p, context) }
        pendingToggle = null
    }

    GradientBackground {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        ) {
            TopBar(stringResource(R.string.prayer_schedule), onBack)
            LocationBar(settings)
            Gap()

            if (!settings.hasLocation) return@Column
            val day = remember(date, settings.latitude, settings.longitude, settings.method) {
                PrayerCalculator.compute(date, settings.latitude!!, settings.longitude!!, zone, settings.method)
            }
            val dayStart = date.atStartOfDay(zone)

            // Date header with day navigation.
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { date = date.minusDays(1) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.previous_day), tint = Palette.Text)
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(PrayerFormat.gregorian(dayStart, locale), color = Palette.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(PrayerFormat.hijri(dayStart.plusHours(12), locale), color = Palette.TextDim, fontSize = 14.sp)
                        if (locale.language == "fa") {
                            Text(PrayerFormat.solarHijri(dayStart.plusHours(12), locale), color = Palette.TextDim, fontSize = 14.sp)
                        }
                        if (date != LocalDate.now(zone)) {
                            Text(
                                stringResource(R.string.today), color = Palette.Mint, fontSize = 14.sp,
                                modifier = Modifier.clickable { date = LocalDate.now(zone) }.padding(4.dp),
                            )
                        }
                    }
                    IconButton(onClick = { date = date.plusDays(1) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next_day), tint = Palette.Text)
                    }
                }
            }
            Gap()

            // Next prayer countdown (today only).
            val next = PrayerAlarms.run {
                day.times.entries.filter { it.key.notifiable && it.value.isAfter(now) }.minByOrNull { it.value }
            }
            if (date == LocalDate.now(zone) && next != null) {
                val left = Duration.between(now, next.value)
                val h = left.toHours()
                val m = left.toMinutesPart()
                val dur = if (h > 0) stringResource(R.string.duration_hm, PrayerFormat.number(h, locale), PrayerFormat.number(m, locale))
                else stringResource(R.string.duration_m, PrayerFormat.number(m.coerceAtLeast(1), locale))
                Text(
                    stringResource(R.string.next_prayer_in, stringResource(PrayerAlarms.prayerName(next.key)), dur),
                    color = Palette.Mint, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
                Gap(8)
            }

            Card {
                day.times.forEach { (prayer, time) ->
                    val isNext = date == LocalDate.now(zone) && next?.key == prayer
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(if (isNext) Palette.Teal.copy(alpha = 0.18f) else androidx.compose.ui.graphics.Color.Transparent)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(PrayerAlarms.prayerName(prayer)), Modifier.weight(1f),
                            color = if (prayer.notifiable) Palette.Text else Palette.TextDim,
                            fontSize = 18.sp, fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal,
                        )
                        Text(
                            PrayerFormat.time(time, locale),
                            color = if (prayer.notifiable) Palette.Text else Palette.TextDim,
                            fontSize = 20.sp, fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal,
                        )
                        if (prayer.notifiable) {
                            val on = prayer in settings.notify
                            IconButton(onClick = {
                                if (!on && !canNotify) {
                                    pendingToggle = prayer
                                    askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else toggle(store, prayer, context)
                            }) {
                                Icon(
                                    if (on) Icons.Filled.Notifications else Icons.Filled.NotificationsNone,
                                    stringResource(if (on) R.string.reminder_on else R.string.reminder_off),
                                    tint = if (on) Palette.Mint else Palette.TextDim,
                                )
                            }
                        } else {
                            HGap(48)
                        }
                    }
                }
            }
            Text(stringResource(R.string.midnight_note), color = Palette.TextDim, fontSize = 13.sp, modifier = Modifier.padding(8.dp))

            if (settings.notify.isNotEmpty() && !canNotify) {
                Card { Text(stringResource(R.string.notifications_denied), color = Palette.Warning) }
                Gap()
            }
            if (settings.notify.isNotEmpty() && !canExact) {
                Card {
                    Text(stringResource(R.string.exact_alarm_hint), color = Palette.Text)
                    TextButton(onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                        )
                    }) { Text(stringResource(R.string.allow)) }
                }
                Gap()
            }

            Card(Modifier.clickable { showMethod = true }) {
                Text(stringResource(R.string.calculation_method), color = Palette.TextDim, fontSize = 14.sp)
                Text(stringResource(methodName(settings.method)), color = Palette.Text, fontSize = 17.sp)
            }
            Gap(24)
        }
    }

    if (showMethod) {
        AlertDialog(
            onDismissRequest = { showMethod = false },
            confirmButton = { TextButton(onClick = { showMethod = false }) { Text(stringResource(R.string.ok)) } },
            title = { Text(stringResource(R.string.calculation_method)) },
            text = {
                Column {
                    PrayerMethod.entries.forEach { m ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                store.update { it.copy(method = m) }; PrayerAlarms.reschedule(context)
                            }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = settings.method == m, onClick = {
                                store.update { it.copy(method = m) }; PrayerAlarms.reschedule(context)
                            })
                            Text(stringResource(methodName(m)))
                        }
                    }
                }
            },
        )
    }
}

private fun toggle(store: SettingsStore, p: Prayer, context: android.content.Context) {
    store.update { s -> s.copy(notify = if (p in s.notify) s.notify - p else s.notify + p) }
    PrayerAlarms.reschedule(context)
}

private fun methodName(m: PrayerMethod) = when (m) {
    PrayerMethod.TEHRAN -> R.string.method_tehran
    PrayerMethod.JAFARI -> R.string.method_jafari
}
