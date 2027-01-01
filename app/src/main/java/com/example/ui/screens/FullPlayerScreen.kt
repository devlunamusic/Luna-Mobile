package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.ArtistProfileInfo
import com.example.data.model.ArtworkDisplayMode
import com.example.data.model.DownloadState
import com.example.data.model.LyricLine
import com.example.data.model.LyricsProvider
import com.example.data.model.PlayerCustomization
import com.example.data.model.RepeatMode
import com.example.data.model.ResolvedStream
import com.example.data.model.Track
import com.example.data.model.TrackCanvasResult
import com.example.data.network.InnerTubeClient
import com.example.playback.PlaybackUiState
import com.example.ui.LyricsUiState
import com.example.ui.components.AnimatedArtworkCanvas
import com.example.ui.components.AppleMusicLiveBackground
import com.example.ui.components.ArtworkPalette
import com.example.ui.components.LyricsIntroDots
import com.example.ui.components.MatteGrainOverlay
import com.example.ui.components.ParticleTimelineBar
import com.example.ui.components.buildKaraokeAnnotatedLine
import com.example.ui.components.formatDuration
import androidx.compose.ui.platform.LocalContext
import coil.request.ImageRequest
import com.example.ui.components.extractAndCachePaletteFromDrawable
import com.example.ui.components.rememberArtworkModel
import com.example.ui.components.rememberSmoothPlaybackPositionMs
import kotlinx.coroutines.launch
import com.example.ui.theme.LunaIceCyan
import com.example.ui.theme.LunaLikeActive
import com.example.ui.theme.LunaOnIceCyan
import com.example.ui.theme.LunaSurfaceElevated
import com.example.ui.theme.LunaTextPrimary
import com.example.ui.theme.LunaTextSecondary

private sealed interface LyricPreviewState {
    val transitionKey: String

    data class IntroDots(val introEndMs: Long) : LyricPreviewState {
        override val transitionKey: String = "intro_dots"
    }

    data class SyncedLine(
        val index: Int,
        val line: LyricLine,
        val nextTimestampMs: Long?,
    ) : LyricPreviewState {
        override val transitionKey: String = "line_${index}_${line.timestampMs}"
    }

    data class PlainLine(val text: String) : LyricPreviewState {
        override val transitionKey: String = "plain_$text"
    }

    data object Loading : LyricPreviewState {
        override val transitionKey: String = "loading"
    }

    data object Hint : LyricPreviewState {
        override val transitionKey: String = "hint"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FullPlayerScreen(
    playbackState: PlaybackUiState,
    palette: ArtworkPalette,
    trackArtists: List<ArtistProfileInfo> = emptyList(),
    lyricsState: LyricsUiState,
    selectedLyricsProvider: LyricsProvider,
    isLiked: Boolean,
    downloadState: DownloadState,
    customization: PlayerCustomization = PlayerCustomization(),
    videoEnabled: Boolean = false,
    startInVideoMode: Boolean = false,
    maxVideoHeight: Int = 720,
    resolveCanvas: suspend (trackKey: String, title: String, artist: String) -> TrackCanvasResult = { key, _, _ ->
        TrackCanvasResult(trackKey = key)
    },
    resolveVideo: suspend (Track) -> ResolvedStream? = { null },
    onClose: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: (Track) -> Unit,
    onOpenLyrics: () -> Unit,
    onSelectLyricsProvider: (LyricsProvider) -> Unit,
    onOpenQueue: () -> Unit,
    onDownloadOrRemove: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onSubscribeArtist: (Track) -> Unit,
    onStartRadio: (Track) -> Unit = {},
    onViewArtist: (Track) -> Unit = {},
    onSelectArtist: (ArtistProfileInfo) -> Unit = { artist ->
        onViewArtist(
            (playbackState.currentTrack ?: Track(id = "", title = "", artist = artist.name, thumbnailUrl = "")).copy(
                artist = artist.name,
                artistId = artist.artistId,
            ),
        )
    },
    onViewAlbum: (Track) -> Unit = {},
    onMarkAsAi: (Track) -> Unit = {},
    onCycleSleepTimer: () -> Unit = {},
    onCycleSpeed: () -> Unit = {},
    onUpdateCustomization: (PlayerCustomization) -> Unit = {},
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onClose)

