package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.ui.theme.LunaIceCyan
import com.example.ui.theme.LunaPlayerBottomDefault
import com.example.ui.theme.LunaPlayerMidDefault
import com.example.ui.theme.LunaPlayerTopDefault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

data class ArtworkPalette(
    val top: Color = LunaPlayerTopDefault,
    val mid: Color = LunaPlayerMidDefault,
    val bottom: Color = LunaPlayerBottomDefault,
    val accent: Color = LunaIceCyan,
    val secondary: Color = LunaPlayerMidDefault,
    val miniLightTint: Color = Color(0xFF343740),
    val artworkBrightnessScale: Float = 1f,
)

internal fun clampColorLuminance(
    color: Color,
    maxLuminance: Float,
    anchor: Color = Color(0xFF101014),
): Color {
    if (color.luminance() <= maxLuminance) return color
    var low = 0f
    var high = 1f
    repeat(8) {
        val mid = (low + high) * 0.5f
        if (lerp(color, anchor, mid).luminance() > maxLuminance) {
            low = mid
        } else {
            high = mid
        }
    }
    return lerp(color, anchor, high)
}

internal fun ensureLightColorLuminance(
    color: Color,
    minLuminance: Float,
    maxLuminance: Float,
    lightAnchor: Color = Color(0xFFF4F5F9),
    darkAnchor: Color = Color(0xFFC2C6D2),
): Color {
    var result = color
    if (result.luminance() < minLuminance) {
        var low = 0f
        var high = 1f
        repeat(8) {
            val mid = (low + high) * 0.5f
            if (lerp(result, lightAnchor, mid).luminance() < minLuminance) {
                low = mid
            } else {
                high = mid
            }
        }
        result = lerp(result, lightAnchor, high)
    }
    if (result.luminance() > maxLuminance) {
        result = clampColorLuminance(result, maxLuminance = maxLuminance, anchor = darkAnchor)
    }
    return result
}

private val paletteMemoryCache = LruCache<String, ArtworkPalette>(64)
private val paletteStateMap = mutableStateMapOf<String, ArtworkPalette>()

private fun drawableToSoftwareBitmap(drawable: Drawable): Bitmap {
    if (drawable is BitmapDrawable) {
        val src = drawable.bitmap
        if (src != null && !src.isRecycled) {
            val soft = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && src.config == Bitmap.Config.HARDWARE) {
                src.copy(Bitmap.Config.ARGB_8888, false)
            } else if (src.config != Bitmap.Config.ARGB_8888) {
                src.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                src
            }
            if (soft != null) return soft
        }
    }
    return drawable.toBitmap(
        width = drawable.intrinsicWidth.coerceIn(1, 256),
        height = drawable.intrinsicHeight.coerceIn(1, 256),
        config = Bitmap.Config.ARGB_8888,
    )
}

/**
 * Strips black letterbox bars (common on 16:9/4:3 YouTube thumbnails) and outer borders,
 * center-crops to a square, and scales down for fast Palette & spatial analysis.
 */
private fun prepareArtworkSampleBitmap(source: Bitmap): Bitmap {
    val w = source.width.coerceAtLeast(1)
    val h = source.height.coerceAtLeast(1)

    // Quick row luminance probe to trim top/bottom letterbox bars up to 22% of height.
    var topBound = 0
    var bottomBound = h
    if (h >= 24 && w >= 24) {
        val probeCols = intArrayOf(w / 5, w / 2, (w * 4) / 5)
        fun rowIsDarkBar(y: Int): Boolean {
            var maxLum = 0f
            for (x in probeCols) {
                val px = source.getPixel(x, y)
                val r = ((px shr 16) and 0xFF) / 255f
                val g = ((px shr 8) and 0xFF) / 255f
                val b = (px and 0xFF) / 255f
                val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                if (lum > maxLum) maxLum = lum
            }
            return maxLum < 0.035f
        }
        val maxTrim = (h * 0.22f).toInt()
        while (topBound < maxTrim && rowIsDarkBar(topBound)) topBound++
        while (h - bottomBound < maxTrim && bottomBound - 1 > topBound && rowIsDarkBar(bottomBound - 1)) bottomBound--
    }

    val activeH = (bottomBound - topBound).coerceAtLeast(1)
    val rawSide = minOf(w, activeH)
    // Trim 5% outer border so framed covers don't dilute palette colors.
    val inset = (rawSide * 0.05f).toInt().coerceAtMost((rawSide - 1) / 4)
    val cropSide = (rawSide - inset * 2).coerceAtLeast(1)
    val cropLeft = ((w - cropSide) / 2).coerceIn(0, (w - cropSide).coerceAtLeast(0))
    val cropTop = (topBound + (activeH - cropSide) / 2).coerceIn(0, (h - cropSide).coerceAtLeast(0))

    val cropped = if (cropLeft == 0 && cropTop == 0 && cropSide == w && cropSide == h) {
        source
    } else {
        Bitmap.createBitmap(source, cropLeft, cropTop, cropSide, cropSide)
    }

    val targetSize = 128
    val scaled = if (cropped.width == targetSize && cropped.height == targetSize) {
        cropped
    } else {
        Bitmap.createScaledBitmap(cropped, targetSize, targetSize, true)
    }
    if (cropped !== source && cropped !== scaled) {
        cropped.recycle()
    }
    return scaled
}

