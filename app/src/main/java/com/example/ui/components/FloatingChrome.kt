package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import kotlin.math.abs
import java.util.Random
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.Track
import com.example.ui.theme.LunaIceCyan
import com.example.ui.theme.LunaNavBarFallbackBottom
import com.example.ui.theme.LunaNavBarFallbackTop
import com.example.ui.theme.LunaNavBarGlassBottom
import com.example.ui.theme.LunaNavBarGlassTop
import com.example.ui.theme.LunaNavInactiveTint
import com.example.ui.theme.LunaNavPillActiveBottom
import com.example.ui.theme.LunaNavPillActiveFallbackBottom
import com.example.ui.theme.LunaNavPillActiveFallbackTop
import com.example.ui.theme.LunaNavPillActiveTop
import com.example.ui.theme.LunaSurfaceElevated

enum class LunaTab(val route: String, val labelRes: Int) {
    HOME("home", R.string.nav_home),
    SEARCH("search", R.string.nav_search),
    LIBRARY("library", R.string.nav_library),
}

/**
 * Floating translucent frosted-glass MiniPlayer (tinted & blurred with the current song artwork)
 * paired with a dark charcoal Bottom Navigation Bar with a crisp white-bordered active tab pill.
 */
@Composable
fun FloatingBottomChrome(
    currentTab: LunaTab,
    onSelectTab: (LunaTab) -> Unit,
    currentTrack: Track?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    accentColor: Color,
    palette: ArtworkPalette = ArtworkPalette(accent = accentColor),
    onMiniPlayerClick: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    showBottomNav: Boolean = true,
    backdropLayer: GraphicsLayer? = null,
    backdropOriginProvider: () -> Offset = { Offset.Zero },
) {
    Column(
        modifier = modifier
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .fillMaxWidth(0.90f)
            .widthIn(max = 540.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AnimatedVisibility(
            visible = currentTrack != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            currentTrack?.let { track ->
                LunaMiniPlayer(
                    track = track,
                    isPlaying = isPlaying,
                    isBuffering = isBuffering,
                    palette = palette,
                    backdropLayer = backdropLayer,
                    backdropOriginProvider = backdropOriginProvider,
                    onClick = onMiniPlayerClick,
                    onTogglePlayPause = onTogglePlayPause,
                    onPrevious = onPrevious,
                    onNext = onNext,
                )
            }
        }

        AnimatedVisibility(
            visible = showBottomNav,
            enter = slideInVertically { it } + expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
            exit = slideOutVertically { it } + shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut(),
        ) {
            LunaFloatingNavBar(
                currentTab = currentTab,
                backdropLayer = backdropLayer,
                backdropOriginProvider = backdropOriginProvider,
                onSelectTab = onSelectTab,
            )
        }
    }
}


private val matteGrainImageBitmap: ImageBitmap by lazy {
    val size = 128
    val pixels = IntArray(size * size)
    val rng = Random(42019L)
    for (i in pixels.indices) {
        val sample = (rng.nextFloat() + rng.nextFloat()) * 0.5f - 0.5f
        val magnitude = abs(sample) * 2f
        val alpha = (magnitude * 18f).toInt().coerceIn(0, 18)
        pixels[i] = if (sample >= 0f) {
            AndroidColor.argb(alpha, 245, 247, 252)
        } else {
            AndroidColor.argb(alpha, 8, 9, 12)
        }
    }
    Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
}

@Composable
internal fun MatteGrainOverlay(
    modifier: Modifier = Modifier,
    alpha: Float = 0.41f,
) {
    val brush = remember {
        ShaderBrush(
            ImageShader(
                image = matteGrainImageBitmap,
                tileModeX = TileMode.Repeated,
                tileModeY = TileMode.Repeated,
            ),
        )
    }
    Box(
        modifier = modifier.drawBehind {
            drawRect(brush = brush, alpha = alpha)
        },
    )
}

@Composable
internal fun FrostedBackdropBlurLayer(
    backdropLayer: GraphicsLayer?,
    backdropOriginProvider: () -> Offset,
    pillOriginProvider: () -> Offset,
    modifier: Modifier = Modifier,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && backdropLayer != null) {
        Box(modifier = modifier) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .blur(
                        radius = 17.25.dp,
                        edgeTreatment = BlurredEdgeTreatment.Rectangle,
                    )
                    .drawBehind {
                        if (backdropLayer.size.width > 0 && backdropLayer.size.height > 0) {
                            val delta = pillOriginProvider() - backdropOriginProvider()
                            translate(left = -delta.x, top = -delta.y) {
                                drawLayer(backdropLayer)
                            }
                        }
                    },
            )
            // Subtle matte veil just enough to take off glossy shine while letting blurred color pass through
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color(0xFF1F2127).copy(alpha = 0.17f)),
            )
        }
    }
}

