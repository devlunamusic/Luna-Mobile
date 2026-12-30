package com.example.ui.components

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import coil.size.Size
import coil.transform.Transformation
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * One-time CPU multi-pass box blur applied on Coil's IO thread.
 * Cached by Coil in memory/disk so runtime animation runs at locked 60/120fps
 * with ZERO per-frame GPU blur overhead and works identically across all API levels (24+).
 */
internal class SoftBlurTransformation(
    private val radius: Int = 12,
    private val passes: Int = 4,
    private val targetSize: Int = 64,
    private val cropToSquare: Boolean = false,
) : Transformation {
    override val cacheKey: String = "luna_soft_blur_v6_${targetSize}_${radius}_${passes}_${cropToSquare}"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val sourceForScale = if (cropToSquare && input.width > 0 && input.height > 0 && input.width != input.height) {
            val side = minOf(input.width, input.height)
            val left = ((input.width - side) / 2).coerceAtLeast(0)
            val top = ((input.height - side) / 2).coerceAtLeast(0)
            Bitmap.createBitmap(input, left, top, side, side)
        } else {
            input
        }

        val scaled = Bitmap.createScaledBitmap(sourceForScale, targetSize, targetSize, true)
        if (sourceForScale !== input && sourceForScale !== scaled) {
            sourceForScale.recycle()
        }
        val argb = if (scaled.config == Bitmap.Config.ARGB_8888 && scaled.isMutable) {
            scaled
        } else {
            scaled.copy(Bitmap.Config.ARGB_8888, true)
        }
        val w = argb.width
        val h = argb.height
        val pixels = IntArray(w * h)
        val temp = IntArray(w * h)
        argb.getPixels(pixels, 0, w, 0, 0, w, h)

        val r = radius.coerceIn(1, 24)
        repeat(passes) {
            // Horizontal pass
            for (y in 0 until h) {
                val rowOffset = y * w
                var sumR = 0
                var sumG = 0
                var sumB = 0
                var count = 0
                for (x in 0..r.coerceAtMost(w - 1)) {
                    val p = pixels[rowOffset + x]
                    sumR += (p shr 16) and 0xFF
                    sumG += (p shr 8) and 0xFF
                    sumB += p and 0xFF
                    count++
                }
                for (x in 0 until w) {
                    temp[rowOffset + x] = (0xFF shl 24) or
                        ((sumR / count) shl 16) or
                        ((sumG / count) shl 8) or
                        (sumB / count)
                    val nextX = x + r + 1
                    if (nextX < w) {
                        val pAdd = pixels[rowOffset + nextX]
                        sumR += (pAdd shr 16) and 0xFF
                        sumG += (pAdd shr 8) and 0xFF
                        sumB += pAdd and 0xFF
                        count++
                    }
                    val prevX = x - r
                    if (prevX >= 0) {
                        val pSub = pixels[rowOffset + prevX]
                        sumR -= (pSub shr 16) and 0xFF
                        sumG -= (pSub shr 8) and 0xFF
                        sumB -= pSub and 0xFF
                        count--
                    }
                }
            }
            // Vertical pass
            for (x in 0 until w) {
                var sumR = 0
                var sumG = 0
                var sumB = 0
                var count = 0
                for (y in 0..r.coerceAtMost(h - 1)) {
                    val p = temp[y * w + x]
                    sumR += (p shr 16) and 0xFF
                    sumG += (p shr 8) and 0xFF
                    sumB += p and 0xFF
                    count++
                }
                for (y in 0 until h) {
                    pixels[y * w + x] = (0xFF shl 24) or
                        ((sumR / count) shl 16) or
                        ((sumG / count) shl 8) or
                        (sumB / count)
                    val nextY = y + r + 1
                    if (nextY < h) {
                        val pAdd = temp[nextY * w + x]
                        sumR += (pAdd shr 16) and 0xFF
                        sumG += (pAdd shr 8) and 0xFF
                        sumB += pAdd and 0xFF
                        count++
                    }
                    val prevY = y - r
                    if (prevY >= 0) {
                        val pSub = temp[prevY * w + x]
                        sumR -= (pSub shr 16) and 0xFF
                        sumG -= (pSub shr 8) and 0xFF
                        sumB -= pSub and 0xFF
                        count--
                    }
                }
            }
        }
        argb.setPixels(pixels, 0, w, 0, 0, w, h)
        if (scaled !== argb && scaled !== input) {
            scaled.recycle()
        }
        return argb
    }
}

