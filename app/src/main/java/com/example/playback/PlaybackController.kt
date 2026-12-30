package com.example.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.HttpDataSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.model.RepeatMode
import com.example.data.model.Track
import com.example.data.network.InnerTubeClient
import com.example.data.repository.MusicRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

data class PlaybackUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerMinutesLeft: Int? = null,
    val errorMessage: String? = null,
)

class PlaybackController(
    private val context: Context,
    private val repository: MusicRepository,
    private val isOfflineProvider: () -> Boolean = { false },
    private val blockedTrackIdsProvider: () -> Set<String> = { emptySet() },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaController: MediaController? = null
    private var isConnecting = false
    private var positionJob: Job? = null
    private var loadJob: Job? = null
    private var expandQueueJob: Job? = null
    private var autoContinueJob: Job? = null
    private var prefetchJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var fadeJob: Job? = null
    private var sponsorBlockJob: Job? = null
    private val sponsorBlockCache = mutableMapOf<String, List<Pair<Long, Long>>>()
    private val skippedSegmentsForTrack = mutableSetOf<Long>()
    private var lastSponsorTrackId: String? = null
    private var lastRecordedTrackId: String? = null
    private var activeListeningTrack: Track? = null
    private var activeListeningLastTickMs: Long = 0L
    private var pendingListenedMs: Long = 0L
    private var lastHandledEndedTrackKey: String? = null
    private var hasRestored = false
    private val failedSourcesForTrack = mutableSetOf<String>()
    private var lastResolvedSource: String? = null
    private var lastTrackIdForRetries: String? = null
    private var lastExpandedSeedTrackId: String? = null
    private var queueGeneration: Int = 0
    private var consecutiveAutoSkipFailures: Int = 0
    private var transientRetryCount: Int = 0
    private val transitionWakeLock: PowerManager.WakeLock? by lazy {
        runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "luna:track_transition")?.apply {
                setReferenceCounted(false)
            }
        }.getOrNull()
    }

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private var onTrackStartedCallback: ((Track) -> Unit)? = null

    init {
        PlaybackTransportBridge.onSkipNext = { scope.launch { skipNext() } }
        PlaybackTransportBridge.onSkipPrevious = { scope.launch { skipPrevious() } }
    }

    fun setOnTrackStartedListener(listener: (Track) -> Unit) {
        onTrackStartedCallback = listener
    }

    fun restoreLastPlayback() {
        if (hasRestored) return
        hasRestored = true
        scope.launch {
            if (_state.value.currentTrack != null) return@launch
            val saved = repository.getLastPlaybackState() ?: return@launch
            if (saved.track.id in blockedTrackIdsProvider()) return@launch
            if (_state.value.currentTrack != null) return@launch
            _state.update {
                it.copy(
                    currentTrack = saved.track,
                    queue = listOf(saved.track),
                    currentIndex = 0,
                    isPlaying = false,
                    isBuffering = false,
                    positionMs = saved.positionMs,
                    durationMs = saved.durationMs,
                )
            }
            onTrackStartedCallback?.invoke(saved.track)
        }
    }

    private fun sampleListeningDelta(nowElapsedMs: Long = SystemClock.elapsedRealtime()) {
        if (activeListeningTrack == null) return
        val prev = activeListeningLastTickMs
        if (prev > 0L) {
            val delta = (nowElapsedMs - prev).coerceIn(0L, 2_000L)
            pendingListenedMs += delta
        }
        activeListeningLastTickMs = nowElapsedMs
    }

    private fun flushListeningProgress(
        keepTicking: Boolean,
        knownDurationMs: Long = 0L,
    ) {
        val controller = mediaController
        val track = activeListeningTrack
        if (track != null && activeListeningLastTickMs > 0L) {
            sampleListeningDelta()
        }
        val deltaToSave = pendingListenedMs
        pendingListenedMs = 0L
        if (!keepTicking) {
            activeListeningLastTickMs = 0L
        }
        if (track == null) return
        val dur = knownDurationMs.takeIf { it > 0L }
            ?: controller?.takeIf { it.currentMediaItem?.mediaId == track.id }?.duration?.takeIf { it > 0L }
            ?: _state.value.takeIf { it.currentTrack?.id == track.id }?.durationMs?.takeIf { it > 0L }
            ?: 0L
        if (deltaToSave > 0L || dur > 0L) {
            scope.launch {
                repository.addListenedDuration(
                    track = track,
                    deltaMs = deltaToSave,
                    knownDurationMs = dur,
                )
            }
        }
    }

    fun persistCurrentState() {
        val isPlayingNow = mediaController?.isPlaying == true && isControllerBoundToCurrentTrack(mediaController)
        flushListeningProgress(keepTicking = isPlayingNow)
        val s = _state.value
        val track = s.currentTrack ?: return
        val pos = mediaController?.currentPosition?.takeIf { it > 0L } ?: s.positionMs
        val dur = mediaController?.duration?.takeIf { it > 0L } ?: s.durationMs
        scope.launch {
            repository.saveLastPlaybackState(track, pos, dur)
        }
    }

    private fun beginTransition() {
        PlaybackTransportBridge.isTransitioning = true
        runCatching {
            val wl = transitionWakeLock ?: return@runCatching
            if (!wl.isHeld) {
                wl.acquire(TRANSITION_WAKELOCK_TIMEOUT_MS)
            }
        }
    }

    private fun endTransition() {
        PlaybackTransportBridge.isTransitioning = false
        runCatching {
            val wl = transitionWakeLock ?: return@runCatching
            if (wl.isHeld) {
                wl.release()
            }
        }
    }

    private val controllerListener = object : MediaController.Listener {
        override fun onDisconnected(controller: MediaController) {
            controller.removeListener(playerListener)
            if (mediaController === controller) {
                mediaController = null
            }
            isConnecting = false
            if (PlaybackTransportBridge.isTransitioning || _state.value.isPlaying) {
                connect()
            }
        }
    }

    fun connect() {
        if (mediaController != null || isConnecting) return
        isConnecting = true
        val sessionToken = SessionToken(context, ComponentName(context, LunaPlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken)
            .setListener(controllerListener)
            .buildAsync()
        future.addListener(
            {
                isConnecting = false
                runCatching {
                    val controller = future.get()
                    mediaController = controller
                    controller.addListener(playerListener)
                    syncStateFromPlayer(controller)
                    startPositionTicker()
                }.onFailure {
                    mediaController = null
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    private fun isControllerBoundToCurrentTrack(controller: MediaController?): Boolean {
        val targetId = _state.value.currentTrack?.id ?: return false
        return controller?.currentMediaItem?.mediaId == targetId
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val controller = mediaController
            if (!isControllerBoundToCurrentTrack(controller)) {
                return
            }
            val stillBuffering = controller?.playbackState == Player.STATE_BUFFERING
            val dur = controller?.duration?.takeIf { it > 0L } ?: _state.value.durationMs
            _state.update {
                it.copy(
                    isPlaying = isPlaying,
                    isBuffering = if (isPlaying) false else stillBuffering,
                    durationMs = dur.takeIf { d -> d > 0L } ?: it.durationMs,
                )
            }
            if (isPlaying) {
                consecutiveAutoSkipFailures = 0
                transientRetryCount = 0
                endTransition()
                val track = _state.value.currentTrack
                if (track != null) {
                    if (activeListeningTrack != null && activeListeningTrack?.id != track.id) {
                        flushListeningProgress(keepTicking = false)
                    }
                    activeListeningTrack = if (dur > 0L && track.durationMs <= 0L) track.copy(durationMs = dur) else track
                    activeListeningLastTickMs = SystemClock.elapsedRealtime()
                    if (lastRecordedTrackId != track.id) {
                        lastRecordedTrackId = track.id
                        scope.launch {
                            repository.recordPlayback(track, knownDurationMs = dur)
                        }
                    }
                }
            } else {
                flushListeningProgress(keepTicking = false, knownDurationMs = dur)
            }
            persistCurrentState()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val controller = mediaController
            if (!isControllerBoundToCurrentTrack(controller)) {
                return
            }
            val buffering = playbackState == Player.STATE_BUFFERING
            val playingNow = controller?.isPlaying == true
            val dur = controller?.duration?.takeIf { it > 0L } ?: _state.value.durationMs
            _state.update {
                it.copy(
                    isBuffering = buffering,
                    isPlaying = playingNow,
                    durationMs = dur,
                )
            }
            val active = activeListeningTrack
            val current = _state.value.currentTrack
            if (playbackState == Player.STATE_READY && dur > 0L && active != null && active.id == current?.id && active.durationMs != dur) {
                activeListeningTrack = active.copy(durationMs = dur)
                flushListeningProgress(keepTicking = playingNow, knownDurationMs = dur)
            }
            if (playbackState == Player.STATE_ENDED) {
                flushListeningProgress(keepTicking = false, knownDurationMs = dur)
                handleTrackEnded()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (!isControllerBoundToCurrentTrack(mediaController)) {
                return
            }
            flushListeningProgress(keepTicking = false)
            val httpCode = extractHttpStatusCode(error)
            val currentTrack = _state.value.currentTrack
            val isBadHttp = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS || httpCode != null
            val isTransientIo = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED
            val failedSource = lastResolvedSource

            // Automatically retry with the next stream source on HTTP 4xx/5xx or transient IO errors
            if (currentTrack != null && failedSource != "Local" &&
                ((isBadHttp && failedSource != null && failedSourcesForTrack.size < 8 && failedSourcesForTrack.add(failedSource)) ||
                    (isTransientIo && transientRetryCount < 3))
            ) {
                if (isTransientIo) {
                    transientRetryCount++
                    if (failedSource != null && failedSourcesForTrack.size < 8) {
                        failedSourcesForTrack.add(failedSource)
                    }
                }
                val resumePos = mediaController?.currentPosition?.takeIf { it > 0L } ?: _state.value.positionMs
                playTrackInternal(
                    track = currentTrack,
                    newQueue = _state.value.queue,
                    startPositionMs = resumePos,
                    isRetry = true,
                )
                return
            }

            // If there are more tracks in queue and we are online, auto-advance when enabled
            if (PlayerAudioRuntimeBridge.currentSettings.autoSkipOnError &&
                !isOfflineProvider() && _state.value.queue.size > 1 &&
                consecutiveAutoSkipFailures < MAX_AUTO_SKIP_FAILURES
            ) {
                consecutiveAutoSkipFailures++
                beginTransition()
                scope.launch {
                    delay(350L)
                    skipNext(isAutoAdvance = true)
                }
                return
            }

            endTransition()
            val reason = when {
                httpCode != null && failedSource != null -> "HTTP $httpCode from $failedSource"
                httpCode != null -> "HTTP $httpCode"
                failedSource != null -> "${error.errorCodeName.replace('_', ' ').lowercase()} ($failedSource)"
                else -> error.errorCodeName.replace('_', ' ').lowercase()
            }
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "Playback failed: $reason. Try another song or add a Piped/Invidious URL in Profile.",
                )
            }
        }
    }

    private fun extractHttpStatusCode(error: Throwable?): Int? {
        var cur: Throwable? = error
        var depth = 0
        while (cur != null && depth < 10) {
            if (cur is HttpDataSource.InvalidResponseCodeException) {
                return cur.responseCode
            }
            cur = cur.cause
            depth++
        }
        return null
    }

    private fun startPositionTicker() {
        positionJob?.cancel()
        positionJob = scope.launch {
            var tickCount = 0
            while (isActive) {
                val controller = mediaController
                if (controller != null && isControllerBoundToCurrentTrack(controller)) {
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    val dur = controller.duration.takeIf { it > 0L } ?: _state.value.durationMs
                    val playingNow = controller.isPlaying
                    val bufferingNow = controller.playbackState == Player.STATE_BUFFERING
                    if (playingNow || bufferingNow) {
                        _state.update {
                            it.copy(
                                positionMs = pos,
                                durationMs = dur,
                            )
                        }
                        if (playingNow) {
                            val currentTrack = _state.value.currentTrack
                            val currentId = currentTrack?.id
                            if (currentTrack != null) {
                                if (activeListeningTrack?.id != currentTrack.id) {
                                    flushListeningProgress(keepTicking = false)
                                    activeListeningTrack = if (dur > 0L && currentTrack.durationMs <= 0L) {
                                        currentTrack.copy(durationMs = dur)
                                    } else {
                                        currentTrack
                                    }
                                    activeListeningLastTickMs = SystemClock.elapsedRealtime()
                                } else {
                                    sampleListeningDelta()
                                }
                            }
                            if (PlayerAudioRuntimeBridge.currentSettings.useSponsorBlock && currentId != null) {
                                val segments = sponsorBlockCache[currentId]
                                if (!segments.isNullOrEmpty()) {
                                    val hit = segments.firstOrNull { (start, end) ->
                                        pos >= start && pos < end - 500L && start !in skippedSegmentsForTrack
                                    }
                                    if (hit != null) {
                                        skippedSegmentsForTrack.add(hit.first)
                                        controller.seekTo(hit.second)
                                    }
                                }
                            }
                            tickCount++
                            if (tickCount >= 25) { // ~3 seconds
                                tickCount = 0
                                persistCurrentState()
                            }
                        }
                    }
                }
                delay(120L)
            }
        }
    }

    private fun syncStateFromPlayer(controller: MediaController) {
        if (!isControllerBoundToCurrentTrack(controller)) return
        _state.update {
            it.copy(
                isPlaying = controller.isPlaying,
                isBuffering = controller.playbackState == Player.STATE_BUFFERING,
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                durationMs = controller.duration.takeIf { d -> d > 0L } ?: it.durationMs,
            )
        }
    }

    fun playTrack(track: Track, newQueue: List<Track>? = null, startPositionMs: Long = 0L) {
        playTrackInternal(track, newQueue, startPositionMs, isRetry = false)
    }

    /**
     * Starts playback seeded strictly from the selected track and builds a tailored
     * radio queue around it, instead of using surrounding search results.
     */
    fun playWithSongQueue(track: Track, startPositionMs: Long = 0L) {
        playTrackInternal(
            track = track,
            newQueue = listOf(track),
            startPositionMs = startPositionMs,
            isRetry = false,
            forceNewQueue = true,
        )
    }

    private fun normalizeTrack(track: Track): Track {
        val cleanThumb = InnerTubeClient.resolveRemoteArtworkUrl(track.id, track.thumbnailUrl)
        return if (cleanThumb == track.thumbnailUrl) track else track.copy(thumbnailUrl = cleanThumb)
    }

    private fun playTrackInternal(
        track: Track,
        newQueue: List<Track>? = null,
        startPositionMs: Long = 0L,
        isRetry: Boolean = false,
        forceNewQueue: Boolean = false,
        isAutoAdvance: Boolean = false,
    ) {
        val blockedIds = blockedTrackIdsProvider()
        val track = normalizeTrack(track)
        if (track.id in blockedIds) {
            if (isAutoAdvance) {
                val remaining = _state.value.queue.filterNot { it.id in blockedIds }
                val fallback = remaining.firstOrNull { it.id != track.id }
                if (fallback != null) {
                    playTrackInternal(fallback, remaining, isAutoAdvance = true)
                    return
                }
            }
            endTransition()
            _state.update { it.copy(isBuffering = false, isPlaying = false) }
            return
        }
        flushListeningProgress(keepTicking = false)
        if (!isAutoAdvance && !isRetry) {
            consecutiveAutoSkipFailures = 0
            transientRetryCount = 0
        }
        // Hold a partial wake lock and mark transitioning so Android keeps CPU awake
        // and keeps the foreground media notification visible across the track switch gap.
        beginTransition()
        connect()
        if (!isRetry || lastTrackIdForRetries != track.id) {
            failedSourcesForTrack.clear()
            lastTrackIdForRetries = track.id
        }
        val existingQueue = _state.value.queue.filterNot { it.id in blockedIds }
        val updatedQueue = if (!newQueue.isNullOrEmpty()) {
            newQueue.map(::normalizeTrack).filterNot { it.id in blockedIds }.ifEmpty { listOf(track) }
        } else {
            if (existingQueue.any { it.id == track.id }) existingQueue else listOf(track) + existingQueue
        }
        val isQueueReplaced = forceNewQueue ||
            (updatedQueue !== existingQueue &&
                (updatedQueue.size != existingQueue.size ||
                    updatedQueue.zip(existingQueue).any { (a, b) -> a.id != b.id }))
        if (isQueueReplaced && !isRetry) {
            queueGeneration++
            expandQueueJob?.cancel()
            lastExpandedSeedTrackId = null
        }
        val idx = updatedQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        val activeGeneration = queueGeneration

        // Pause old audio immediately so sound never bleeds, WITHOUT clearing MediaItems
        // (clearing items drops the foreground service and dismisses the notification bar).
        mediaController?.let { activeController ->
            if (activeController.currentMediaItem?.mediaId != track.id) {
                activeController.pause()
            }
        }

        if (!isRetry) {
            lastHandledEndedTrackKey = null
            autoContinueJob?.cancel()
        }

        _state.update {
            it.copy(
                currentTrack = track,
                queue = updatedQueue,
                currentIndex = idx,
                isBuffering = true,
                isPlaying = false,
                positionMs = startPositionMs.coerceAtLeast(0L),
                durationMs = track.durationMs,
                errorMessage = null,
            )
        }

        onTrackStartedCallback?.invoke(track)

        loadJob?.cancel()
        loadJob = scope.launch {
            // Reset so replaying a track cleanly records once audio actually starts
            if (!isRetry && lastRecordedTrackId == track.id) lastRecordedTrackId = null

            // Resolve playable stream (local offline file / cached / prefetched first, then InnerTube/NewPipe)
            val streamResult = repository.resolveAudioStreamUrl(
                videoId = track.id,
                excludedSources = failedSourcesForTrack.toSet(),
                audioOnly = !track.isVideo,
            )
            streamResult.onSuccess { resolved ->
                lastResolvedSource = resolved.source
                if (!resolved.isLocal) {
                    StreamHeaders.current = StreamHeaderConfig(
                        userAgent = resolved.userAgent,
                        headers = resolved.requestHeaders,
                    )
                } else {
                    StreamHeaders.current = StreamHeaderConfig(
                        userAgent = resolved.userAgent,
                        headers = emptyMap(),
                    )
                }
                val controller = ensureController()
                val notificationArtworkUri = if (isOfflineProvider()) {
                    val offlineFile = repository.offlineMediaStore?.findArtworkFile(track.id)
                    offlineFile?.let(Uri::fromFile)
                        ?: track.thumbnailUrl.takeIf { it.isNotBlank() }?.let(Uri::parse)
                } else {
                    track.thumbnailUrl.takeIf { it.isNotBlank() }?.let(Uri::parse)
                }
                val mediaItemBuilder = MediaItem.Builder()
                    .setMediaId(track.id)
                    .setUri(Uri.parse(resolved.url))
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(track.title)
                            .setArtist(track.artist)
                            .setAlbumTitle(track.album ?: track.sourceLabel)
                            .setArtworkUri(notificationArtworkUri)
                            .build(),
                    )
                if (resolved.isHls) {
                    mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
                }
                val mediaItem = mediaItemBuilder.build()

                controller?.apply {
                    val fadeSecs = PlayerAudioRuntimeBridge.currentSettings.transitionSeconds
                    if (fadeSecs > 0 && !isRetry && startPositionMs == 0L) {
                        volume = 0.05f
                    } else {
                        volume = 1f
                    }
                    setMediaItem(mediaItem, startPositionMs.coerceAtLeast(0L))
                    prepare()
                    play()
                    if (fadeSecs > 0 && !isRetry && startPositionMs == 0L) {
                        fadeInControllerVolume(this, fadeSecs)
                    }
                } ?: run {
                    endTransition()
                    _state.update {
                        it.copy(
                            isBuffering = false,
                            errorMessage = "Audio service is still connecting. Tap Play to retry.",
                        )
                    }
                }
                if (PlayerAudioRuntimeBridge.currentSettings.useSponsorBlock && !isOfflineProvider()) {
                    fetchSponsorBlockSegments(track.id)
                }
            }.onFailure { err ->
                // During automatic background advancement, skip unplayable tracks if enabled
                if (PlayerAudioRuntimeBridge.currentSettings.autoSkipOnError &&
                    isAutoAdvance && !isOfflineProvider() && _state.value.queue.size > 1 &&
                    consecutiveAutoSkipFailures < MAX_AUTO_SKIP_FAILURES
                ) {
                    consecutiveAutoSkipFailures++
                    delay(350L)
                    skipNext(isAutoAdvance = true)
                    return@launch
                }
                endTransition()
                _state.update {
                    it.copy(
                        isBuffering = false,
                        isPlaying = false,
                        errorMessage = err.message ?: "Stream unavailable right now",
                    )
                }
            }
        }.also {
            // Pre-resolve the upcoming tracks right away so skipping Next is instantaneous
            if (!isRetry) {
                prefetchUpcomingTracks()
                maybeExpandQueueIfNearEnd(
                    generation = activeGeneration,
                    queueSnapshot = updatedQueue,
                    currentIndex = idx,
                    fallbackTrackId = track.id,
                )
            }
        }
    }

    private fun prefetchUpcomingTracks() {
        val snapshot = _state.value
        val q = snapshot.queue
        val curIdx = snapshot.currentIndex
        if (q.size <= 1 || curIdx < 0) return

        val upcomingTracks = buildList {
            for (offset in 1..2) {
                val target = q.getOrNull((curIdx + offset) % q.size)
                if (target != null && target.id != snapshot.currentTrack?.id) {
                    add(target)
                }
            }
        }.distinctBy { it.id }
        if (upcomingTracks.isEmpty()) return

        prefetchJob?.cancel()
        prefetchJob = scope.launch {
            delay(900L)
            upcomingTracks.forEach { nextTrack ->
                repository.prefetchAudioStreamUrl(nextTrack.id, audioOnly = !nextTrack.isVideo)
            }
        }
    }

    private fun maybeExpandQueueIfNearEnd(
        generation: Int,
        queueSnapshot: List<Track>,
        currentIndex: Int,
        fallbackTrackId: String,
    ) {
        val remainingAhead = (queueSnapshot.size - 1 - currentIndex).coerceAtLeast(0)
        if (remainingAhead > EXPAND_QUEUE_THRESHOLD) return
        val seedTrackId = queueSnapshot.lastOrNull()?.id ?: fallbackTrackId
        if (lastExpandedSeedTrackId == seedTrackId || expandQueueJob?.isActive == true) return

        lastExpandedSeedTrackId = seedTrackId
        expandQueueJob = scope.launch {
            val fetched = repository.fetchUpNext(seedTrackId).getOrDefault(emptyList())
            val blocked = blockedTrackIdsProvider()
            val existingIds = _state.value.queue.mapTo(mutableSetOf()) { it.id }
            var uniqueNew = fetched.filter { it.id !in existingIds && it.id !in blocked }

            // If tail seed returned nothing new, try the current track as fallback seed once
            if (uniqueNew.isEmpty() && fallbackTrackId != seedTrackId) {
                val fallbackFetched = repository.fetchUpNext(fallbackTrackId).getOrDefault(emptyList())
                uniqueNew = fallbackFetched.filter { it.id !in existingIds && it.id !in blocked }
            }

            if (uniqueNew.isNotEmpty()) {
                _state.update { current ->
                    if (queueGeneration != generation) {
                        current
                    } else {
                        val currentIds = current.queue.mapTo(mutableSetOf()) { it.id }
                        val toAppend = uniqueNew.filter { it.id !in currentIds && it.id !in blocked }
                        if (toAppend.isEmpty()) current
                        else current.copy(queue = current.queue + toAppend)
                    }
                }
                if (queueGeneration == generation) {
                    prefetchUpcomingTracks()
                }
            } else if (queueGeneration == generation) {
                // Allow retry on the next track if this attempt returned empty or failed
                lastExpandedSeedTrackId = null
            }
        }
    }

    private companion object {
        const val EXPAND_QUEUE_THRESHOLD = 3
        const val MAX_AUTO_SKIP_FAILURES = 5
        const val TRANSITION_WAKELOCK_TIMEOUT_MS = 35_000L
    }

    private suspend fun ensureController(): MediaController? {
        if (mediaController != null) return mediaController
        connect()
        repeat(20) {
            if (mediaController != null) return mediaController
            delay(100L)
        }
        return mediaController
    }

    fun togglePlayPause() {
        val controller = mediaController
        val current = _state.value.currentTrack
        val resumePos = _state.value.positionMs
        val isBuffering = _state.value.isBuffering || loadJob?.isActive == true

        if (controller == null) {
            if (current != null) playTrack(current, _state.value.queue, startPositionMs = resumePos)
            return
        }

        val controllerMatchesCurrent = controller.currentMediaItem?.mediaId == current?.id

        // Guard: If current track is still loading or controller is not loaded with this track yet
        if (current != null && (!controllerMatchesCurrent || isBuffering)) {
            if (loadJob?.isActive == true) {
                // If user tapped Pause while buffering, cancel the load
                if (_state.value.isBuffering) {
                    loadJob?.cancel()
                    endTransition()
                    _state.update { it.copy(isBuffering = false, isPlaying = false) }
                } else {
                    // Tap play: reload and play the current track
                    playTrack(current, _state.value.queue, startPositionMs = resumePos)
                }
            } else {
                playTrack(current, _state.value.queue, startPositionMs = resumePos)
            }
            return
        }

        if (controller.isPlaying) {
            controller.pause()
            persistCurrentState()
        } else {
            if ((controller.mediaItemCount == 0 || !controllerMatchesCurrent) && current != null) {
                playTrack(current, _state.value.queue, startPositionMs = resumePos)
            } else {
                controller.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        lastHandledEndedTrackKey = null
        _state.update { it.copy(positionMs = clamped) }
        mediaController?.seekTo(clamped)
        persistCurrentState()
    }

    fun skipNext(isAutoAdvance: Boolean = false) {
        val s = _state.value
        val blocked = blockedTrackIdsProvider()
        val eligibleIndices = s.queue.indices.filter { s.queue[it].id !in blocked }
        if (eligibleIndices.isEmpty()) {
            endTransition()
            _state.update { it.copy(isPlaying = false, isBuffering = false) }
            return
        }
        val nextIndex = if (s.shuffleEnabled && eligibleIndices.size > 1) {
            val candidates = eligibleIndices.filter { it != s.currentIndex }
            (if (candidates.isNotEmpty()) candidates else eligibleIndices).random()
        } else {
            val after = eligibleIndices.firstOrNull { it > s.currentIndex }
            after ?: eligibleIndices.first()
        }
        playTrackInternal(s.queue[nextIndex], s.queue, isAutoAdvance = isAutoAdvance)
    }

    fun skipPrevious() {
        val s = _state.value
        if (s.positionMs > 3000L) {
            seekTo(0L)
            return
        }
        val blocked = blockedTrackIdsProvider()
        val eligibleIndices = s.queue.indices.filter { s.queue[it].id !in blocked }
        if (eligibleIndices.isEmpty()) return
        val prevIndex = eligibleIndices.lastOrNull { it < s.currentIndex } ?: eligibleIndices.last()
        playTrack(s.queue[prevIndex], s.queue)
    }

    private fun handleTrackEnded() {
        val s = _state.value
        val current = s.currentTrack
        val endedKey = "${queueGeneration}:${s.currentIndex}:${current?.id.orEmpty()}"
        when (s.repeatMode) {
            RepeatMode.ONE -> {
                lastHandledEndedTrackKey = null
                seekTo(0L)
                mediaController?.play()
            }
            RepeatMode.ALL -> {
                if (lastHandledEndedTrackKey == endedKey) return
                lastHandledEndedTrackKey = endedKey
                beginTransition()
                skipNext(isAutoAdvance = true)
            }
            RepeatMode.OFF -> {
                if (lastHandledEndedTrackKey == endedKey) return
                lastHandledEndedTrackKey = endedKey
                if (s.currentIndex < s.queue.lastIndex || (s.shuffleEnabled && s.queue.size > 1)) {
                    beginTransition()
                    skipNext(isAutoAdvance = true)
                } else if (current != null) {
                    autoContinueQueueAtEnd(current, queueGeneration)
                } else {
                    endTransition()
                    _state.update { it.copy(isPlaying = false, isBuffering = false, positionMs = it.durationMs) }
                }
            }
        }
    }

    private fun autoContinueQueueAtEnd(finishedTrack: Track, activeGen: Int) {
        autoContinueJob?.cancel()
        beginTransition()
        _state.update { it.copy(isBuffering = true, isPlaying = false) }
        autoContinueJob = scope.launch {
            if (expandQueueJob?.isActive == true) {
                expandQueueJob?.join()
            }
            if (queueGeneration != activeGen) return@launch

            val afterJoin = _state.value
            if (afterJoin.currentIndex < afterJoin.queue.lastIndex) {
                skipNext(isAutoAdvance = true)
                return@launch
            }

            val blocked = blockedTrackIdsProvider()
            val existingIds = afterJoin.queue.mapTo(mutableSetOf()) { it.id }
            val fetched = repository.fetchUpNext(finishedTrack.id).getOrDefault(emptyList())
            val uniqueNew = fetched.filter { it.id !in existingIds && it.id !in blocked }

            if (queueGeneration != activeGen) return@launch

            if (uniqueNew.isNotEmpty()) {
                val updatedQueue = _state.value.queue + uniqueNew
                _state.update { current ->
                    if (queueGeneration != activeGen) current
                    else current.copy(queue = updatedQueue)
                }
                playTrackInternal(uniqueNew.first(), updatedQueue, isAutoAdvance = true)
            } else {
                endTransition()
                _state.update { it.copy(isPlaying = false, isBuffering = false, positionMs = it.durationMs) }
            }
        }
    }

    fun toggleShuffle() {
        _state.update { it.copy(shuffleEnabled = !it.shuffleEnabled) }
    }

    fun cycleRepeat() {
        _state.update {
            val next = when (it.repeatMode) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            }
            it.copy(repeatMode = next)
        }
    }

    fun dismissError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun appendToQueue(track: Track) {
        if (track.id in blockedTrackIdsProvider()) return
        _state.update {
            if (it.queue.any { existing -> existing.id == track.id }) it
            else it.copy(queue = it.queue + track)
        }
    }

    fun appendTracksToQueue(tracks: List<Track>) {
        val blocked = blockedTrackIdsProvider()
        val allowed = tracks.filter { it.id !in blocked }
        if (allowed.isEmpty()) return
        val s = _state.value
        if (s.currentTrack == null) {
            playTrack(allowed.first(), allowed)
            return
        }
        _state.update { current ->
            val existingIds = current.queue.mapTo(mutableSetOf()) { it.id }
            val additions = allowed.filter { existingIds.add(it.id) }
            if (additions.isEmpty()) current else current.copy(queue = current.queue + additions)
        }
    }

    fun playNext(tracks: List<Track>) {
        val blocked = blockedTrackIdsProvider()
        val allowed = tracks.filter { it.id !in blocked }
        if (allowed.isEmpty()) return
        val s = _state.value
        if (s.currentTrack == null) {
            playTrack(allowed.first(), allowed)
            return
        }
        _state.update { current ->
            val insertAt = (current.currentIndex + 1).coerceIn(0, current.queue.size)
            val incomingIds = allowed.mapTo(mutableSetOf()) { it.id }
            val currentId = current.currentTrack?.id
            val head = current.queue.take(insertAt).filter { it.id == currentId || it.id !in incomingIds }
            val tail = current.queue.drop(insertAt).filter { it.id !in incomingIds }
            val toInsert = allowed.filter { it.id != currentId }.distinctBy { it.id }
            val newQueue = head + toInsert + tail
            val newIndex = newQueue.indexOfFirst { it.id == currentId }.takeIf { it >= 0 } ?: 0
            current.copy(queue = newQueue, currentIndex = newIndex)
        }
    }

    /**
     * Immediately removes a newly AI-blacklisted track from the queue. If it is currently
     * playing, stops playback and advances to the next allowed track or clears playback
     * if no other tracks remain. Returns true if another track remains active, false if stopped.
     */
    fun removeBlacklistedTrackAndAdvance(trackId: String): Boolean {
        val snapshot = _state.value
        val blocked = blockedTrackIdsProvider() + trackId
        val wasCurrent = snapshot.currentTrack?.id == trackId
        val oldIndex = snapshot.currentIndex
        val remaining = snapshot.queue.filterNot { it.id in blocked }

        if (!wasCurrent) {
            val newIndex = remaining.indexOfFirst { it.id == snapshot.currentTrack?.id }
                .takeIf { it >= 0 } ?: -1
            _state.update { it.copy(queue = remaining, currentIndex = newIndex) }
            persistCurrentState()
            return snapshot.currentTrack != null
        }

        flushListeningProgress(keepTicking = false)
        loadJob?.cancel()
        autoContinueJob?.cancel()
        expandQueueJob?.cancel()
        mediaController?.pause()

        if (remaining.isEmpty()) {
            runCatching {
                mediaController?.stop()
                mediaController?.clearMediaItems()
            }
            endTransition()
            _state.update {
                it.copy(
                    currentTrack = null,
                    queue = emptyList(),
                    currentIndex = -1,
                    isPlaying = false,
                    isBuffering = false,
                    positionMs = 0L,
                    durationMs = 0L,
                    errorMessage = null,
                )
            }
            return false
        }

        val nextIdx = if (oldIndex >= 0) {
            // Find first remaining track originally after oldIndex, else wrap to 0
            val afterCount = snapshot.queue.take((oldIndex + 1).coerceAtMost(snapshot.queue.size))
                .count { it.id !in blocked }
            afterCount.coerceIn(0, remaining.lastIndex)
        } else {
            0
        }
        val nextTrack = remaining[nextIdx]
        playTrackInternal(nextTrack, remaining)
        return true
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        var moved = false
        _state.update { s ->
            if (fromIndex == toIndex ||
                fromIndex !in s.queue.indices ||
                toIndex !in s.queue.indices
            ) {
                return@update s
            }
            val mutable = s.queue.toMutableList()
            val item = mutable.removeAt(fromIndex)
            mutable.add(toIndex, item)
            val newCurrentIndex = mutable.indexOfFirst { it.id == s.currentTrack?.id }
                .takeIf { it >= 0 } ?: 0
            moved = true
            s.copy(
                queue = mutable,
                currentIndex = newCurrentIndex,
            )
        }
        if (moved) {
            persistCurrentState()
        }
    }

    fun removeFromQueue(trackId: String) {
        val snapshot = _state.value
        val removeIndex = snapshot.queue.indexOfFirst { it.id == trackId }
        if (removeIndex < 0) return
        // Keep at least one track if it's the only item left in the queue
        if (snapshot.queue.size <= 1) return

        val removingCurrent = snapshot.currentTrack?.id == trackId
        val updatedQueue = snapshot.queue.toMutableList().apply { removeAt(removeIndex) }
        if (removingCurrent) {
            val nextIndex = removeIndex.coerceAtMost(updatedQueue.lastIndex)
            val nextTrack = updatedQueue[nextIndex]
            _state.update {
                it.copy(
                    queue = updatedQueue,
                    currentIndex = nextIndex,
                )
            }
            playTrack(nextTrack, updatedQueue)
        } else {
            _state.update { s ->
                val newCurrentIndex = updatedQueue.indexOfFirst { it.id == s.currentTrack?.id }
                    .takeIf { it >= 0 } ?: 0
                s.copy(
                    queue = updatedQueue,
                    currentIndex = newCurrentIndex,
                )
            }
            persistCurrentState()
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        mediaController?.setPlaybackSpeed(speed)
        _state.update { it.copy(playbackSpeed = speed) }
    }

    fun cyclePlaybackSpeed() {
        val current = _state.value.playbackSpeed
        val next = when {
            current < 0.95f -> 1.0f
            current < 1.2f -> 1.25f
            current < 1.45f -> 1.5f
            current < 1.9f -> 2.0f
            else -> 0.75f
        }
        setPlaybackSpeed(next)
    }

    fun setSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _state.update { it.copy(sleepTimerMinutesLeft = null) }
            return
        }
        _state.update { it.copy(sleepTimerMinutesLeft = minutes) }
        sleepTimerJob = scope.launch {
            var remaining = minutes
            while (remaining > 0) {
                delay(60_000L)
                remaining--
                _state.update { it.copy(sleepTimerMinutesLeft = if (remaining > 0) remaining else null) }
            }
            mediaController?.pause()
        }
    }

    fun cycleSleepTimer() {
        val current = _state.value.sleepTimerMinutesLeft
        val next = when (current) {
            null -> 15
            15 -> 30
            30 -> 45
            45 -> 60
            else -> null
        }
        setSleepTimer(next)
    }

    private fun fadeInControllerVolume(controller: MediaController, seconds: Int) {
        fadeJob?.cancel()
        val durationMs = (seconds.coerceIn(1, 12) * 1000L)
        val steps = (durationMs / 60L).toInt().coerceAtLeast(6)
        fadeJob = scope.launch {
            for (i in 1..steps) {
                if (mediaController !== controller) return@launch
                val fraction = i.toFloat() / steps.toFloat()
                controller.volume = (0.05f + 0.95f * fraction).coerceIn(0f, 1f)
                delay(60L)
            }
            controller.volume = 1f
        }
    }

    private fun fetchSponsorBlockSegments(videoId: String) {
        if (lastSponsorTrackId != videoId) {
            lastSponsorTrackId = videoId
            skippedSegmentsForTrack.clear()
        }
        if (sponsorBlockCache.containsKey(videoId)) return
        sponsorBlockJob?.cancel()
        sponsorBlockJob = scope.launch {
            val segments = withContext(Dispatchers.IO) {
                runCatching {
                    val categories = "[\"sponsor\",\"intro\",\"outro\",\"selfpromo\",\"interaction\",\"music_offtopic\"]"
                    val encoded = java.net.URLEncoder.encode(categories, "UTF-8")
                    val url = URL("https://sponsor.ajay.app/api/skipSegments?videoID=$videoId&categories=$encoded")
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 5_000
                        readTimeout = 5_000
                        setRequestProperty("Accept", "application/json")
                    }
                    try {
                        if (conn.responseCode != 200) return@runCatching emptyList()
                        val body = conn.inputStream.bufferedReader().use { it.readText() }
                        val arr = JSONArray(body)
                        buildList {
                            for (i in 0 until arr.length()) {
                                val seg = arr.optJSONObject(i)?.optJSONArray("segment") ?: continue
                                if (seg.length() >= 2) {
                                    val startMs = (seg.optDouble(0, 0.0) * 1000.0).toLong()
                                    val endMs = (seg.optDouble(1, 0.0) * 1000.0).toLong()
                                    if (endMs > startMs + 1000L) add(startMs to endMs)
                                }
                            }
                        }
                    } finally {
                        conn.disconnect()
                    }
                }.getOrDefault(emptyList())
            }
            if (sponsorBlockCache.size > 60) {
                sponsorBlockCache.clear()
            }
            sponsorBlockCache[videoId] = segments
        }
    }

    fun release() {
        flushListeningProgress(keepTicking = false)
        positionJob?.cancel()
        loadJob?.cancel()
        expandQueueJob?.cancel()
        autoContinueJob?.cancel()
        prefetchJob?.cancel()
        sleepTimerJob?.cancel()
        fadeJob?.cancel()
        sponsorBlockJob?.cancel()
        endTransition()
        mediaController?.removeListener(playerListener)
        mediaController?.release()
        mediaController = null
        isConnecting = false
    }
}
