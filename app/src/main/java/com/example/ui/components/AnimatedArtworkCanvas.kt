package com.example.ui.components

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.os.SystemClock
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.ArtworkDisplayMode
import com.example.data.model.ResolvedStream
import com.example.data.model.TrackCanvasResult
import com.example.ui.theme.LunaIceCyan
import com.example.ui.theme.LunaSurfaceElevated
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

private enum class ArtworkVisualSource {
    OFF,
    APPLE_MUSIC,
    MUSIC_VIDEO,
}

private data class ActiveStreamSpec(
    val url: String,
    val isHls: Boolean,
    val isMusicVideo: Boolean,
    val userAgent: String,
    val headers: Map<String, String>,
)

/**
 * Remote & Offline Live Apple Music Canvas + Synced Music Video player inside the Full Player cover frame.
 *
 * - Automatically switches to Apple Music Motion Artwork Canvas whenever available
 *   (unless `startInVideoMode` is active).
 * - Always selects the highest supported Canvas quality via [DefaultTrackSelector].
 * - Pre-resolves the Music Video URL (never downloaded offline) so switching to Video starts promptly
 *   at the requested [maxVideoHeight] and seeks accurately to the active song position.
 * - Keeps the artwork frame completely clean with zero loading spinners, overlay messages, or artwork
 *   click switching; version changes are controlled solely via [toggleTrigger] from the pill indicator.
 */
