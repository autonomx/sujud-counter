package dev.sujudcounter.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import dev.sujudcounter.R
import dev.sujudcounter.location.LocationHelper
import dev.sujudcounter.prayer.PrayerAlarms
import dev.sujudcounter.settings.AppSettings
import kotlinx.coroutines.launch
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols

@Composable
fun TopBar(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), tint = Palette.Text)
        }
        Text(title, color = Palette.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Palette.Card).padding(16.dp),
    ) { content() }
}

private const val STALE_MS = 6 * 60 * 60 * 1000L

/** Location status with permission request and refresh; refreshes automatically when stale. */
@Composable
fun LocationBar(settings: AppSettings) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var permitted by remember { mutableStateOf(LocationHelper.hasPermission(context)) }

    fun refresh() {
        busy = true; failed = false
        scope.launch {
            val loc = LocationHelper.refresh(context)
            busy = false
            failed = loc == null
            if (loc != null) PrayerAlarms.reschedule(context)
        }
    }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        permitted = result.values.any { it }
        if (permitted) refresh()
    }

    LaunchedEffect(permitted) {
        if (permitted && (!settings.hasLocation || System.currentTimeMillis() - settings.locationTime > STALE_MS)) refresh()
    }

    Card {
        if (!permitted && !settings.hasLocation) {
            Text(stringResource(R.string.location_needed), color = Palette.Text)
            Spacer(Modifier.height(8.dp))
            Button(onClick = {
                ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }) { Text(stringResource(R.string.use_my_location)) }
            return@Card
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                when {
                    busy -> Text(stringResource(R.string.locating), color = Palette.TextDim)
                    settings.hasLocation -> {
                        val fmt = DecimalFormat("0.000", DecimalFormatSymbols.getInstance(locale))
                        Text(
                            stringResource(R.string.location_value, fmt.format(settings.latitude), fmt.format(settings.longitude)),
                            color = Palette.TextDim, fontSize = 14.sp,
                        )
                    }
                }
                if (failed) Text(stringResource(R.string.location_unavailable), color = Palette.Warning, fontSize = 14.sp)
            }
            IconButton(onClick = {
                if (permitted) refresh()
                else ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }) {
                Icon(Icons.Filled.MyLocation, stringResource(R.string.update_location), tint = Palette.Mint, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
fun Gap(h: Int = 12) = Spacer(Modifier.height(h.dp))

@Composable
fun HGap(w: Int = 12) = Spacer(Modifier.width(w.dp))
