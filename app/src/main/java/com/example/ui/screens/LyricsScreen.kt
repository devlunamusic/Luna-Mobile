package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.LyricsSettings
import com.example.data.model.PlayerCustomization
import com.example.playback.PlaybackUiState
import com.example.ui.LyricsUiState
import com.example.ui.components.AppleMusicLiveBackground
import com.example.ui.components.ArtworkPalette
import com.example.ui.components.LyricsIntroDots
import com.example.ui.components.LyricsRomanizer
import com.example.ui.components.ParticleTimelineBar
import com.example.ui.components.StarfieldOverlay
import com.example.ui.components.buildKaraokeAnnotatedLine
import com.example.ui.components.formatDuration
import com.example.ui.components.rememberArtworkModel
import com.example.ui.components.rememberSmoothPlaybackPositionMs
import com.example.ui.theme.LunaIceCyan
import com.example.ui.theme.LunaOnIceCyan
import com.example.ui.theme.LunaOutline
import com.example.ui.theme.LunaSurfaceElevated
import com.example.ui.theme.LunaSurfaceGlass
import com.example.ui.theme.LunaTextPrimary
import com.example.ui.theme.LunaTextSecondary
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
fun LyricsScreen(
    playbackState: PlaybackUiState,
    palette: ArtworkPalette,
    lyricsState: LyricsUiState,
    onClose: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    customization: PlayerCustomization = PlayerCustomization(),
    lyricsSettings: LyricsSettings = LyricsSettings(),
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onClose)

    val track = playbackState.currentTrack ?: return
    val listState = rememberLazyListState()

    val isActivelyPlaying = playbackState.isPlaying && !playbackState.isBuffering
    // 60fps interpolated position while playing for fluid word/letter karaoke fill & intro dots
    val smoothPosMs = rememberSmoothPlaybackPositionMs(
        trackId = track.id,
        isPlaying = isActivelyPlaying,
        positionMs = playbackState.positionMs,
    )

    val syncedLines = (lyricsState as? LyricsUiState.Loaded)?.data?.syncedLines.orEmpty()
    val hasIntroDots = syncedLines.isNotEmpty() && syncedLines.first().timestampMs > 1200L
    val activeDisplayIndex = when {
        syncedLines.isEmpty() -> -1
        hasIntroDots && smoothPosMs < syncedLines.first().timestampMs - 160L -> 0
        else -> {
            val rawIdx = syncedLines.indexOfLast { it.timestampMs <= smoothPosMs + 160L }.coerceAtLeast(0)
            if (hasIntroDots) rawIdx + 1 else rawIdx
        }
    }

    val isUserDragging by listState.interactionSource.collectIsDraggedAsState()
    var isUserScrolling by remember { mutableStateOf(false) }
    var isAutoScrollPaused by remember { mutableStateOf(false) }
    var userScrollTick by remember { mutableIntStateOf(0) }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && abs(available.y) > 0.5f) {
                    isUserScrolling = true
                    isAutoScrollPaused = true
                    userScrollTick++
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                // Dragging downward when already at the top of the lyrics dismisses the lyrics view
                if (source == NestedScrollSource.UserInput && available.y > 40f &&
                    listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                ) {
                    onClose()
                }
                return Offset.Zero
            }
        }
    }

    // Reset manual scroll pause when switching tracks
    LaunchedEffect(track.id) {
        isUserScrolling = false
        isAutoScrollPaused = false
    }

    // Fast blur recovery (~90-120ms total) as soon as user drag stops
    LaunchedEffect(isUserDragging, userScrollTick) {
        if (isUserDragging) {
            isUserScrolling = true
            isAutoScrollPaused = true
        } else {
            delay(35L)
            isUserScrolling = false
        }
    }

    // Keep auto-scroll paused for 3.5s after manual scroll/fling settles so user can read freely.
    // Only user input triggers isAutoScrollPaused; programmatic auto-scroll never pauses itself.
    LaunchedEffect(isUserDragging, listState.isScrollInProgress, isAutoScrollPaused, userScrollTick) {
        if (isAutoScrollPaused && !isUserDragging && !listState.isScrollInProgress) {
            delay(3500L)
            isAutoScrollPaused = false
        }
    }

    val backgroundArtwork = rememberArtworkModel(mediaId = track.id, rawUrl = track.thumbnailUrl)

    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        AppleMusicLiveBackground(
            artworkUrl = backgroundArtwork,
            palette = palette,
            liveEnabled = customization.liveBackground,
            themeGradientEnabled = customization.themeGradient,
        )
        StarfieldOverlay(dotCount = 26, maxAlpha = 0.28f, seed = 313)

        when (lyricsState) {
            is LyricsUiState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(color = LunaIceCyan, strokeWidth = 2.5.dp)
                        Text(
                            text = stringResource(R.string.lyrics_loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = LunaTextSecondary,
                        )
                    }
                }
            }

            is LyricsUiState.Loaded -> {
                val data = lyricsState.data
                if (data.syncedLines.isNotEmpty()) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val focalTopPadding = (maxHeight * 0.28f).coerceIn(148.dp, 260.dp)

                        // Smoothly glide the finished line upward and pull the next line into its exact focal spot
                        LaunchedEffect(track.id, activeDisplayIndex, isAutoScrollPaused, syncedLines.size, lyricsSettings.autoScrollLyrics) {
                            if (!lyricsSettings.autoScrollLyrics || syncedLines.isEmpty() || activeDisplayIndex < 0 || isAutoScrollPaused) return@LaunchedEffect
                            // Wait one frame so newly active line height/layout measurements are current
                            withFrameNanos { }
                            val maxItemIndex = (if (hasIntroDots) syncedLines.size else syncedLines.size - 1).coerceAtLeast(0)
                            val targetIndex = activeDisplayIndex.coerceIn(0, maxItemIndex)
                            val visibleInfo = listState.layoutInfo.visibleItemsInfo
                                .firstOrNull { it.index == targetIndex }
                            if (visibleInfo != null) {
                                val deltaPx = visibleInfo.offset.toFloat()
                                if (abs(deltaPx) > 4f) {
                                    listState.animateScrollBy(
                                        value = deltaPx,
                                        animationSpec = tween(
                                            durationMillis = 520,
                                            easing = FastOutSlowInEasing,
                                        ),
                                    )
                                }
                            } else {
                                listState.animateScrollToItem(
                                    index = targetIndex,
                                    scrollOffset = 0,
                                )
                            }
                        }

                        val scrollBottomPadding = (maxHeight - focalTopPadding - 40.dp).coerceAtLeast(320.dp)
                        LazyColumn(
                            state = listState,
                            userScrollEnabled = true,
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(nestedScrollConnection)
                                .testTag("synced_lyrics_list"),
                            contentPadding = PaddingValues(
                                start = 24.dp,
                                end = 24.dp,
                                top = focalTopPadding,
                                bottom = scrollBottomPadding,
                            ),
                            verticalArrangement = Arrangement.spacedBy((18f * lyricsSettings.lyricsLineSpacing).coerceIn(14f, 40f).dp),
                        ) {
                            if (hasIntroDots) {
                                item(key = "intro_dots") {
                                    val distance = abs(0 - activeDisplayIndex)
                                    val isActive = activeDisplayIndex == 0
                                    val targetAlpha = when {
                                        isActive -> 1f
                                        distance == 1 -> 0.62f
                                        distance == 2 -> 0.44f
                                        distance == 3 -> 0.30f
                                        else -> 0.20f
                                    }
                                    val animAlpha by animateFloatAsState(
                                        targetValue = targetAlpha,
                                        animationSpec = tween(90),
                                        label = "intro_dots_alpha",
                                    )
                                    val targetBlur = if (lyricsSettings.blurLyricsLines && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !isUserScrolling) {
                                        when (distance) {
                                            0 -> 0.dp
                                            1 -> 1.0.dp
                                            2 -> 2.0.dp
                                            3 -> 3.0.dp
                                            else -> 4.0.dp
                                        }
                                    } else {
                                        0.dp
                                    }
                                    val animBlur by animateDpAsState(
                                        targetValue = targetBlur,
                                        animationSpec = tween(90, easing = FastOutSlowInEasing),
                                        label = "intro_dots_blur",
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .graphicsLayer { alpha = animAlpha }
                                            .then(
                                                if (animBlur > 0.05.dp) {
                                                    Modifier.blur(
                                                        radius = animBlur,
                                                        edgeTreatment = BlurredEdgeTreatment.Unbounded,
                                                    )
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .clip(RoundedCornerShape(10.dp))
                                            .then(
                                                if (lyricsSettings.changeLyricsOnClick) {
                                                    Modifier.clickable {
                                                        isUserScrolling = false
                                                        isAutoScrollPaused = false
                                                        onSeek(0L)
                                                    }
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .padding(vertical = 8.dp)
                                            .testTag("lyrics_intro_dots"),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        LyricsIntroDots(
                                            isActive = isActive,
                                            isPlaying = isActivelyPlaying,
                                            positionMs = smoothPosMs,
                                            introEndMs = data.syncedLines.first().timestampMs,
                                            dotSize = 6.dp,
                                            spacing = 2.dp,
                                        )
                                    }
                                }
                            }

                            itemsIndexed(data.syncedLines, key = { i, l -> "${i}_${l.timestampMs}" }) { index, line ->
                                val displayIndex = index + (if (hasIntroDots) 1 else 0)
                                val distance = abs(displayIndex - activeDisplayIndex)
                                val isActive = displayIndex == activeDisplayIndex
                                val targetAlpha = when {
                                    isActive -> 1f
                                    distance == 1 -> 0.62f
                                    distance == 2 -> 0.44f
                                    distance == 3 -> 0.30f
                                    else -> 0.20f
                                }
                                val animAlpha by animateFloatAsState(
                                    targetValue = targetAlpha,
                                    animationSpec = tween(90),
                                    label = "lyric_alpha",
                                )
                                val targetBlur = if (lyricsSettings.blurLyricsLines && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !isUserScrolling) {
                                    when (distance) {
                                        0 -> 0.dp
                                        1 -> 1.0.dp
                                        2 -> 2.0.dp
                                        3 -> 3.0.dp
                                        else -> 4.0.dp
                                    }
                                } else {
                                    0.dp
                                }
                                val animBlur by animateDpAsState(
                                    targetValue = targetBlur,
                                    animationSpec = tween(90, easing = FastOutSlowInEasing),
                                    label = "lyric_blur",
                                )
                                val animScale by animateFloatAsState(
                                    targetValue = if (isActive) 1.0f else 0.96f,
                                    animationSpec = tween(180, easing = FastOutSlowInEasing),
                                    label = "lyric_scale",
                                )

                                val nextStart = data.syncedLines.getOrNull(index + 1)?.timestampMs
                                val annotatedLine = if (isActive) {
                                    buildKaraokeAnnotatedLine(
                                        line = line,
                                        nextLineTimestampMs = nextStart,
                                        positionMs = smoothPosMs,
                                    )
                                } else {
                                    AnnotatedString(line.text)
                                }

                                val activeSp = lyricsSettings.lyricsTextSizeSp.coerceIn(18, 36).toFloat()
                                val inactiveSp = (activeSp * 0.87f).coerceAtLeast(15f)
                                val displayFontSize = (if (isActive) activeSp else inactiveSp).sp
                                val displayLineHeight = ((if (isActive) activeSp else inactiveSp) * lyricsSettings.lyricsLineSpacing).sp
                                val romanizedLine = remember(
                                    line.text,
                                    lyricsSettings.romanizeJapanese,
                                    lyricsSettings.romanizeKorean,
                                    lyricsSettings.romanizeChinese,
                                    lyricsSettings.romanizeHindi,
                                    lyricsSettings.romanizeTamil,
                                ) {
                                    LyricsRomanizer.romanizeIfEnabled(
                                        text = line.text,
                                        romanizeJapanese = lyricsSettings.romanizeJapanese,
                                        romanizeKorean = lyricsSettings.romanizeKorean,
                                        romanizeChinese = lyricsSettings.romanizeChinese,
                                        romanizeHindi = lyricsSettings.romanizeHindi,
                                        romanizeTamil = lyricsSettings.romanizeTamil,
                                    )
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            alpha = animAlpha
                                            scaleX = animScale
                                            scaleY = animScale
                                        }
                                        .then(
                                            if (animBlur > 0.05.dp) {
                                                Modifier.blur(
                                                    radius = animBlur,
                                                    edgeTreatment = BlurredEdgeTreatment.Unbounded,
                                                )
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .clip(RoundedCornerShape(10.dp))
                                        .then(
                                            if (lyricsSettings.changeLyricsOnClick) {
                                                Modifier.clickable {
                                                    isUserScrolling = false
                                                    isAutoScrollPaused = false
                                                    onSeek(line.timestampMs)
                                                }
                                            } else {
                                                Modifier
                                            },
                                        ),
                                ) {
                                    Text(
                                        text = annotatedLine,
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontSize = displayFontSize,
                                            lineHeight = displayLineHeight,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = if (isActive) Color.White else Color(0xFFD1D1D6),
                                        textAlign = TextAlign.Start,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    if (!romanizedLine.isNullOrBlank()) {
                                        Text(
                                            text = romanizedLine,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontSize = (displayFontSize.value * 0.56f).coerceIn(11f, 18f).sp,
                                                lineHeight = (displayFontSize.value * 0.72f).coerceIn(14f, 24f).sp,
                                                fontWeight = FontWeight.Medium,
                                            ),
                                            color = (if (isActive) Color.White else Color(0xFFD1D1D6)).copy(alpha = 0.74f),
                                            textAlign = TextAlign.Start,
                                            modifier = Modifier.padding(top = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (!data.plainText.isNullOrBlank()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 24.dp,
                            end = 24.dp,
                            top = 140.dp,
                            bottom = 240.dp,
                        ),
                    ) {
                        item {
                            val plainFontSize = (lyricsSettings.lyricsTextSizeSp * 0.78f).coerceIn(15f, 28f)
                            val plainLines = remember(
                                data.plainText,
                                lyricsSettings.romanizeJapanese,
                                lyricsSettings.romanizeKorean,
                                lyricsSettings.romanizeChinese,
                                lyricsSettings.romanizeHindi,
                                lyricsSettings.romanizeTamil,
                            ) {
                                data.plainText.lines()
                            }
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                plainLines.forEach { rawLine ->
                                    if (rawLine.isBlank()) {
                                        Spacer(Modifier.height(10.dp))
                                    } else {
                                        Text(
                                            text = rawLine,
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontSize = plainFontSize.sp,
                                                lineHeight = (plainFontSize * lyricsSettings.lyricsLineSpacing).sp,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = LunaTextPrimary.copy(alpha = 0.88f),
                                            textAlign = TextAlign.Start,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        val romanized = LyricsRomanizer.romanizeIfEnabled(
                                            text = rawLine,
                                            romanizeJapanese = lyricsSettings.romanizeJapanese,
                                            romanizeKorean = lyricsSettings.romanizeKorean,
                                            romanizeChinese = lyricsSettings.romanizeChinese,
                                            romanizeHindi = lyricsSettings.romanizeHindi,
                                            romanizeTamil = lyricsSettings.romanizeTamil,
                                        )
                                        if (!romanized.isNullOrBlank()) {
                                            Text(
                                                text = romanized,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontSize = (plainFontSize * 0.62f).coerceIn(11f, 17f).sp,
                                                    fontWeight = FontWeight.Medium,
                                                ),
                                                color = LunaTextPrimary.copy(alpha = 0.64f),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.lyrics_empty),
                            style = MaterialTheme.typography.titleMedium,
                            color = LunaTextSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            is LyricsUiState.Idle -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.lyrics_empty),
                        style = MaterialTheme.typography.titleMedium,
                        color = LunaTextSecondary,
                    )
                }
            }
        }

        // Top floating pill header
        Surface(
            shape = RoundedCornerShape(36.dp),
            color = LunaSurfaceGlass.copy(alpha = 0.90f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .border(1.dp, LunaOutline, RoundedCornerShape(36.dp))
                .pointerInput(Unit) {
                    var dragY = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dragY = 0f },
                        onVerticalDrag = { change, dragAmount ->
                            dragY += dragAmount
                            if (dragY > 30f) {
                                change.consume()
                                onClose()
                            }
                        },
                    )
                },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("lyrics_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.cd_close),
                        tint = LunaTextPrimary,
                        modifier = Modifier.size(28.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(LunaSurfaceElevated),
                    contentAlignment = Alignment.Center,
                ) {
                    val headerArtwork = rememberArtworkModel(mediaId = track.id, rawUrl = track.thumbnailUrl)
                    if (headerArtwork.isNotBlank()) {
                        AsyncImage(
                            model = headerArtwork,
                            contentDescription = stringResource(R.string.cd_album_art),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = LunaIceCyan)
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = LunaTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val loadedProvider = (lyricsState as? LyricsUiState.Loaded)?.data?.providerName
                    Text(
                        text = if (!loadedProvider.isNullOrBlank()) "${track.artist} • $loadedProvider" else track.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = LunaTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Bottom frosted control dock with particle timeline + transport buttons
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = LunaSurfaceGlass,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .border(1.dp, LunaOutline, RoundedCornerShape(30.dp)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ParticleTimelineBar(
                    positionMs = playbackState.positionMs,
                    durationMs = playbackState.durationMs,
                    isPlaying = playbackState.isPlaying,
                    accentColor = palette.accent,
                    onSeek = onSeek,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatDuration(playbackState.positionMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = LunaTextSecondary,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = formatDuration(playbackState.durationMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = LunaTextSecondary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }

                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onPrevious) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = stringResource(R.string.cd_previous),
                            tint = LunaTextPrimary,
                            modifier = Modifier.size(34.dp),
                        )
                    }

                    val targetPlayButtonBg = if (customization.liveBackground) {
                        palette.accent.copy(alpha = 0.92f)
                    } else {
                        palette.accent
                    }
                    val playButtonTint = if (palette.accent.luminance() > 0.42f) {
                        LunaOnIceCyan
                    } else {
                        Color.White
                    }
                    Box(
                        modifier = Modifier
                            .size(70.dp)
                            .clip(CircleShape)
                            .background(targetPlayButtonBg)
                            .clickable(onClick = onTogglePlayPause)
                            .testTag("lyrics_play_pause_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (playbackState.isBuffering) {
                            CircularProgressIndicator(
                                color = playButtonTint,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(32.dp),
                            )
                        } else {
                            Icon(
                                imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(if (playbackState.isPlaying) R.string.cd_pause else R.string.cd_play),
                                tint = playButtonTint,
                                modifier = Modifier.size(36.dp),
                            )
                        }
                    }

                    IconButton(onClick = onNext) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = stringResource(R.string.cd_next),
                            tint = LunaTextPrimary,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
            }
        }
    }
}