@OptIn(UnstableApi::class)
@Composable
fun AnimatedArtworkCanvas(
    trackId: String,
    trackTitle: String,
    trackArtist: String,
    artworkUrl: String,
    palette: ArtworkPalette,
    canvasEnabled: Boolean,
    isPlaying: Boolean,
    ambientGlow: Boolean,
    widthFraction: Float,
    playbackPositionMs: Long = 0L,
    maxVideoHeight: Int = 720,
    videoEnabled: Boolean = false,
    startInVideoMode: Boolean = false,
    resolveCanvas: suspend (trackKey: String, title: String, artist: String) -> TrackCanvasResult,
    resolveVideo: suspend () -> ResolvedStream? = { null },
    onToggleCanvas: () -> Unit,
    onArtworkSuccess: (AsyncImagePainter.State.Success) -> Unit,
    toggleTrigger: Int = 0,
    onDisplayModeChanged: (ArtworkDisplayMode) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val hasArtwork = artworkUrl.isNotBlank()
    val cornerShape = RoundedCornerShape(22.dp)

    val lookupKey = remember(trackId, trackTitle, trackArtist) {
        trackId.ifBlank { "${trackTitle}_${trackArtist}" }
    }

    var canvasResult by remember(lookupKey) { mutableStateOf<TrackCanvasResult?>(null) }
    var appleMusicFailed by remember(lookupKey) { mutableStateOf(false) }
    var videoStream by remember(lookupKey, maxVideoHeight) { mutableStateOf<ResolvedStream?>(null) }
    var isLoadingVideo by remember(lookupKey, maxVideoHeight) { mutableStateOf(false) }
    var videoLoadFailed by remember(lookupKey, maxVideoHeight) { mutableStateOf(false) }
    var selectedSource by remember(lookupKey) { mutableStateOf(ArtworkVisualSource.OFF) }
    var userManuallyTurnedOff by remember(lookupKey) { mutableStateOf(false) }
    var isVideoFrameReady by remember(lookupKey) { mutableStateOf(false) }
    var isAppForeground by remember { mutableStateOf(true) }

    val latestLookupKey by rememberUpdatedState(lookupKey)
    val latestMaxVideoHeight by rememberUpdatedState(maxVideoHeight)
    val latestSelectedSource by rememberUpdatedState(selectedSource)
    val latestCanvasResult by rememberUpdatedState(canvasResult)
    val latestCanvasEnabled by rememberUpdatedState(canvasEnabled)
    val latestAppleFailed by rememberUpdatedState(appleMusicFailed)
    val latestVideoEnabled by rememberUpdatedState(videoEnabled)
    val latestVideoLoadFailed by rememberUpdatedState(videoLoadFailed)
    val latestPlaybackPositionMs by rememberUpdatedState(playbackPositionMs)

    val albumArtDesc = stringResource(R.string.cd_album_art)

    fun firstAvailableCanvas(result: TrackCanvasResult?): ArtworkVisualSource? {
        if (result == null) return null
        if (result.appleMusic != null && !latestAppleFailed) return ArtworkVisualSource.APPLE_MUSIC
        return null
    }

    fun loadMusicVideoOnDemand(fallbackToCanvasOnFail: Boolean) {
        if (!videoEnabled || isLoadingVideo) return
        val existing = videoStream
        if (existing != null) {
            selectedSource = ArtworkVisualSource.MUSIC_VIDEO
            return
        }
        isLoadingVideo = true
        val targetKey = lookupKey
        val targetHeight = maxVideoHeight
        coroutineScope.launch {
            val resolved = runCatching { resolveVideo() }.getOrNull()
            if (targetKey != latestLookupKey || targetHeight != latestMaxVideoHeight) return@launch
            isLoadingVideo = false
            if (resolved != null && resolved.url.isNotBlank()) {
                videoLoadFailed = false
                videoStream = resolved
                selectedSource = ArtworkVisualSource.MUSIC_VIDEO
            } else {
                videoLoadFailed = true
                if (fallbackToCanvasOnFail && latestCanvasEnabled) {
                    selectedSource = firstAvailableCanvas(latestCanvasResult) ?: ArtworkVisualSource.OFF
                } else if (latestSelectedSource == ArtworkVisualSource.MUSIC_VIDEO) {
                    selectedSource = ArtworkVisualSource.OFF
                }
            }
        }
    }

    // Fetch Apple Music Canvas (offline file if downloaded, else remote) & auto-switch whenever available
    LaunchedEffect(lookupKey, trackTitle, trackArtist, canvasEnabled, videoEnabled, startInVideoMode) {
        if (lookupKey.isBlank() || trackTitle.isBlank()) {
            canvasResult = null
            selectedSource = ArtworkVisualSource.OFF
            return@LaunchedEffect
        }

        if (videoEnabled && startInVideoMode && selectedSource == ArtworkVisualSource.OFF && !videoLoadFailed && !userManuallyTurnedOff) {
            selectedSource = ArtworkVisualSource.MUSIC_VIDEO
            loadMusicVideoOnDemand(fallbackToCanvasOnFail = true)
        }

        val fetched = resolveCanvas(lookupKey, trackTitle, trackArtist)
        canvasResult = fetched

        // Respect manual off or active music video
        if (userManuallyTurnedOff || selectedSource == ArtworkVisualSource.MUSIC_VIDEO) {
            return@LaunchedEffect
        }

        if (canvasEnabled) {
            selectedSource = firstAvailableCanvas(fetched) ?: ArtworkVisualSource.OFF
        } else {
            selectedSource = ArtworkVisualSource.OFF
        }
    }

    // Pre-resolve Music Video stream URL silently in RAM once track playback settles so toggling to Video has zero lookup delay
    LaunchedEffect(lookupKey, maxVideoHeight, videoEnabled, isPlaying) {
        if (!videoEnabled || !isPlaying || videoStream != null || videoLoadFailed || isLoadingVideo) {
            return@LaunchedEffect
        }
        delay(750L)
        if (lookupKey == latestLookupKey &&
            maxVideoHeight == latestMaxVideoHeight &&
            videoStream == null &&
            !videoLoadFailed &&
            !isLoadingVideo
        ) {
            val resolved = runCatching { resolveVideo() }.getOrNull()
            if (lookupKey == latestLookupKey && maxVideoHeight == latestMaxVideoHeight) {
                if (resolved != null && resolved.url.isNotBlank()) {
                    videoLoadFailed = false
                    videoStream = resolved
                }
            }
        }
    }

    // If user changes Video Quality while Video mode is active, immediately resolve at the new height
    LaunchedEffect(maxVideoHeight) {
        if (selectedSource == ArtworkVisualSource.MUSIC_VIDEO && videoEnabled && videoStream == null) {
            loadMusicVideoOnDemand(fallbackToCanvasOnFail = false)
        }
    }

    // Keep local source aligned if global canvas/video toggles change in Settings
    LaunchedEffect(canvasEnabled, videoEnabled) {
        if (!canvasEnabled && selectedSource == ArtworkVisualSource.APPLE_MUSIC) {
            selectedSource = ArtworkVisualSource.OFF
        }
        if (!videoEnabled && selectedSource == ArtworkVisualSource.MUSIC_VIDEO) {
            selectedSource = if (canvasEnabled) {
                firstAvailableCanvas(canvasResult) ?: ArtworkVisualSource.OFF
            } else {
                ArtworkVisualSource.OFF
            }
        }
    }

    val activeStream: ActiveStreamSpec? = when (selectedSource) {
        ArtworkVisualSource.APPLE_MUSIC -> if (!appleMusicFailed) {
            canvasResult?.appleMusic?.let { media ->
                ActiveStreamSpec(
                    url = media.videoUrl,
                    isHls = media.isHls,
                    isMusicVideo = false,
                    userAgent = APPLE_MUSIC_UA,
                    headers = APPLE_MUSIC_HEADERS,
                )
            }
        } else null
        ArtworkVisualSource.MUSIC_VIDEO -> videoStream?.let { stream ->
            ActiveStreamSpec(
                url = stream.url,
                isHls = stream.isHls || stream.url.contains(".m3u8", ignoreCase = true),
                isMusicVideo = true,
                userAgent = stream.userAgent.ifBlank { DEFAULT_WEB_UA },
                headers = stream.requestHeaders,
            )
        }
        ArtworkVisualSource.OFF -> null
    }

    val requestConfigRef = remember {
        AtomicReference(DEFAULT_WEB_UA to emptyMap<String, String>())
    }
    val trackSelector = remember(context) {
        DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setForceHighestSupportedBitrate(true)
                .build()
        }
    }
    val exoPlayer = remember(context, trackSelector) {
        val dynamicHttpFactory = DataSource.Factory {
            val (ua, headers) = requestConfigRef.get()
            DefaultHttpDataSource.Factory()
                .setUserAgent(ua)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(8_000)
                .setReadTimeoutMs(12_000)
                .setDefaultRequestProperties(headers)
                .createDataSource()
        }
        val combinedDataSourceFactory = DefaultDataSource.Factory(context, dynamicHttpFactory)
        val fastLoadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 15_000,
                /* maxBufferMs = */ 45_000,
                /* bufferForPlaybackMs = */ 800,
                /* bufferForPlaybackAfterRebufferMs = */ 1_500,
            )
            .build()
        ExoPlayer.Builder(context)
            .setTrackSelector(trackSelector)
            .setLoadControl(fastLoadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(combinedDataSourceFactory))
            .build()
            .apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
                playWhenReady = false
            }
    }

    var videoWidth by remember { mutableIntStateOf(0) }
    var videoHeight by remember { mutableIntStateOf(0) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    var hasInitialSynced by remember(lookupKey, activeStream?.url) { mutableStateOf(false) }
    var lastSyncWallMs by remember(lookupKey, activeStream?.url) { mutableLongStateOf(0L) }

    DisposableEffect(exoPlayer, lifecycleOwner) {
        fun syncVideoOnInitialReady() {
            if (hasInitialSynced || latestSelectedSource != ArtworkVisualSource.MUSIC_VIDEO) return
            val targetMs = latestPlaybackPositionMs
            if (targetMs < 0L) return
            val dur = exoPlayer.duration
            val clampedTarget = if (dur > 0L) targetMs.coerceIn(0L, dur) else targetMs
            if (abs(exoPlayer.currentPosition - clampedTarget) > 750L) {
                exoPlayer.seekTo(clampedTarget)
            }
            hasInitialSynced = true
            lastSyncWallMs = SystemClock.elapsedRealtime()
        }

        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    syncVideoOnInitialReady()
                }
            }

            override fun onRenderedFirstFrame() {
                if (latestSelectedSource == ArtworkVisualSource.MUSIC_VIDEO) {
                    syncVideoOnInitialReady()
                }
                isVideoFrameReady = true
            }

            override fun onVideoSizeChanged(size: VideoSize) {
                videoWidth = size.width
                videoHeight = size.height
                textureViewRef?.let { tv ->
                    applyCenterCropMatrix(tv, size.width, size.height)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isVideoFrameReady = false
                when (latestSelectedSource) {
                    ArtworkVisualSource.APPLE_MUSIC -> {
                        appleMusicFailed = true
                        selectedSource = ArtworkVisualSource.OFF
                    }
                    ArtworkVisualSource.MUSIC_VIDEO -> {
                        videoLoadFailed = true
                        selectedSource = if (latestCanvasEnabled) {
                            firstAvailableCanvas(latestCanvasResult) ?: ArtworkVisualSource.OFF
                        } else {
                            ArtworkVisualSource.OFF
                        }
                    }
                    ArtworkVisualSource.OFF -> Unit
                }
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isAppForeground = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isAppForeground = false
                else -> Unit
            }
        }
        exoPlayer.addListener(listener)
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.removeListener(listener)
            textureViewRef?.let { exoPlayer.clearVideoTextureView(it) }
            exoPlayer.release()
        }
    }

    // Load active Canvas / Music Video stream & apply highest quality for Canvas or selected quality cap for Video
    LaunchedEffect(activeStream?.url, activeStream?.isMusicVideo, maxVideoHeight) {
        isVideoFrameReady = false
        val spec = activeStream
        if (spec == null) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            return@LaunchedEffect
        }
        trackSelector.parameters = trackSelector.buildUponParameters()
            .setForceHighestSupportedBitrate(true)
            .apply {
                if (spec.isMusicVideo) {
                    setMaxVideoSize(Int.MAX_VALUE, maxVideoHeight)
                } else {
                    setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
                }
            }
            .build()
        exoPlayer.setSeekParameters(if (spec.isMusicVideo) SeekParameters.CLOSEST_SYNC else SeekParameters.DEFAULT)
        requestConfigRef.set(spec.userAgent to spec.headers)
        exoPlayer.repeatMode = if (spec.isMusicVideo) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
        val itemBuilder = MediaItem.Builder().setUri(spec.url)
        if (spec.isHls) {
            itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        exoPlayer.setMediaItem(itemBuilder.build())
        val initialTarget = latestPlaybackPositionMs
        if (spec.isMusicVideo && initialTarget > 300L) {
            exoPlayer.seekTo(initialTarget)
        }
        lastSyncWallMs = SystemClock.elapsedRealtime()
        exoPlayer.prepare()
        exoPlayer.playWhenReady = isPlaying && isAppForeground
    }

    // Keep ExoPlayer play/pause state in sync with audio playback and app foreground state
    LaunchedEffect(isPlaying, isAppForeground, activeStream != null) {
        exoPlayer.playWhenReady = activeStream != null && isPlaying && isAppForeground
    }

    // Keep music video synced without thrashing seeks: jump on user scrubs, ignore normal minor jitter
    LaunchedEffect(selectedSource, activeStream?.url, isVideoFrameReady, isPlaying, isAppForeground) {
        if (selectedSource != ArtworkVisualSource.MUSIC_VIDEO ||
            activeStream?.isMusicVideo != true ||
            !isVideoFrameReady ||
            !isPlaying ||
            !isAppForeground
        ) {
            return@LaunchedEffect
        }
        var prevSampleAudioMs = latestPlaybackPositionMs
        var prevSampleWallMs = SystemClock.elapsedRealtime()
        while (isActive) {
            delay(350L)
            if (exoPlayer.playbackState != Player.STATE_READY || !exoPlayer.isPlaying) {
                prevSampleAudioMs = latestPlaybackPositionMs
                prevSampleWallMs = SystemClock.elapsedRealtime()
                continue
            }
            val nowWall = SystemClock.elapsedRealtime()
            val audioPos = latestPlaybackPositionMs
            if (audioPos < 0L) continue
            val elapsedWall = (nowWall - prevSampleWallMs).coerceAtLeast(0L)
            val deltaAudio = audioPos - prevSampleAudioMs
            val isExplicitSeek = deltaAudio < -750L || deltaAudio > (elapsedWall + 1_600L)

            val dur = exoPlayer.duration
            val clampedTarget = if (dur > 0L) audioPos.coerceIn(0L, dur) else audioPos
            val videoPos = exoPlayer.currentPosition
            val drift = abs(videoPos - clampedTarget)
            val sinceLastSync = nowWall - lastSyncWallMs

            if (isExplicitSeek && drift > 500L && sinceLastSync >= 500L) {
                exoPlayer.seekTo(clampedTarget)
                lastSyncWallMs = nowWall
            } else if (!isExplicitSeek && drift > 2_800L && sinceLastSync >= 6_000L && !exoPlayer.isLoading) {
                exoPlayer.seekTo(clampedTarget)
                lastSyncWallMs = nowWall
            }

            prevSampleAudioMs = audioPos
            prevSampleWallMs = nowWall
        }
    }

    val isVisualShowing = activeStream != null && isVideoFrameReady
    val currentDisplayMode = when (selectedSource) {
        ArtworkVisualSource.MUSIC_VIDEO -> ArtworkDisplayMode.VIDEO
        ArtworkVisualSource.APPLE_MUSIC -> ArtworkDisplayMode.CANVAS
        ArtworkVisualSource.OFF -> ArtworkDisplayMode.SONG
    }

    LaunchedEffect(currentDisplayMode) {
        onDisplayModeChanged(currentDisplayMode)
    }

    val videoAlpha by animateFloatAsState(
        targetValue = if (isVisualShowing) 1f else 0f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "canvas_video_alpha",
    )

    val outerHaloBrush = remember(palette.accent, palette.secondary) {
        Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to palette.accent.copy(alpha = 0.42f),
                0.56f to palette.secondary.copy(alpha = 0.18f),
                1.0f to Color.Transparent,
            ),
        )
    }
    val rimBorderBrush = remember(palette.accent) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = 0.24f),
                0.45f to palette.accent.copy(alpha = 0.16f),
                1.0f to Color.White.copy(alpha = 0.12f),
            ),
        )
    }

    val glowBaseElevation = if (ambientGlow) 36.dp else 16.dp
    val glowSpot = if (ambientGlow) palette.accent else palette.top.copy(alpha = 0.4f)
    val glowAmbient = if (ambientGlow) palette.top else Color.Black

    fun buildCycleOrder(): List<ArtworkVisualSource> = buildList {
        if (canvasResult?.appleMusic != null && !appleMusicFailed) {
            add(ArtworkVisualSource.APPLE_MUSIC)
        }
        add(ArtworkVisualSource.OFF)
        if (latestVideoEnabled && !latestVideoLoadFailed) {
            add(ArtworkVisualSource.MUSIC_VIDEO)
        }
    }

    fun handleIndicatorSwitch() {
        val cycle = buildCycleOrder()
        if (cycle.size <= 1) return

        val currentIdx = cycle.indexOf(selectedSource)
        val nextSource = if (currentIdx >= 0) {
            cycle[(currentIdx + 1) % cycle.size]
        } else {
            cycle.first()
        }

        userManuallyTurnedOff = (nextSource == ArtworkVisualSource.OFF)
        selectedSource = nextSource
        when (nextSource) {
            ArtworkVisualSource.APPLE_MUSIC -> {
                if (!canvasEnabled) onToggleCanvas()
            }
            ArtworkVisualSource.MUSIC_VIDEO -> {
                loadMusicVideoOnDemand(fallbackToCanvasOnFail = false)
            }
            ArtworkVisualSource.OFF -> Unit
        }
    }

    // Version switches strictly when triggered by the indicator pill below the Play button
    LaunchedEffect(toggleTrigger) {
        if (toggleTrigger > 0) {
            handleIndicatorSwitch()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth(widthFraction)
            .aspectRatio(1f)
            .drawBehind {
                if (ambientGlow && activeStream != null && videoAlpha > 0.01f) {
                    val expand = size.minDimension * 0.11f
                    drawRect(
                        brush = outerHaloBrush,
                        topLeft = Offset(-expand, -expand),
                        size = size.copy(
                            width = size.width + expand * 2f,
                            height = size.height + expand * 2f,
                        ),
                        alpha = 0.60f * videoAlpha,
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .shadow(
                    elevation = glowBaseElevation,
                    shape = cornerShape,
                    ambientColor = glowAmbient,
                    spotColor = glowSpot,
                )
                .clip(cornerShape)
                .background(LunaSurfaceElevated)
                .testTag("full_player_artwork_canvas"),
            contentAlignment = Alignment.Center,
        ) {
            if (hasArtwork) {
                val artworkRequest = remember(context, artworkUrl) {
                    ImageRequest.Builder(context)
                        .data(artworkUrl)
                        .allowHardware(false)
                        .crossfade(false)
                        .build()
                }

                // Crisp static album cover (shown immediately & whenever Canvas/Video is off or buffering)
                AsyncImage(
                    model = artworkRequest,
                    contentDescription = albumArtDesc,
                    contentScale = ContentScale.Crop,
                    onSuccess = onArtworkSuccess,
                    modifier = Modifier.fillMaxSize(),
                )

                // Shared TextureView rendering offline/streaming Apple Music Canvas or synced Music Video
                if (activeStream != null) {
                    AndroidView(
                        factory = { ctx ->
                            TextureView(ctx).apply {
                                isOpaque = false
                                exoPlayer.setVideoTextureView(this)
                                textureViewRef = this
                                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                                        exoPlayer.setVideoTextureView(this@apply)
                                        applyCenterCropMatrix(this@apply, videoWidth, videoHeight)
                                    }

                                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                                        applyCenterCropMatrix(this@apply, videoWidth, videoHeight)
                                    }

                                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                        exoPlayer.clearVideoTextureView(this@apply)
                                        if (textureViewRef === this@apply) {
                                            textureViewRef = null
                                        }
                                        return true
                                    }

                                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                                }
                            }
                        },
                        update = { tv ->
                            applyCenterCropMatrix(tv, videoWidth, videoHeight)
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = videoAlpha },
                    )
                }

                // Subtle hairline rim highlight while a Canvas or Video is live
                if (videoAlpha > 0.05f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = videoAlpha }
                            .border(
                                width = 0.6.dp,
                                brush = rimBorderBrush,
                                shape = cornerShape,
                            ),
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = LunaIceCyan,
                    modifier = Modifier.size(64.dp),
                )
            }
        }
    }
}

