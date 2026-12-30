package com.example.ui.components

import android.os.SystemClock
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.LyricLine
import kotlin.math.PI
import kotlin.math.sin

/**
 * 60fps interpolated playback position for smooth word/syllable/letter-level karaoke coloring
 * and responsive intro dot countdowns.
 */
@Composable
fun rememberSmoothPlaybackPositionMs(
    trackId: String,
    isPlaying: Boolean,
    positionMs: Long,
): Long {
    var smoothPosMs by remember(trackId) { mutableLongStateOf(positionMs) }
    LaunchedEffect(trackId, isPlaying, positionMs) {
        if (!isPlaying) {
            smoothPosMs = positionMs
        } else {
            val anchorPos = positionMs
            val anchorElapsed = SystemClock.elapsedRealtime()
            while (true) {
                withFrameNanos {
                    val delta = (SystemClock.elapsedRealtime() - anchorElapsed).coerceIn(0L, 450L)
                    smoothPosMs = anchorPos + delta
                }
            }
        }
    }
    return smoothPosMs
}

/**
 * Builds the left-aligned progressive karaoke fill matching Better Lyrics word/syllable timings:
 * already-sung words/letters appear in bright glowing white while unsung words remain soft
 * translucent white, smoothly illuminating letter by letter from left to right.
 */
fun buildKaraokeAnnotatedLine(
    line: LyricLine,
    nextLineTimestampMs: Long?,
    positionMs: Long,
    fontWeight: FontWeight = FontWeight.Bold,
    unsungAlpha: Float = 0.42f,
): AnnotatedString {
    val sungStyle = SpanStyle(
        color = Color.White,
        fontWeight = fontWeight,
        shadow = Shadow(color = Color.White.copy(alpha = 0.34f), blurRadius = 10f),
    )
    val glowEdgeStyle = SpanStyle(
        color = Color.White,
        fontWeight = fontWeight,
        shadow = Shadow(color = Color.White.copy(alpha = 0.85f), blurRadius = 20f),
    )
    val unsungStyle = SpanStyle(
        color = Color.White.copy(alpha = unsungAlpha),
        fontWeight = fontWeight,
    )

    if (line.words.isNotEmpty()) {
        val hasExplicitSpacing = line.words.any { it.text.endsWith(" ") || it.text.startsWith(" ") }
        return buildAnnotatedString {
            line.words.forEachIndexed { idx, word ->
                val token = if (!hasExplicitSpacing &&
                    idx < line.words.lastIndex &&
                    !word.text.endsWith(" ") &&
                    !line.words[idx + 1].text.startsWith(" ")
                ) {
                    "${word.text} "
                } else {
                    word.text
                }
                when {
                    positionMs >= word.endMs -> {
                        withStyle(sungStyle) { append(token) }
                    }
                    positionMs <= word.timestampMs -> {
                        withStyle(unsungStyle) { append(token) }
                    }
                    else -> {
                        val dur = (word.endMs - word.timestampMs).coerceAtLeast(1L)
                        val frac = ((positionMs - word.timestampMs).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                        val scaled = frac * token.length
                        val litCount = scaled.toInt().coerceIn(0, token.length)
                        if (litCount > 0) {
                            withStyle(sungStyle) { append(token.substring(0, litCount)) }
                        }
                        if (litCount < token.length) {
                            val partial = (scaled - litCount).coerceIn(0f, 1f)
                            val leadAlpha = unsungAlpha + (1f - unsungAlpha) * partial
                            withStyle(
                                glowEdgeStyle.copy(
                                    color = Color.White.copy(alpha = leadAlpha),
                                    shadow = Shadow(
                                        color = Color.White.copy(alpha = 0.85f * (0.4f + 0.6f * partial)),
                                        blurRadius = 20f,
                                    ),
                                ),
                            ) {
                                append(token[litCount])
                            }
                            if (litCount + 1 < token.length) {
                                withStyle(unsungStyle) { append(token.substring(litCount + 1)) }
                            }
                        }
                    }
                }
            }
        }
    }

    // Fallback smooth character-by-character progressive reveal for line-synced lyrics (LRCLIB)
    val text = line.text
    if (text.isEmpty()) return AnnotatedString("")
    val resolvedEnd = line.endMs
        ?: nextLineTimestampMs
        ?: (line.timestampMs + 3400L)
    val duration = (resolvedEnd - line.timestampMs).coerceIn(600L, 12_000L)
    val progress = ((positionMs - line.timestampMs).toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val scaled = progress * text.length
    val litCount = scaled.toInt().coerceIn(0, text.length)

    return buildAnnotatedString {
        if (litCount > 0) {
            withStyle(sungStyle) { append(text.substring(0, litCount)) }
        }
        if (litCount < text.length) {
            val partial = (scaled - litCount).coerceIn(0f, 1f)
            val leadAlpha = unsungAlpha + (1f - unsungAlpha) * partial
            withStyle(
                glowEdgeStyle.copy(
                    color = Color.White.copy(alpha = leadAlpha),
                    shadow = Shadow(
                        color = Color.White.copy(alpha = 0.85f * (0.4f + 0.6f * partial)),
                        blurRadius = 20f,
                    ),
                ),
            ) {
                append(text[litCount])
            }
            if (litCount + 1 < text.length) {
                withStyle(unsungStyle) { append(text.substring(litCount + 1)) }
            }
        }
    }
}

/**
 * Horizontal three-dot instrumental intro indicator (`...`) that progressively illuminates
 * left to right before the first synced lyric line begins, with a gentle breathing pulse.
 */
@Composable
fun LyricsIntroDots(
    isActive: Boolean,
    isPlaying: Boolean,
    positionMs: Long,
    introEndMs: Long,
    dotSize: Dp = 6.dp,
    spacing: Dp = 2.dp,
    modifier: Modifier = Modifier,
) {
    val pulsePhase = if (isActive && isPlaying) {
        val transition = rememberInfiniteTransition(label = "lyrics_intro_dots")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI.toFloat()),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "intro_dot_phase",
        )
        phase
    } else {
        0f
    }

    val safeIntroDuration = introEndMs.coerceAtLeast(1L)
    val overallProgress = (positionMs.toFloat() / safeIntroDuration.toFloat()).coerceIn(0f, 1f)

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until 3) {
            val dotStart = i / 3f
            val dotEnd = (i + 1) / 3f
            val fillFrac = if (isActive) {
                ((overallProgress - dotStart) / (dotEnd - dotStart)).coerceIn(0f, 1f)
            } else {
                0f
            }
            val wave = if (isActive && isPlaying) {
                ((sin(pulsePhase - i * 0.9f) + 1f) * 0.5f)
            } else {
                0f
            }
            val dotAlpha = if (isActive) {
                (0.32f + 0.58f * fillFrac + 0.14f * wave).coerceIn(0.28f, 1f)
            } else {
                0.35f
            }
            val dotScale = if (isActive && isPlaying) {
                0.92f + 0.08f * fillFrac + 0.06f * wave
            } else {
                0.94f + 0.06f * fillFrac
            }
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .graphicsLayer {
                        scaleX = dotScale
                        scaleY = dotScale
                        alpha = dotAlpha
                    }
                    .then(
                        if (isActive && fillFrac > 0.15f) {
                            Modifier.shadow(
                                elevation = (4f * fillFrac).dp,
                                shape = CircleShape,
                                ambientColor = Color.White,
                                spotColor = Color.White,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .background(Color.White, CircleShape),
            )
        }
    }
}