    val track = playbackState.currentTrack ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showMoreMenuSheet by remember { mutableStateOf(false) }
    var showCustomizationSheet by remember { mutableStateOf(false) }
    var displayMode by remember(track.id) { mutableStateOf(ArtworkDisplayMode.SONG) }
    var canvasToggleTrigger by remember(track.id) { mutableIntStateOf(0) }

    val artistCandidates = remember(track.id, track.artist, track.artistId, trackArtists) {
        if (trackArtists.isNotEmpty()) {
            trackArtists
        } else {
            val names = InnerTubeClient.parseArtistNamesFallback(track.artist)
                .ifEmpty { listOf(track.artist.ifBlank { "Artist" }) }
            names.map { name ->
                ArtistProfileInfo(
                    name = name,
                    artistId = if (names.size == 1) track.artistId else null,
                )
            }
        }
    }

    val isActivelyPlaying = playbackState.isPlaying && !playbackState.isBuffering
    val smoothPosMs = rememberSmoothPlaybackPositionMs(
        trackId = track.id,
        isPlaying = isActivelyPlaying,
        positionMs = playbackState.positionMs,
    )

    // Determine active synced lyric line or instrumental intro dots (`...`) above the song title
    val previewState: LyricPreviewState = when (lyricsState) {
        is LyricsUiState.Loaded -> {
            val lines = lyricsState.data.syncedLines
            if (lines.isNotEmpty()) {
                val firstStart = lines.first().timestampMs
                if (firstStart > 1200L && smoothPosMs < firstStart - 160L) {
                    LyricPreviewState.IntroDots(introEndMs = firstStart)
                } else {
                    val idx = lines.indexOfLast { it.timestampMs <= smoothPosMs + 160L }.coerceAtLeast(0)
                    LyricPreviewState.SyncedLine(
                        index = idx,
                        line = lines[idx],
                        nextTimestampMs = lines.getOrNull(idx + 1)?.timestampMs,
                    )
                }
            } else {
                val plainFirst = lyricsState.data.plainText?.lineSequence()?.firstOrNull { it.isNotBlank() }
                if (!plainFirst.isNullOrBlank()) LyricPreviewState.PlainLine(plainFirst) else LyricPreviewState.Hint
            }
        }
        is LyricsUiState.Loading -> LyricPreviewState.Loading
        else -> LyricPreviewState.Hint
    }