private const val DEFAULT_WEB_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
private const val APPLE_MUSIC_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
private val APPLE_MUSIC_HEADERS = mapOf(
    "Origin" to "https://music.apple.com",
    "Referer" to "https://music.apple.com/",
)

private fun applyCenterCropMatrix(textureView: TextureView, videoWidth: Int, videoHeight: Int) {
    val viewW = textureView.width
    val viewH = textureView.height
    if (viewW <= 0 || viewH <= 0 || videoWidth <= 0 || videoHeight <= 0) return

    val dimKey = "${viewW}x${viewH}_${videoWidth}x${videoHeight}"
    if (textureView.tag == dimKey) return
    textureView.tag = dimKey

    val wf = viewW.toFloat()
    val hf = viewH.toFloat()
    val videoAspect = videoWidth.toFloat() / videoHeight.toFloat()
    val viewAspect = wf / hf
    val scaleX: Float
    val scaleY: Float
    if (videoAspect > viewAspect) {
        scaleX = videoAspect / viewAspect
        scaleY = 1f
    } else {
        scaleX = 1f
        scaleY = viewAspect / videoAspect
    }
    val matrix = Matrix()
    matrix.setScale(scaleX, scaleY, wf / 2f, hf / 2f)
    textureView.setTransform(matrix)
}
