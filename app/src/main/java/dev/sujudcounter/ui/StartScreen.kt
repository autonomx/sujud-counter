package dev.sujudcounter.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sujudcounter.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StartScreen(onStart: () -> Unit, onOpen: (Screen) -> Unit, onLanguage: (String) -> Unit) {
    var showMenu by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showLanguage by remember { mutableStateOf(false) }

    GradientBackground {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.clip(RoundedCornerShape(20.dp)).clickable { showLanguage = true }.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Language, null, tint = Palette.Mint)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.language_name), color = Palette.Mint, fontSize = 18.sp)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { showAbout = true }) {
                    Icon(Icons.Outlined.Info, stringResource(R.string.about), tint = Palette.Text)
                }
                IconButton(onClick = { showMenu = true }) {
                    Icon(Icons.Filled.Menu, stringResource(R.string.menu), tint = Palette.Text)
                }
            }

            Spacer(Modifier.height(28.dp))
            Text(
                stringResource(R.string.app_name),
                color = Palette.Text, fontSize = 36.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(32.dp))

            Box(
                Modifier
                    .size(220.dp)
                    .clip(CircleShape)
                    .background(Palette.Teal)
                    .clickable(onClick = onStart),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.start), color = Palette.OnTeal, fontSize = 40.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(28.dp))
            Text(
                stringResource(R.string.start_instruction),
                color = Palette.TextDim, fontSize = 17.sp, textAlign = TextAlign.Center, lineHeight = 24.sp,
            )
            Spacer(Modifier.height(20.dp))
            PlacementIllustration(Modifier.fillMaxWidth(0.75f).aspectRatio(0.8f))
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showMenu) {
        ModalBottomSheet(onDismissRequest = { showMenu = false }, containerColor = Palette.Sheet,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Text(
                stringResource(R.string.quick_access), color = Palette.Text, fontSize = 20.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            MenuRow(Icons.Filled.Schedule, R.string.prayer_schedule, R.string.prayer_schedule_sub) {
                showMenu = false; onOpen(Screen.PRAYER)
            }
            MenuRow(Icons.Filled.Explore, R.string.qibla, R.string.qibla_sub) {
                showMenu = false; onOpen(Screen.QIBLA)
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            confirmButton = { TextButton(onClick = { showAbout = false }) { Text(stringResource(R.string.ok)) } },
            title = { Text(stringResource(R.string.app_name)) },
            text = { Text(stringResource(R.string.about_body)) },
        )
    }

    if (showLanguage) {
        AlertDialog(
            onDismissRequest = { showLanguage = false },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showLanguage = false }) { Text(stringResource(R.string.cancel)) } },
            title = { Text(stringResource(R.string.choose_language)) },
            text = {
                Column {
                    listOf("en" to "English", "fa" to "فارسی").forEach { (tag, label) ->
                        Text(
                            label, fontSize = 20.sp, color = Palette.Text,
                            modifier = Modifier.fillMaxWidth().clickable { showLanguage = false; onLanguage(tag) }
                                .padding(vertical = 14.dp),
                        )
                    }
                }
            },
        )
    }
}

@Composable
fun MenuRow(icon: ImageVector, title: Int, subtitle: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Palette.Mint, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(20.dp))
        Column {
            Text(stringResource(title), color = Palette.Text, fontSize = 18.sp)
            Text(stringResource(subtitle), color = Palette.TextDim, fontSize = 14.sp)
        }
    }
}

/** Own drawing: prayer mat seen from above, with where the phone goes. */
@Composable
private fun PlacementIllustration(modifier: Modifier) {
    val head = stringResource(R.string.illustration_head)
    val knees = stringResource(R.string.illustration_knees)
    val phone = stringResource(R.string.illustration_phone)
    Box(modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF123524))) {
        val measurer = rememberTextMeasurer()
        Canvas(Modifier.fillMaxSize().padding(20.dp)) {
            fun label(text: String, color: Color, center: Offset) {
                val layout = measurer.measure(text, TextStyle(color = color, fontSize = 13.sp))
                drawText(layout, topLeft = Offset(center.x - layout.size.width / 2, center.y - layout.size.height / 2))
            }
            val w = size.width
            val h = size.height
            val matW = w * 0.62f
            val left = (w - matW) / 2
            // Mat with an arch at the top.
            drawRoundRect(Color(0xFF1E5A35), Offset(left, h * 0.08f), Size(matW, h * 0.86f), CornerRadius(18f, 18f))
            drawRoundRect(
                Color(0xFF8BC34A), Offset(left + 10, h * 0.08f + 10), Size(matW - 20, h * 0.86f - 20),
                CornerRadius(14f, 14f), style = Stroke(3f),
            )
            drawArc(
                Color(0xFF8BC34A), 180f, 180f, false, Offset(left + matW * 0.2f, h * 0.12f),
                Size(matW * 0.6f, h * 0.18f), style = Stroke(5f),
            )
            // Phone at chest position, with a dashed ring.
            val pw = matW * 0.26f
            val ph = pw * 1.9f
            val pc = Offset(w / 2, h * 0.52f)
            drawRoundRect(Color(0xFFE0E6E2), Offset(pc.x - pw / 2, pc.y - ph / 2), Size(pw, ph), CornerRadius(10f, 10f))
            drawRoundRect(Palette.Teal, Offset(pc.x - pw / 2 + 6, pc.y - ph / 2 + 6), Size(pw - 12, ph - 12), CornerRadius(6f, 6f))
            drawCircle(
                Palette.Mint, radius = ph * 0.75f, center = pc,
                style = Stroke(4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f))),
            )
            label(head, Palette.Text, Offset(w / 2, h * 0.24f))
            label(phone, Palette.Mint, Offset(w / 2, pc.y + ph * 0.75f + 28f))
            label(knees, Palette.Text, Offset(w / 2, h * 0.89f))
        }
    }
}
