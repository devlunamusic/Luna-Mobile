package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LunaIceCyan
import com.example.ui.theme.LunaIceCyanBright
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private data class TimelineSpark(
    val xStart: Float,
    val vx: Float,
    val vyFreq: Float,
    val phase: Float,
    val radiusDp: Float,
    val glowAlpha: Float,
)

/**
 * Signature Luna particle timeline bar:
 * A glowing soft-filled track populated with smoothly roaming white bubbles
 * across the entire completed track terminating in a bright white orb thumb.
 */
@Composable
fun ParticleTimelineBar(
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    accentColor: Color = LunaIceCyan,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val actualFraction = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val fraction = if (isDragging) dragFraction else actualFraction

    val sparks = remember {
        val rng = Random(4096)
        List(28) { idx ->
            val dir = if (idx % 2 == 0) 1f else -1f
            TimelineSpark(
                xStart = rng.nextFloat() * 2f,
                vx = dir * (0.09f + rng.nextFloat() * 0.14f),
                vyFreq = 1.1f + rng.nextFloat() * 1.9f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                radiusDp = 0.9f + rng.nextFloat() * 1.55f,
                glowAlpha = 0.35f + rng.nextFloat() * 0.55f,
            )
        }
    }

    var motionTimeSec by remember { mutableFloatStateOf(0f) }
    androidx.compose.runtime.LaunchedEffect(isPlaying, isDragging) {
        var lastNanos = androidx.compose.runtime.withFrameNanos { it }
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                val dt = ((now - lastNanos).coerceAtMost(50_000_000L)) / 1_000_000_000f
                lastNanos = now
                val rate = if (isPlaying || isDragging) 0.70f else 0.15f
                motionTimeSec += dt * rate
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("particle_timeline_bar")
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    if (durationMs > 0L && size.width > 0) {
                        val f = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onSeek((f * durationMs).toLong())
                    }
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        if (size.width > 0) {
                            dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        }
                    },
                    onDragEnd = {
                        if (durationMs > 0L) {
                            onSeek((dragFraction * durationMs).toLong())
                        }
                        isDragging = false
                    },
                    onDragCancel = { isDragging = false },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        if (size.width > 0) {
                            dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        }
                    },
                )
            },
    ) {
        val trackHeight = 14.dp.toPx()
        val trackRadius = trackHeight / 2f
        val trackTop = (size.height - trackHeight) / 2f
        val corner = CornerRadius(trackRadius, trackRadius)
        val centerY = size.height / 2f
        val fillWidth = (size.width * fraction).coerceIn(trackHeight, size.width)
        val thumbRadius = if (isDragging) 5.0.dp.toPx() else 4.2.dp.toPx()
        val thumbX = (fillWidth - trackRadius).coerceIn(trackRadius, size.width - trackRadius)

        // Inactive dark translucent track pill
        drawRoundRect(
            color = Color.White.copy(alpha = 0.14f),
            topLeft = Offset(0f, trackTop),
            size = Size(size.width, trackHeight),
            cornerRadius = corner,
        )

        // Soft glowing gradient filled portion
        val filledPath = androidx.compose.ui.graphics.Path().apply {
            addRoundRect(
                androidx.compose.ui.geometry.RoundRect(
                    left = 0f,
                    top = trackTop,
                    right = fillWidth,
                    bottom = trackTop + trackHeight,
                    cornerRadius = corner,
                ),
            )
        }

        drawPath(
            path = filledPath,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.25f),
                    accentColor.copy(alpha = 0.55f),
                    LunaIceCyanBright.copy(alpha = 0.78f),
                ),
                startX = 0f,
                endX = fillWidth,
            ),
        )

        // Clip roaming particles strictly inside the filled rounded gradient pill
        val sparkMinX = 3.dp.toPx()
        val sparkMaxX = (thumbX - thumbRadius - 2.dp.toPx()).coerceAtLeast(sparkMinX)
        val xSpan = (sparkMaxX - sparkMinX).coerceAtLeast(0f)
        val yMargin = 1.6.dp.toPx()
        val yAmplitude = ((trackHeight / 2f) - yMargin).coerceAtLeast(1f)
        drawContext.canvas.save()
        drawContext.canvas.clipPath(filledPath)
        if (xSpan > 2.dp.toPx()) {
            val targetCount = 1f + fraction * (sparks.size - 1f)
            val densityCap = (xSpan / 18.dp.toPx()).coerceAtLeast(0f)
            val visibleLimit = minOf(targetCount, maxOf(1.2f, densityCap))
            val startFade = ((xSpan - 2.dp.toPx()) / 8.dp.toPx()).coerceIn(0f, 1f)
            sparks.forEachIndexed { idx, spark ->
                // Start with just 1–2 subtle bubbles and gradually expand as the song plays
                val appearAlpha = (visibleLimit - idx).coerceIn(0f, 1f) * startFade
                if (appearAlpha <= 0f) return@forEachIndexed

                val raw = spark.xStart + motionTimeSec * spark.vx
                val period2 = ((raw % 2f) + 2f) % 2f
                val u = if (period2 <= 1f) period2 else 2f - period2
                val sx = sparkMinX + u * xSpan
                val sy = (centerY + sin(motionTimeSec * spark.vyFreq + spark.phase) * yAmplitude)
                    .coerceIn(trackTop + yMargin, trackTop + trackHeight - yMargin)
                val twinkle = 0.40f + 0.60f * ((sin(motionTimeSec * spark.vyFreq * 1.3f + spark.phase) + 1f) / 2f)
                val r = spark.radiusDp.dp.toPx()
                drawCircle(
                    color = Color.White.copy(alpha = twinkle * spark.glowAlpha * appearAlpha),
                    radius = r,
                    center = Offset(sx, sy),
                )
            }
        }
        drawContext.canvas.restore()

        // Leading glowing white orb tucked inside the rounded end of the filled gradient pill
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.60f),
                    accentColor.copy(alpha = 0.20f),
                    Color.Transparent,
                ),
                center = Offset(thumbX, centerY),
                radius = 12.dp.toPx(),
            ),
            radius = 12.dp.toPx(),
            center = Offset(thumbX, centerY),
        )
        drawCircle(
            color = Color.White,
            radius = thumbRadius,
            center = Offset(thumbX, centerY),
        )
    }
}

fun formatDuration(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L).toInt()
    val mins = totalSeconds / 60
    val secs = totalSeconds % 60
    return "$mins:${secs.toString().padStart(2, '0')}"
}
