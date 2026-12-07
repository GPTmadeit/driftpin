package com.gptmadeit.driftpin.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Cyan = Color(0xFF00E5FF)
val Violet = Color(0xFFB24DFF)
val Pink = Color(0xFFFF3DAE)
val VoidBlack = Color(0xFF05070B)
val Panel = Color(0xFF0E131C)
val PanelHi = Color(0xFF17202E)
val TextDim = Color(0xFF8A97A8)

private val scheme = darkColorScheme(
    primary = Cyan,
    onPrimary = VoidBlack,
    secondary = Violet,
    tertiary = Pink,
    background = VoidBlack,
    onBackground = Color(0xFFE6EDF5),
    surface = Panel,
    onSurface = Color(0xFFE6EDF5),
    surfaceVariant = PanelHi,
    onSurfaceVariant = TextDim,
    error = Pink,
)

@Composable
fun DriftpinTheme(content: @Composable () -> Unit) {
    // Always dark; the one scheme matches the launcher and the map's dark tiles.
    @Suppress("UNUSED_EXPRESSION") isSystemInDarkTheme()
    MaterialTheme(colorScheme = scheme, content = content)
}