private fun hueDistanceDegrees(h1: Float, h2: Float): Float {
    val diff = abs(h1 - h2) % 360f
    return if (diff > 180f) 360f - diff else diff
}

/**
 * Adjusts [color] into a rich dark-mode surface tone purely in HSV space so hues remain
 * faithful (reds stay ruby, golds stay warm amber, blues stay cobalt) without slate mud.
 */
private fun shapeBackdropTone(
    color: Color,
    minLuminance: Float,
    maxLuminance: Float,
    minChromaticSat: Float = 0.34f,
    satBoost: Float = 1.28f,
): Color {
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(color.toArgb(), hsv)
    val hue = hsv[0]
    val origSat = hsv[1]
    val origVal = hsv[2]

    val isAchromatic = origSat < 0.06f
    val targetSat = if (isAchromatic) {
        origSat * 0.65f
    } else {
        (origSat * satBoost).coerceIn(minOf(origSat.coerceAtLeast(minChromaticSat), 0.94f), 0.95f)
    }

    // Clamp brightness into target luminance range via binary search on HSV value.
    var low = 0.03f
    var high = 0.96f
    val currentLum = Color.hsv(hue, targetSat, origVal.coerceIn(0.08f, 0.96f)).luminance()
    if (currentLum in minLuminance..maxLuminance) {
        return Color.hsv(hue, targetSat, origVal.coerceIn(0.08f, 0.96f))
    }
    val targetLum = currentLum.coerceIn(minLuminance, maxLuminance)
    repeat(10) {
        val mid = (low + high) * 0.5f
        val testLum = Color.hsv(hue, targetSat, mid).luminance()
        if (testLum < targetLum) {
            low = mid
        } else {
            high = mid
        }
    }
    return Color.hsv(hue, targetSat, (low + high) * 0.5f)
}

/**
 * Shapes a luminous, recognizable accent color in HSV space for controls and glow highlights.
 */
private fun shapeAccentTone(
    color: Color,
    isMonochrome: Boolean,
): Color {
    if (isMonochrome) {
        return Color(0xFFE6EAF2)
    }
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(color.toArgb(), hsv)
    val hue = hsv[0]
    val sat = hsv[1].coerceIn(0.45f, 0.88f)
    var low = 0.45f
    var high = 1.0f
    val targetLum = 0.58f
    repeat(10) {
        val mid = (low + high) * 0.5f
        if (Color.hsv(hue, sat, mid).luminance() < targetLum) {
            low = mid
        } else {
            high = mid
        }
    }
    return ensureLightColorLuminance(
        color = Color.hsv(hue, sat, (low + high) * 0.5f),
        minLuminance = 0.48f,
        maxLuminance = 0.84f,
    )
}

private data class ScoredSwatch(
    val color: Color,
    val hue: Float,
    val sat: Float,
    val value: Float,
    val population: Int,
    val popShare: Float,
    val heroScore: Float,
)

