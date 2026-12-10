package com.jarvis.ai.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.runtime.withFrameNanos
import com.jarvis.ai.CoreState
import com.jarvis.ai.ui.theme.JarvisColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The holographic core. Animation is driven by a single frame clock value
 * read only inside the draw phase, so the composition itself does not recompose every frame.
 */
@Composable
fun JarvisCore(state: CoreState, modifier: Modifier = Modifier) {
    var frameSeconds by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { frameSeconds = it }
        }
    }

    val accent = when (state) {
        CoreState.IDLE -> JarvisColors.ElectricBlue
        CoreState.LISTENING -> JarvisColors.IceBlue
        CoreState.PROCESSING -> JarvisColors.Warning
        CoreState.SPEAKING -> JarvisColors.Success
    }
    val speed = when (state) {
        CoreState.IDLE -> 18f
        CoreState.LISTENING -> 70f
        CoreState.PROCESSING -> 140f
        CoreState.SPEAKING -> 45f
    }
    val pulseSpeed = when (state) {
        CoreState.IDLE -> 1.2f
        CoreState.LISTENING -> 4f
        CoreState.PROCESSING -> 6f
        CoreState.SPEAKING -> 3f
    }

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Read the frame clock here (draw phase only).
                val t = frameSeconds / 1_000_000_000f
                drawCore(t, speed, pulseSpeed, accent)
            }
        }
        Text(
            text = state.name,
            color = accent,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            modifier = Modifier.padding(bottom = 8.dp)
        )
    }
}

private fun DrawScope.drawCore(t: Float, speed: Float, pulseSpeed: Float, accent: Color) {
    val center = Offset(size.width / 2f, size.height / 2f)
    val base = minOf(size.width, size.height) / 2f * 0.9f
    val pulse = 1f + 0.04f * sin(t * pulseSpeed * 2f * PI.toFloat())

    // Ambient glow
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(accent.copy(alpha = 0.35f), Color.Transparent),
            center = center,
            radius = base * 1.2f * pulse
        ),
        radius = base * 1.2f * pulse,
        center = center
    )

    // Rotating rings with arc segments
    val ringSpecs = listOf(
        Triple(1.00f, speed, 3) to 0f,
        Triple(0.82f, -speed * 0.7f, 2) to 40f,
        Triple(0.64f, speed * 1.5f, 4) to 90f,
        Triple(0.46f, -speed * 2f, 2) to 150f
    )
    ringSpecs.forEach { (spec, offset) ->
        val (scale, degPerSec, segments) = spec
        val r = base * scale
        val angle = (t * degPerSec + offset) % 360f
        val sweep = 360f / segments * 0.6f
        for (i in 0 until segments) {
            drawArc(
                color = accent.copy(alpha = 0.85f),
                startAngle = angle + i * (360f / segments),
                sweepAngle = sweep,
                useCenter = false,
                topLeft = Offset(center.x - r, center.y - r),
                size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
                style = Stroke(width = 4f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            )
        }
    }

    // Orbiting particles
    for (i in 0 until 24) {
        val orbit = base * (0.7f + (i % 5) * 0.08f)
        val a = (t * speed * 0.5f + i * 15f) * PI.toFloat() / 180f
        val p = Offset(center.x + cos(a) * orbit, center.y + sin(a) * orbit)
        drawCircle(color = accent.copy(alpha = 0.7f), radius = 2.5f, center = p)
    }

    // Core sphere
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.9f), accent, Color.Transparent),
            center = center,
            radius = base * 0.38f * pulse
        ),
        radius = base * 0.38f * pulse,
        center = center
    )
}