internal val SharedSoftBlur = SoftBlurTransformation(radius = 5, passes = 2, targetSize = 96, cropToSquare = true)
internal val StaticArtworkBlur = SoftBlurTransformation(radius = 12, passes = 3, targetSize = 160, cropToSquare = true)

/**
 * Apple Music-inspired fluid live background: blurred artwork layers paired with
 * slowly orbiting Palette color orbs and smooth dark scrims for readable controls & lyrics.
 * When [liveEnabled] is false, renders the static scaled & heavily blurred song artwork.
 */
@Composable
fun AppleMusicLiveBackground(
    artworkUrl: String,
    palette: ArtworkPalette,
    liveEnabled: Boolean,
    themeGradientEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    val topColor by animateColorAsState(
        targetValue = palette.top,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "bg_top",
    )
    val midColor by animateColorAsState(
        targetValue = palette.mid,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "bg_mid",
    )
    val bottomColor by animateColorAsState(
        targetValue = palette.bottom,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "bg_bot",
    )
    val secondaryColor by animateColorAsState(
        targetValue = palette.secondary,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "bg_sec",
    )

    val accentColor by animateColorAsState(
        targetValue = palette.accent,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "bg_acc",
    )

    val liveBgRequest = remember(artworkUrl) {
        if (artworkUrl.isBlank()) {
            null
        } else {
            ImageRequest.Builder(context)
                .data(artworkUrl)
                .memoryCacheKey("luna_live_bg_blur_v12_$artworkUrl")
                .size(96, 96)
                .scale(Scale.FILL)
                .precision(Precision.EXACT)
                .allowHardware(false)
                .transformations(SharedSoftBlur)
                .crossfade(250)
                .build()
        }
    }

    val staticBgRequest = remember(artworkUrl) {
        if (artworkUrl.isBlank()) {
            null
        } else {
            ImageRequest.Builder(context)
                .data(artworkUrl)
                .memoryCacheKey("luna_static_bg_blur_v12_$artworkUrl")
                .size(160, 160)
                .scale(Scale.FILL)
                .precision(Precision.EXACT)
                .allowHardware(false)
                .transformations(StaticArtworkBlur)
                .crossfade(250)
                .build()
        }
    }

    val orbitPhase = if (liveEnabled) {
        val motionTransition = rememberInfiniteTransition(label = "apple_live_bg")
        val orbit by motionTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI.toFloat()),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 16000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "orbit_phase",
        )
        orbit
    } else {
        0f
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(
                if (!liveEnabled) {
                    if (themeGradientEnabled) {
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to topColor,
                                0.50f to midColor,
                                1.0f to bottomColor,
                            ),
                        )
                    } else {
                        Brush.verticalGradient(colors = listOf(Color(0xFF0A0A0D), Color(0xFF050507)))
                    }
                } else if (themeGradientEnabled) {
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to topColor,
                            0.48f to midColor,
                            1.0f to bottomColor,
                        ),
                    )
                } else {
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF101010), Color(0xFF000000)),
                    )
                },
            ),
    ) {
        if (liveEnabled) {
            if (liveBgRequest != null) {
                val liveBlurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Modifier.blur(
                        radius = 18.dp,
                        edgeTreatment = BlurredEdgeTreatment.Rectangle,
                    )
                } else {
                    Modifier
                }
                Box(modifier = Modifier.fillMaxSize().then(liveBlurModifier)) {
                    // Preserve localized color zones from cover art without averaging the whole image to gray mud
                    AsyncImage(
                        model = liveBgRequest,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val minDim = minOf(size.width, size.height).coerceAtLeast(1f)
                                val diagonal = kotlin.math.hypot(size.width, size.height)
                                val safeBaseScale = (diagonal / minDim) * 1.12f
                                val breath = safeBaseScale + 0.10f * sin(orbitPhase)
                                scaleX = breath
                                scaleY = breath
                                rotationZ = (orbitPhase * 180f / PI.toFloat()) * 0.45f
                                translationX = size.width * 0.05f * cos(orbitPhase)
                                translationY = size.height * 0.04f * sin(orbitPhase)
                                alpha = if (themeGradientEnabled) 0.40f else 0.22f
                            },
                    )
                }
            }

            // Layer 3: Distinct orbiting Palette color pools with crisp spatial separation
            if (themeGradientEnabled) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val maxDim = maxOf(w, h)
                    val orb1Center = Offset(
                        x = w * (0.24f + 0.22f * cos(orbitPhase)),
                        y = h * (0.22f + 0.14f * sin(orbitPhase)),
                    )
                    val orb2Center = Offset(
                        x = w * (0.78f - 0.22f * sin(orbitPhase)),
                        y = h * (0.58f - 0.14f * cos(orbitPhase)),
                    )
                    val orb3Center = Offset(
                        x = w * (0.48f + 0.18f * sin(orbitPhase * 1.2f)),
                        y = h * (0.38f + 0.16f * cos(orbitPhase * 0.8f)),
                    )

                    val orb1Radius = maxDim * 0.62f
                    val orb2Radius = maxDim * 0.58f
                    val orb3Radius = maxDim * 0.52f

                    fun smoothOrbStops(baseColor: Color, peakAlpha: Float) = arrayOf(
                        0.00f to baseColor.copy(alpha = peakAlpha),
                        0.24f to baseColor.copy(alpha = peakAlpha * 0.80f),
                        0.48f to baseColor.copy(alpha = peakAlpha * 0.48f),
                        0.72f to baseColor.copy(alpha = peakAlpha * 0.18f),
                        1.00f to Color.Transparent,
                    )

                    drawCircle(
                        brush = Brush.radialGradient(
                            colorStops = smoothOrbStops(topColor, 0.78f),
                            center = orb1Center,
                            radius = orb1Radius,
                        ),
                        radius = orb1Radius,
                        center = orb1Center,
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colorStops = smoothOrbStops(secondaryColor, 0.68f),
                            center = orb2Center,
                            radius = orb2Radius,
                        ),
                        radius = orb2Radius,
                        center = orb2Center,
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colorStops = smoothOrbStops(lerp(midColor, accentColor, 0.34f), 0.54f),
                            center = orb3Center,
                            radius = orb3Radius,
                        ),
                        radius = orb3Radius,
                        center = orb3Center,
                    )
                }
            }
        } else if (staticBgRequest != null) {
            // Static mode: scaled, highly blurred song artwork directly behind the player & lyrics
            AsyncImage(
                model = staticBgRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.28f
                        scaleY = 1.28f
                        alpha = if (themeGradientEnabled) 0.90f else 0.56f
                    },
            )
        }

        // Clean readability scrim preserving vivid artwork hue depth while keeping controls & lyrics crisp
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (!liveEnabled) {
                        if (themeGradientEnabled) {
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.Black.copy(alpha = 0.08f),
                                    0.48f to Color.Black.copy(alpha = 0.18f),
                                    0.80f to Color.Black.copy(alpha = 0.34f),
                                    1.0f to Color.Black.copy(alpha = 0.48f),
                                ),
                            )
                        } else {
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.Black.copy(alpha = 0.36f),
                                    0.50f to Color.Black.copy(alpha = 0.48f),
                                    1.0f to Color.Black.copy(alpha = 0.70f),
                                ),
                            )
                        }
                    } else if (themeGradientEnabled) {
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Black.copy(alpha = 0.06f),
                                0.48f to Color.Black.copy(alpha = 0.16f),
                                0.80f to Color.Black.copy(alpha = 0.32f),
                                1.0f to Color.Black.copy(alpha = 0.46f),
                            ),
                        )
                    } else {
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color(0xFF000000).copy(alpha = 0.72f),
                                1.0f to Color(0xFF000000).copy(alpha = 0.90f),
                            ),
                        )
                    },
                ),
        )
    }
}
