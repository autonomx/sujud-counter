package dev.sujudcounter.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object Palette {
    val BgTop = Color(0xFF0B1620)
    val BgBottom = Color(0xFF11261E)
    val Teal = Color(0xFF00A383)
    val OnTeal = Color(0xFF0B1A17)
    val Mint = Color(0xFF7FD4BE)
    val Text = Color(0xFFE0E6E2)
    val TextDim = Color(0xFF9AA5A0)
    val Sheet = Color(0xFF181C1C)
    val Card = Color(0xFF15211F)
    val BackBg = Color(0xFF3A2A27)
    val BackFg = Color(0xFFF05A5A)
    val PauseBg = Color(0xFF3C3E1E)
    val PauseFg = Color(0xFFF2B33D)
    val ResetBg = Color(0xFF84D5BC)
    val ResetFg = Color(0xFF0F2A22)
    val Warning = Color(0xFFF2B33D)
    val Good = Color(0xFF4CD49A)
}

@Composable
fun SujudTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.Teal,
            onPrimary = Palette.OnTeal,
            secondary = Palette.Mint,
            background = Palette.BgTop,
            surface = Palette.Sheet,
            surfaceContainerLow = Palette.Sheet,
            surfaceContainer = Palette.Sheet,
            surfaceContainerHigh = Palette.Card,
            onSurface = Palette.Text,
            onBackground = Palette.Text,
            onSurfaceVariant = Palette.TextDim,
        ),
        content = content,
    )
}

/** The app's dark navy-to-green gradient background. */
@Composable
fun GradientBackground(content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Palette.BgTop, Palette.BgBottom))),
        content = content,
    )
}
