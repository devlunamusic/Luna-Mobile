package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private data class StarDot(
    val xFrac: Float,
    val yFrac: Float,
    val radiusDp: Float,
    val baseAlpha: Float,
    val phase: Float,
    val ampX: Float,
    val ampY: Float,
    val speedMul: Float,
)

/**
 * Ambient swinging white dots scattered softly across the dark Luna Music canvas.
 */
@Composable
fun StarfieldOverlay(
    modifier: Modifier = Modifier,
    dotCount: Int = 38,
    maxAlpha: Float = 0.55f,
    seed: Int = 2026,
    speedMultiplier: Float = 1f,
) {
    val dots = remember(dotCount, seed) {
        val rng = Random(seed)
        List(dotCount) {
            StarDot(
                xFrac = rng.nextFloat(),
                yFrac = rng.nextFloat(),
                radiusDp = 1.0f + rng.nextFloat() * 1.9f,
                baseAlpha = 0.16f + rng.nextFloat() * 0.84f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                ampX = 5f + rng.nextFloat() * 16f,
                ampY = 4f + rng.nextFloat() * 12f,
                speedMul = 0.6f + rng.nextFloat() * 1.1f,
            )
        }
    }

    val cycleDurationMs = remember(speedMultiplier) {
        (14000f / speedMultiplier.coerceAtLeast(0.1f)).roundToInt().coerceAtLeast(1000)
    }

    val transition = rememberInfiniteTransition(label = "luna_starfield")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI.toFloat()),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = cycleDurationMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "starfield_phase",
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val density = this.density
        dots.forEach { dot ->
            val angle = t * dot.speedMul + dot.phase
            val cx = dot.xFrac * w + sin(angle) * dot.ampX * density
            val cy = dot.yFrac * h + cos(angle * 0.8f) * dot.ampY * density
            val twinkle = 0.55f + 0.45f * sin(angle * 1.7f)
            val alpha = (dot.baseAlpha * twinkle * maxAlpha).coerceIn(0f, 1f)
            val radius = dot.radiusDp * density
            drawCircle(
                color = Color.White.copy(alpha = alpha * 0.35f),
                radius = radius * 2.1f,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = Color.White.copy(alpha = alpha),
                radius = radius,
                center = Offset(cx, cy),
            )
        }
    }
}