private fun buildPaletteFromDrawable(drawable: Drawable): ArtworkPalette {
    val rawBitmap = drawableToSoftwareBitmap(drawable)
    val bmp = prepareArtworkSampleBitmap(rawBitmap)

    val p = Palette.from(bmp)
        .maximumColorCount(24)
        .clearFilters()
        .generate()

    val allSwatches = p.swatches
    if (allSwatches.isEmpty()) {
        if (bmp !== rawBitmap) bmp.recycle()
        return ArtworkPalette()
    }

    val totalPop = allSwatches.sumOf { it.population }.coerceAtLeast(1)
    val hsvScratch = FloatArray(3)

    val scoredAll = allSwatches.map { swatch ->
        AndroidColor.colorToHSV(swatch.rgb, hsvScratch)
        val hue = hsvScratch[0]
        val sat = hsvScratch[1]
        val value = hsvScratch[2]
        val popShare = (swatch.population.toFloat() / totalPop).coerceIn(0f, 1f)
        val popWeight = sqrt(popShare)
        val chromaWeight = sat.pow(1.20f)
        val brightnessComfort = (1f - abs(value - 0.56f) * 0.72f).coerceIn(0.32f, 1.15f)
        val heroScore = popWeight * (0.30f + 1.45f * chromaWeight) * brightnessComfort
        ScoredSwatch(
            color = Color(swatch.rgb),
            hue = hue,
            sat = sat,
            value = value,
            population = swatch.population,
            popShare = popShare,
            heroScore = heroScore,
        )
    }.sortedByDescending { it.heroScore }

    // Filter out near-black bars/shadows and near-white specular highlights unless cover is extreme.
    val visibleSwatches = scoredAll.filter { s ->
        s.value >= 0.07f && !(s.value > 0.96f && s.sat < 0.12f)
    }.ifEmpty { scoredAll }

    val chromaticSignificant = visibleSwatches.filter { it.sat >= 0.07f && it.popShare >= 0.008f }
    val isMonochrome = chromaticSignificant.isEmpty()

    val primary = if (isMonochrome) {
        visibleSwatches.maxByOrNull { it.population } ?: scoredAll.first()
    } else {
        chromaticSignificant.first()
    }

    // Pick a secondary swatch with genuine hue or tonal contrast so animated orbs don't collapse.
    val secondaryCandidate = if (isMonochrome) {
        visibleSwatches.firstOrNull { abs(it.value - primary.value) > 0.18f }
    } else {
        chromaticSignificant
            .filter { it !== primary }
            .maxByOrNull { candidate ->
                val hueSep = hueDistanceDegrees(primary.hue, candidate.hue)
                val valSep = abs(primary.value - candidate.value)
                val sepFactor = when {
                    hueSep >= 28f -> 1.80f
                    hueSep >= 14f -> 1.35f
                    valSep >= 0.20f -> 1.05f
                    else -> 0.40f
                }
                candidate.heroScore * sepFactor
            }
            ?.takeIf { candidate ->
                hueDistanceDegrees(primary.hue, candidate.hue) >= 14f ||
                    abs(primary.value - candidate.value) >= 0.18f
            }
    }

    // Spatial correspondence: find which extracted swatch dominates top half vs bottom half of artwork.
    val w = bmp.width
    val h = bmp.height
    val candidates = (chromaticSignificant.ifEmpty { visibleSwatches }).take(6)

    fun pickRegionColor(yStartFrac: Float, yEndFrac: Float, fallback: Color): Color {
        if (candidates.size <= 1) return fallback
        val yStart = (h * yStartFrac).toInt().coerceIn(0, h - 1)
        val yEnd = (h * yEndFrac).toInt().coerceIn(yStart + 1, h)
        val scores = FloatArray(candidates.size)
        val step = 4
        for (y in yStart until yEnd step step) {
            for (x in 0 until w step step) {
                val px = bmp.getPixel(x, y)
                AndroidColor.colorToHSV(px, hsvScratch)
                val pxHue = hsvScratch[0]
                val pxSat = hsvScratch[1]
                val pxVal = hsvScratch[2]
                if (pxVal < 0.08f) continue
                var bestIdx = -1
                var bestDist = Float.MAX_VALUE
                for (i in candidates.indices) {
                    val c = candidates[i]
                    val hDist = if (pxSat < 0.12f || c.sat < 0.12f) {
                        0.4f
                    } else {
                        hueDistanceDegrees(pxHue, c.hue) / 180f
                    }
                    val sDist = abs(pxSat - c.sat)
                    val vDist = abs(pxVal - c.value)
                    val totalDist = hDist * 1.6f + sDist * 0.7f + vDist * 0.6f
                    if (totalDist < bestDist) {
                        bestDist = totalDist
                        bestIdx = i
                    }
                }
                if (bestIdx >= 0 && bestDist < 1.15f) {
                    val weight = 0.35f + pxSat * 1.25f
                    scores[bestIdx] += weight
                }
            }
        }
        val bestIndex = scores.indices.maxByOrNull { scores[it] } ?: -1
        return if (bestIndex >= 0 && scores[bestIndex] > 0f) candidates[bestIndex].color else fallback
    }

    val rawMid = primary.color
    val rawTop = pickRegionColor(0.0f, 0.40f, fallback = rawMid)
    val rawBottom = pickRegionColor(0.60f, 1.0f, fallback = secondaryCandidate?.color ?: rawMid)

    val rawSecondary = secondaryCandidate?.color ?: run {
        if (isMonochrome) {
            Color(0xFF424652)
        } else {
            // Subtle analogous depth shift so single-color covers remain rich and multi-dimensional
            val shift = if (primary.hue in 35f..210f) -22f else 22f
            val shiftedHue = (primary.hue + shift + 360f) % 360f
            Color.hsv(
                hue = shiftedHue,
                saturation = (primary.sat * 0.92f).coerceIn(0.28f, 0.88f),
                value = (primary.value * 0.86f).coerceIn(0.26f, 0.76f),
            )
        }
    }

    val rawAccent = if (isMonochrome) {
        Color(0xFFE6EAF2)
    } else {
        (p.lightVibrantSwatch?.rgb?.let { Color(it) }
            ?: p.vibrantSwatch?.rgb?.let { Color(it) }
            ?: chromaticSignificant.maxByOrNull { it.sat * (0.4f + it.value) * sqrt(it.popShare) }?.color
            ?: rawMid)
    }

    if (bmp !== rawBitmap) bmp.recycle()

    val darkTop = if (isMonochrome) {
        Color(0xFF262830)
    } else {
        shapeBackdropTone(
            color = rawTop,
            minLuminance = 0.024f,
            maxLuminance = 0.24f,
            minChromaticSat = 0.36f,
            satBoost = 1.32f,
        )
    }
    val richMid = if (isMonochrome) {
        Color(0xFF1D1F26)
    } else {
        shapeBackdropTone(
            color = rawMid,
            minLuminance = 0.032f,
            maxLuminance = 0.26f,
            minChromaticSat = 0.38f,
            satBoost = 1.34f,
        )
    }
    val deepBottom = if (isMonochrome) {
        Color(0xFF111217)
    } else {
        shapeBackdropTone(
            color = rawBottom,
            minLuminance = 0.014f,
            maxLuminance = 0.14f,
            minChromaticSat = 0.30f,
            satBoost = 1.24f,
        )
    }
    val secondaryTone = if (isMonochrome) {
        Color(0xFF2F333D)
    } else {
        shapeBackdropTone(
            color = rawSecondary,
            minLuminance = 0.055f,
            maxLuminance = 0.28f,
            minChromaticSat = 0.36f,
            satBoost = 1.32f,
        )
    }
    val softAccent = shapeAccentTone(rawAccent, isMonochrome = isMonochrome)
    val miniLightTint = shapeBackdropTone(
        color = rawMid,
        minLuminance = 0.032f,
        maxLuminance = 0.12f,
        minChromaticSat = 0.30f,
        satBoost = 1.22f,
    )

    return ArtworkPalette(
        top = darkTop,
        mid = richMid,
        bottom = deepBottom,
        accent = softAccent,
        secondary = secondaryTone,
        miniLightTint = miniLightTint,
        artworkBrightnessScale = 1f,
    )
}