@Composable
private fun LunaMiniPlayer(
    track: Track,
    isPlaying: Boolean,
    isBuffering: Boolean,
    palette: ArtworkPalette,
    backdropLayer: GraphicsLayer?,
    backdropOriginProvider: () -> Offset,
    onClick: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    val pillShape = RoundedCornerShape(29.dp)
    val artworkModel = rememberArtworkModel(mediaId = track.id, rawUrl = track.thumbnailUrl)
    val hasHardwareBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && backdropLayer != null
    var pillOriginInRoot by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .shadow(
                elevation = 8.dp,
                shape = pillShape,
                ambientColor = Color.Black.copy(alpha = 0.36f),
                spotColor = Color.Black.copy(alpha = 0.36f),
            )
            .onGloballyPositioned { coords ->
                pillOriginInRoot = coords.positionInRoot()
            }
            .clip(pillShape)
            .border(
                width = 0.6.dp,
                color = Color.White.copy(alpha = 0.12f),
                shape = pillShape,
            )
            .clickable(onClick = onClick)
            .testTag("mini_player_card"),
    ) {
        FrostedBackdropBlurLayer(
            backdropLayer = backdropLayer,
            backdropOriginProvider = backdropOriginProvider,
            pillOriginProvider = { pillOriginInRoot },
            modifier = Modifier.matchParentSize(),
        )

        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colors = if (hasHardwareBlur) {
                            listOf(LunaNavBarGlassTop, LunaNavBarGlassBottom)
                        } else {
                            listOf(LunaNavBarFallbackTop, LunaNavBarFallbackBottom)
                        },
                    ),
                ),
        )

        MatteGrainOverlay(
            modifier = Modifier.matchParentSize(),
            alpha = 0.41f,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(start = 7.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(43.dp)
                    .clip(CircleShape)
                    .background(LunaSurfaceElevated)
                    .border(0.5.dp, Color.White.copy(alpha = 0.18f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (artworkModel.isNotBlank()) {
                    AsyncImage(
                        model = artworkModel,
                        contentDescription = stringResource(R.string.cd_album_art),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = LunaIceCyan,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(Modifier.width(6.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.32f),
                            blurRadius = 5f,
                        ),
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.26f),
                            blurRadius = 4f,
                        ),
                    ),
                    color = Color.White.copy(alpha = 0.90f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Uniform lightly-matte frosted circular transport controls matching the bottom nav bar (48.dp touch target)
            val buttonFill = if (hasHardwareBlur) {
                Color.White.copy(alpha = 0.11f)
            } else {
                Color.White.copy(alpha = 0.14f)
            }

            MiniPlayerGlassControlButton(
                onClick = onPrevious,
                visualSize = 31.dp,
                borderAlpha = 0.13f,
                fillColor = buttonFill,
                testTag = "mini_player_prev_button",
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = stringResource(R.string.cd_previous),
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }

            MiniPlayerGlassControlButton(
                onClick = onTogglePlayPause,
                visualSize = 37.dp,
                borderAlpha = 0.18f,
                fillColor = buttonFill,
                testTag = "mini_player_play_pause_button",
            ) {
                if (isBuffering) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 1.8.dp,
                        modifier = Modifier.size(17.dp),
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            MiniPlayerGlassControlButton(
                onClick = onNext,
                visualSize = 31.dp,
                borderAlpha = 0.13f,
                fillColor = buttonFill,
                testTag = "mini_player_next_button",
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = stringResource(R.string.cd_next),
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun MiniPlayerGlassControlButton(
    onClick: () -> Unit,
    visualSize: Dp,
    borderAlpha: Float,
    fillColor: Color,
    testTag: String,
    content: @Composable () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.testTag(testTag),
    ) {
        Box(
            modifier = Modifier
                .size(visualSize)
                .clip(CircleShape)
                .background(fillColor)
                .border(
                    width = 0.5.dp,
                    color = Color.White.copy(alpha = borderAlpha),
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

@Composable
private fun LunaFloatingNavBar(
    currentTab: LunaTab,
    backdropLayer: GraphicsLayer?,
    backdropOriginProvider: () -> Offset,
    onSelectTab: (LunaTab) -> Unit,
) {
    val barShape = RoundedCornerShape(29.dp)
    val hasHardwareBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && backdropLayer != null
    var barOriginInRoot by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(57.dp)
            .shadow(
                elevation = 8.dp,
                shape = barShape,
                ambientColor = Color.Black.copy(alpha = 0.36f),
                spotColor = Color.Black.copy(alpha = 0.36f),
            )
            .onGloballyPositioned { coords ->
                barOriginInRoot = coords.positionInRoot()
            }
            .clip(barShape)
            .border(
                width = 0.6.dp,
                color = Color.White.copy(alpha = 0.12f),
                shape = barShape,
            ),
    ) {
        FrostedBackdropBlurLayer(
            backdropLayer = backdropLayer,
            backdropOriginProvider = backdropOriginProvider,
            pillOriginProvider = { barOriginInRoot },
            modifier = Modifier.matchParentSize(),
        )

        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colors = if (hasHardwareBlur) {
                            listOf(LunaNavBarGlassTop, LunaNavBarGlassBottom)
                        } else {
                            listOf(LunaNavBarFallbackTop, LunaNavBarFallbackBottom)
                        },
                    ),
                ),
        )

        MatteGrainOverlay(
            modifier = Modifier.matchParentSize(),
            alpha = 0.41f,
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 2.5.dp),
        ) {
            val tabs = LunaTab.entries
            val tabWidth = maxWidth / tabs.size.coerceAtLeast(1)
            val pillShape = RoundedCornerShape(26.dp)
            val animatedTabIndex by animateFloatAsState(
                targetValue = currentTab.ordinal.toFloat(),
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                label = "nav_pill_index",
            )

            // Smoothly sliding active liquid glass pill
            Box(
                modifier = Modifier
                    .width(tabWidth)
                    .height(52.dp)
                    .graphicsLayer {
                        translationX = size.width * animatedTabIndex
                    }
                    .clip(pillShape)
                    .background(
                        Brush.verticalGradient(
                            if (hasHardwareBlur) {
                                listOf(LunaNavPillActiveTop, LunaNavPillActiveBottom)
                            } else {
                                listOf(LunaNavPillActiveFallbackTop, LunaNavPillActiveFallbackBottom)
                            },
                        ),
                    )
                    .border(
                        width = 0.6.dp,
                        color = Color.White.copy(alpha = 0.16f),
                        shape = pillShape,
                    ),
            ) {
                MatteGrainOverlay(
                    modifier = Modifier.matchParentSize(),
                    alpha = 0.32f,
                )
            }

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                tabs.forEach { tab ->
                    val selected = tab == currentTab
                    val contentTint by animateColorAsState(
                        targetValue = if (selected) Color.White else LunaNavInactiveTint,
                        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                        label = "nav_tint_${tab.route}",
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.07f else 1.0f,
                        animationSpec = spring(
                            dampingRatio = 0.72f,
                            stiffness = Spring.StiffnessMedium,
                        ),
                        label = "nav_scale_${tab.route}",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(pillShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onSelectTab(tab) }
                            .testTag("nav_tab_${tab.route}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            },
                        ) {
                            when (tab) {
                                LunaTab.HOME -> LunaNavHomeIcon(
                                    selected = selected,
                                    tint = contentTint,
                                    modifier = Modifier.size(19.dp),
                                )
                                LunaTab.SEARCH -> LunaNavSearchIcon(
                                    selected = selected,
                                    tint = contentTint,
                                    modifier = Modifier.size(19.dp),
                                )
                                LunaTab.LIBRARY -> LunaNavLibraryIcon(
                                    selected = selected,
                                    tint = contentTint,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = stringResource(tab.labelRes),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = contentTint,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