    val artworkModel = rememberArtworkModel(
        mediaId = track.id,
        rawUrl = track.thumbnailUrl,
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        AppleMusicLiveBackground(
            artworkUrl = artworkModel,
            palette = palette,
            liveEnabled = customization.liveBackground,
            themeGradientEnabled = customization.themeGradient,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top bar: minimize chevron, "Now Playing" + source mix, 3-dot overflow menu
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("full_player_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.cd_close),
                        tint = LunaTextPrimary,
                        modifier = Modifier.size(30.dp),
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(R.string.now_playing),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                        color = LunaTextPrimary.copy(alpha = 0.9f),
                    )
                    Spacer(Modifier.height(2.dp))
                    val headerSubtitle = when (track.sourceLabel) {
                        "Audio", "Video", "" -> track.album?.takeIf { it.isNotBlank() } ?: stringResource(R.string.app_name)
                        else -> track.sourceLabel
                    }
                    Text(
                        text = headerSubtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                IconButton(
                    onClick = { showMoreMenuSheet = true },
                    modifier = Modifier.testTag("full_player_more_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.cd_more),
                        tint = LunaTextPrimary,
                    )
                }
            }

            Spacer(Modifier.weight(0.6f))

            val artworkWidthFraction = if (customization.immersiveMode) 0.96f else 0.90f

            // Large centered rounded-square album art with Apple Music Canvas & Music Video synced via indicator pill
            AnimatedArtworkCanvas(
                trackId = track.id,
                trackTitle = track.title,
                trackArtist = track.artist,
                artworkUrl = artworkModel,
                palette = palette,
                canvasEnabled = customization.artworkCanvas,
                isPlaying = isActivelyPlaying,
                ambientGlow = customization.ambientGlow,
                widthFraction = artworkWidthFraction,
                playbackPositionMs = playbackState.positionMs,
                maxVideoHeight = maxVideoHeight,
                videoEnabled = videoEnabled,
                startInVideoMode = startInVideoMode,
                resolveCanvas = resolveCanvas,
                resolveVideo = { resolveVideo(track) },
                toggleTrigger = canvasToggleTrigger,
                onDisplayModeChanged = { displayMode = it },
                onToggleCanvas = {
                    onUpdateCustomization(customization.copy(artworkCanvas = !customization.artworkCanvas))
                },
                onArtworkSuccess = { state ->
                    scope.launch {
                        extractAndCachePaletteFromDrawable(artworkModel, state.result.drawable)
                    }
                },
            )

            Spacer(Modifier.weight(0.75f))

            // Clickable real-time word/letter-synced lyric preview (with intro dots `...`) above song title
            if (customization.inlineLyrics) {
                val hasActiveLyric = previewState is LyricPreviewState.SyncedLine ||
                    previewState is LyricPreviewState.IntroDots ||
                    previewState is LyricPreviewState.PlainLine
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clipToBounds()
                        .clickable(onClick = onOpenLyrics)
                        .pointerInput(Unit) {
                            var dragDistanceY = 0f
                            detectVerticalDragGestures(
                                onDragStart = { dragDistanceY = 0f },
                                onVerticalDrag = { change, dragAmount ->
                                    dragDistanceY += dragAmount
                                    if (dragDistanceY < -28f) {
                                        change.consume()
                                        onOpenLyrics()
                                    }
                                },
                            )
                        }
                        .padding(vertical = 8.dp)
                        .testTag("full_player_lyric_preview"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start,
                ) {
                    AnimatedContent(
                        targetState = previewState,
                        contentKey = { it.transitionKey },
                        transitionSpec = {
                            (fadeIn(animationSpec = tween(380, easing = FastOutSlowInEasing)) +
                                slideInVertically(
                                    animationSpec = tween(380, easing = FastOutSlowInEasing),
                                    initialOffsetY = { fullHeight -> fullHeight / 2 },
                                )) togetherWith
                                (fadeOut(animationSpec = tween(260, easing = FastOutSlowInEasing)) +
                                    slideOutVertically(
                                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                                        targetOffsetY = { fullHeight -> -fullHeight / 2 },
                                    )) using SizeTransform(clip = false)
                        },
                        modifier = Modifier.weight(1f, fill = false),
                        label = "lyric_preview",
                    ) { state ->
                        when (state) {
                            is LyricPreviewState.IntroDots -> {
                                LyricsIntroDots(
                                    isActive = true,
                                    isPlaying = isActivelyPlaying,
                                    positionMs = smoothPosMs,
                                    introEndMs = state.introEndMs,
                                    dotSize = 4.5.dp,
                                    spacing = 1.5.dp,
                                    modifier = Modifier
                                        .padding(vertical = 5.dp)
                                        .testTag("full_player_intro_dots"),
                                )
                            }

                            is LyricPreviewState.SyncedLine -> {
                                Text(
                                    text = buildKaraokeAnnotatedLine(
                                        line = state.line,
                                        nextLineTimestampMs = state.nextTimestampMs,
                                        positionMs = smoothPosMs,
                                        fontWeight = FontWeight.Bold,
                                        unsungAlpha = 0.56f,
                                    ),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        shadow = Shadow(
                                            color = Color.Black.copy(alpha = 0.32f),
                                            blurRadius = 6f,
                                        ),
                                    ),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            is LyricPreviewState.PlainLine -> {
                                Text(
                                    text = state.text,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        shadow = Shadow(
                                            color = Color.Black.copy(alpha = 0.38f),
                                            blurRadius = 8f,
                                        ),
                                    ),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            LyricPreviewState.Loading -> {
                                Text(
                                    text = "Syncing lyrics…",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = LunaTextPrimary.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            LyricPreviewState.Hint -> {
                                Text(
                                    text = stringResource(R.string.lyrics_tap_hint),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = LunaTextPrimary.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = stringResource(R.string.cd_lyrics),
                        tint = if (hasActiveLyric) Color.White.copy(alpha = 0.85f) else LunaTextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Track title, artist, and Like button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 24.sp,
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.30f),
                                blurRadius = 6f,
                            ),
                        ),
                        color = LunaTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(1.dp))
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("full_player_artist_button"),
                        horizontalArrangement = Arrangement.Start,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        artistCandidates.forEachIndexed { index, artist ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { onSelectArtist(artist) }
                                        .padding(vertical = 2.dp)
                                        .testTag("full_player_artist_item_$index"),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    Text(
                                        text = artist.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            shadow = Shadow(
                                                color = Color.Black.copy(alpha = 0.28f),
                                                blurRadius = 5f,
                                            ),
                                        ),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (index < artistCandidates.lastIndex) {
                                    Text(
                                        text = ", ",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            shadow = Shadow(
                                                color = Color.Black.copy(alpha = 0.28f),
                                                blurRadius = 5f,
                                            ),
                                        ),
                                        color = Color.White.copy(alpha = 0.72f),
                                    )
                                }
                            }
                        }
                    }
                }
                IconButton(
                    onClick = { onToggleLike(track) },
                    modifier = Modifier.testTag("full_player_like_button"),
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = stringResource(R.string.cd_like),
                        tint = if (isLiked) LunaLikeActive else LunaTextPrimary,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }

            // Optional Codec & Audio Format Info chip
            if (customization.codecInfo) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier.testTag("full_player_codec_chip"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(LunaIceCyan),
                        )
                        Text(
                            text = if (track.isVideo) "VIDEO • 1080p • 48 kHz • AAC" else "AUDIO • Opus • 160 kbps • 48 kHz / 24-bit",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                            color = LunaIceCyan,
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Signature sparkling dot timeline bar + timestamps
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
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = formatDuration(playbackState.durationMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false,
                )
            }

            Spacer(Modifier.height(18.dp))

            // Transport row: Shuffle | [ Prev  (Play/Pause)  Next ] | Repeat
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onToggleShuffle,
                    modifier = Modifier.testTag("full_player_shuffle_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = stringResource(R.string.cd_shuffle),
                        tint = if (playbackState.shuffleEnabled) LunaIceCyan else LunaTextSecondary,
                        modifier = Modifier.size(24.dp),
                    )
                }

                // Matte frosted pill dock wrapping Previous / big Play circle / Next
                val dockShape = RoundedCornerShape(48.dp)
                Box(
                    modifier = Modifier
                        .height(84.dp)
                        .clip(dockShape)
                        .background(Color(0xFF2E3038).copy(alpha = 0.47f))
                        .border(0.6.dp, Color.White.copy(alpha = 0.13f), dockShape),
                    contentAlignment = Alignment.Center,
                ) {
                    MatteGrainOverlay(
                        modifier = Modifier.matchParentSize(),
                        alpha = 0.32f,
                    )
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        IconButton(
                            onClick = onPrevious,
                            modifier = Modifier.testTag("full_player_prev_button"),
                        ) {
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
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(targetPlayButtonBg)
                                .clickable(onClick = onTogglePlayPause)
                                .testTag("full_player_play_pause_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (playbackState.isBuffering) {
                                CircularProgressIndicator(
                                    color = playButtonTint,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(28.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(if (playbackState.isPlaying) R.string.cd_pause else R.string.cd_play),
                                    tint = playButtonTint,
                                    modifier = Modifier.size(38.dp),
                                )
                            }
                        }

                        IconButton(
                            onClick = onNext,
                            modifier = Modifier.testTag("full_player_next_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = stringResource(R.string.cd_next),
                                tint = LunaTextPrimary,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onCycleRepeat,
                    modifier = Modifier.testTag("full_player_repeat_button"),
                ) {
                    val icon = if (playbackState.repeatMode == RepeatMode.ONE) {
                        Icons.Rounded.RepeatOne
                    } else {
                        Icons.Rounded.Repeat
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = stringResource(R.string.cd_repeat),
                        tint = if (playbackState.repeatMode != RepeatMode.OFF) LunaIceCyan else LunaTextSecondary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            // Bottom row: Lyrics icon (left), Canvas/Song pill indicator (center under play button), Queue icon (right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onOpenLyrics,
                    modifier = Modifier.testTag("full_player_lyrics_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChatBubbleOutline,
                        contentDescription = stringResource(R.string.cd_lyrics),
                        tint = LunaTextPrimary,
                        modifier = Modifier.size(24.dp),
                    )
                }

                val isActiveVisual = displayMode != ArtworkDisplayMode.SONG
                val pillLabel = stringResource(
                    when (displayMode) {
                        ArtworkDisplayMode.VIDEO -> R.string.canvas_pill_video
                        ArtworkDisplayMode.CANVAS -> R.string.canvas_pill_canvas
                        ArtworkDisplayMode.SONG -> R.string.canvas_pill_song
                    },
                )
                val toggleDesc = stringResource(R.string.canvas_toggle_action)
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .semantics {
                            role = Role.Button
                            contentDescription = "$pillLabel, $toggleDesc"
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { canvasToggleTrigger++ },
                        )
                        .testTag("full_player_canvas_mode_pill"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = if (isActiveVisual) 0.08f else 0.04f))
                            .border(
                                width = 0.9.dp,
                                color = Color.White.copy(alpha = if (isActiveVisual) 0.28f else 0.20f),
                                shape = RoundedCornerShape(50),
                            )
                            .padding(horizontal = 20.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(
                            targetState = pillLabel,
                            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                            label = "canvas_mode_pill_label",
                        ) { label ->
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 0.2.sp,
                                ),
                                color = LunaTextPrimary.copy(alpha = if (isActiveVisual) 0.95f else 0.80f),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onOpenQueue,
                    modifier = Modifier.testTag("full_player_queue_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = stringResource(R.string.cd_queue),
                        tint = LunaTextPrimary,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
    }

    if (showMoreMenuSheet) {
        PlayerMoreBottomSheet(
            track = track,
            artistCandidates = artistCandidates,
            playbackState = playbackState,
            downloadState = downloadState,
            isLiked = isLiked,
            selectedLyricsProvider = selectedLyricsProvider,
            onDismiss = { showMoreMenuSheet = false },
            onOpenCustomization = {
                showMoreMenuSheet = false
                showCustomizationSheet = true
            },
            onSelectLyricsProvider = onSelectLyricsProvider,
            onCycleSleepTimer = onCycleSleepTimer,
            onCycleSpeed = onCycleSpeed,
            onToggleLike = onToggleLike,
            onDownloadOrRemove = onDownloadOrRemove,
            onAddToPlaylist = onAddToPlaylist,
            onStartRadio = onStartRadio,
            onViewArtist = onViewArtist,
            onSelectArtist = onSelectArtist,
            onMarkAsAi = onMarkAsAi,
            onViewAlbum = onViewAlbum,
            onSkipNext = onNext,
        )
    }

    if (showCustomizationSheet) {
        PlayerCustomizationBottomSheet(
            customization = customization,
            onUpdateCustomization = onUpdateCustomization,
            onDismiss = { showCustomizationSheet = false },
        )
    }
}