private fun cachePalette(key: String, extracted: ArtworkPalette) {
    paletteMemoryCache.put(key, extracted)
    paletteStateMap[key] = extracted
}

/**
 * Extracts and broadcasts palette colors directly from a loaded Coil [Drawable],
 * ensuring slow-loading artwork immediately updates Full Player, Live Background, and MiniPlayer.
 */
suspend fun extractAndCachePaletteFromDrawable(imageUrl: String?, drawable: Drawable) {
    val key = imageUrl?.trim()?.takeIf { it.isNotBlank() } ?: return
    val extracted = withContext(Dispatchers.Default) {
        runCatching { buildPaletteFromDrawable(drawable) }.getOrNull()
    } ?: return
    withContext(Dispatchers.Main) {
        cachePalette(key, extracted)
    }
}

@Composable
fun rememberArtworkPalette(imageUrl: String?): ArtworkPalette {
    val context = LocalContext.current
    val key = remember(imageUrl) {
        imageUrl?.trim()?.takeIf { it.isNotBlank() }
    }

    LaunchedEffect(key) {
        if (key == null) return@LaunchedEffect
        paletteMemoryCache.get(key)?.let { cached ->
            if (paletteStateMap[key] != cached) {
                paletteStateMap[key] = cached
            }
            return@LaunchedEffect
        }
        val retryDelays = longArrayOf(0L, 600L, 1600L)
        for (waitMs in retryDelays) {
            if (waitMs > 0L) delay(waitMs)
            // Stop retrying if AsyncImage already populated the palette while waiting.
            if (paletteStateMap.containsKey(key) || paletteMemoryCache.get(key) != null) {
                return@LaunchedEffect
            }
            val extracted = withContext(Dispatchers.IO) {
                runCatching {
                    val request = ImageRequest.Builder(context)
                        .data(key)
                        .size(96, 96)
                        .allowHardware(false)
                        .build()
                    val result = context.imageLoader.execute(request)
                    if (result is SuccessResult) {
                        buildPaletteFromDrawable(result.drawable)
                    } else {
                        null
                    }
                }.getOrNull()
            }
            if (extracted != null) {
                cachePalette(key, extracted)
                return@LaunchedEffect
            }
        }
    }

    if (key == null) return ArtworkPalette()
    return paletteStateMap[key] ?: paletteMemoryCache.get(key) ?: ArtworkPalette()
}
