package com.gptmadeit.driftpin.ui

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Canvas
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

/**
 * A thumb stick. Reports (headingDeg clockwise-from-north, throttle 0..1) while dragged and
 * (_, 0) on release. The knob snaps back to centre when let go, so letting go means "stop".
 */
@Composable
fun Joystick(
    onChange: (headingDeg: Double, throttle: Double) -> Unit,
    modifier: Modifier = Modifier,
    diameter: Int = 160,
) {
    var knob by remember { mutableStateOf(Offset.Zero) }

    Canvas(
        modifier = modifier
            .size(diameter.dp)
            .pointerInput(Unit) {
                val radius = size.width / 2f
                detectDragGestures(
                    onDragEnd = { knob = Offset.Zero; onChange(0.0, 0.0) },
                    onDragCancel = { knob = Offset.Zero; onChange(0.0, 0.0) },
                ) { change, _ ->
                    change.consume()
                    val v = change.position - Offset(radius, radius)
                    val dist = min(hypot(v.x, v.y), radius)
                    val angle = atan2(v.x, -v.y) // 0 = up/north, clockwise
                    val headingDeg = (Math.toDegrees(angle.toDouble()) + 360.0) % 360.0
                    knob = Offset(v.x, v.y) * (dist / (hypot(v.x, v.y).coerceAtLeast(0.0001f)))
                    onChange(headingDeg, (dist / radius).toDouble())
                }
            },
    ) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        drawCircle(
            brush = Brush.radialGradient(
                listOf(PanelHi, Panel),
                center = c, radius = r,
            ),
            radius = r, center = c,
        )
        drawCircle(color = Cyan.copy(alpha = 0.35f), radius = r, center = c, style = Stroke(width = 3f))
        drawCircle(color = Cyan, radius = r * 0.28f, center = c + knob)
    }
}
