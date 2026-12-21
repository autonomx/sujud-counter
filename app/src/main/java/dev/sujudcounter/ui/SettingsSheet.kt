package dev.sujudcounter.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sujudcounter.R
import dev.sujudcounter.prayer.PrayerFormat
import dev.sujudcounter.settings.AppSettings
import dev.sujudcounter.settings.SettingsStore
import dev.sujudcounter.settings.TextWeight

private enum class Dialog { BRIGHTNESS, TEXT_SIZE, TEXT_STYLE, START_NUMBER, MAX_RAKAAT, COMPASS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(settings: AppSettings, store: SettingsStore, onDismiss: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    var dialog by remember { mutableStateOf<Dialog?>(null) }
    fun n(v: Int) = PrayerFormat.number(v, locale)

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Palette.Sheet,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Text(
            stringResource(R.string.settings), color = Palette.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        SettingRow(Icons.Filled.BrightnessMedium, stringResource(R.string.adjust_brightness),
            if (settings.brightness == null) stringResource(R.string.use_phone_brightness)
            else PrayerFormat.number((settings.brightness * 100).toInt(), locale) + "%") { dialog = Dialog.BRIGHTNESS }
        SettingRow(Icons.Filled.FormatSize, stringResource(R.string.adjust_text_size),
            PrayerFormat.number((settings.textScale * 100).toInt(), locale) + "%") { dialog = Dialog.TEXT_SIZE }
        SettingRow(Icons.Filled.FormatBold, stringResource(R.string.text_style), stringResource(weightLabel(settings.textWeight))) {
            dialog = Dialog.TEXT_STYLE
        }
        SettingRow(Icons.Filled.RadioButtonChecked, stringResource(R.string.starting_number),
            stringResource(R.string.start_from, n(settings.startNumber))) { dialog = Dialog.START_NUMBER }
        SettingRow(Icons.Filled.Flag, stringResource(R.string.max_rakaat),
            if (settings.maxRakaat == 0) stringResource(R.string.unlimited_default)
            else stringResource(R.string.n_rakaat, n(settings.maxRakaat))) { dialog = Dialog.MAX_RAKAAT }
        SettingRow(Icons.Filled.Explore, stringResource(R.string.compass_guide), null) { dialog = Dialog.COMPASS }
        Spacer(Modifier.height(24.dp))
    }

    val close = { dialog = null }
    when (dialog) {
        Dialog.BRIGHTNESS -> SimpleDialog(R.string.adjust_brightness, close) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.use_phone_brightness), Modifier.weight(1f))
                Switch(
                    checked = settings.brightness == null,
                    onCheckedChange = { system -> store.update { it.copy(brightness = if (system) null else 0.6f) } },
                )
            }
            if (settings.brightness != null) {
                Slider(
                    value = settings.brightness,
                    onValueChange = { v -> store.update { it.copy(brightness = v) } },
                    valueRange = 0.05f..1f,
                )
            }
        }
        Dialog.TEXT_SIZE -> SimpleDialog(R.string.adjust_text_size, close) {
            Slider(
                value = settings.textScale,
                onValueChange = { v -> store.update { it.copy(textScale = v) } },
                valueRange = 0.5f..1.4f,
            )
            Text(PrayerFormat.number((settings.textScale * 100).toInt(), locale) + "%", color = Palette.TextDim)
        }
        Dialog.TEXT_STYLE -> SimpleDialog(R.string.text_style, close) {
            TextWeight.entries.forEach { w ->
                Choice(stringResource(weightLabel(w)), null, settings.textWeight == w) { store.update { it.copy(textWeight = w) } }
            }
        }
        Dialog.START_NUMBER -> SimpleDialog(R.string.starting_number, close) {
            Choice(stringResource(R.string.start_from, n(0)), stringResource(R.string.start_from_0_hint), settings.startNumber == 0) {
                store.update { it.copy(startNumber = 0) }
            }
            Choice(stringResource(R.string.start_from, n(1)), stringResource(R.string.start_from_1_hint), settings.startNumber == 1) {
                store.update { it.copy(startNumber = 1) }
            }
        }
        Dialog.MAX_RAKAAT -> SimpleDialog(R.string.max_rakaat, close) {
            Text(stringResource(R.string.max_rakaat_hint), color = Palette.TextDim, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(listOf(0) + (1..12).toList()) { v ->
                    Choice(
                        if (v == 0) stringResource(R.string.unlimited_default) else stringResource(R.string.n_rakaat, n(v)),
                        null, settings.maxRakaat == v,
                    ) { store.update { it.copy(maxRakaat = v) } }
                }
            }
        }
        Dialog.COMPASS -> CalibrationDialog(close)
        null -> Unit
    }
}

@Composable
fun CalibrationDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
        title = { Text(stringResource(R.string.calibration_title)) },
        text = {
            Column {
                FigureEightGuide(Modifier.fillMaxWidth().height(120.dp))
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.calibration_body), lineHeight = 22.sp)
            }
        },
    )
}

private fun weightLabel(w: TextWeight) = when (w) {
    TextWeight.LIGHT -> R.string.text_light
    TextWeight.NORMAL -> R.string.text_normal
    TextWeight.BOLD -> R.string.text_bold
}

@Composable
private fun SettingRow(icon: ImageVector, title: String, subtitle: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Palette.Text, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(24.dp))
        Column {
            Text(title, color = Palette.Text, fontSize = 19.sp)
            if (subtitle != null) Text(subtitle, color = Palette.TextDim, fontSize = 15.sp)
        }
    }
}

@Composable
private fun SimpleDialog(title: Int, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
        title = { Text(stringResource(title)) },
        text = { Column { content() } },
    )
}

@Composable
private fun Choice(label: String, hint: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column {
            Text(label, fontSize = 17.sp)
            if (hint != null) Text(hint, fontSize = 13.sp, color = Palette.TextDim)
        }
    }
}
