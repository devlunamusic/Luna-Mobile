package com.example.playback

import android.content.Context
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.OfflineMediaStore
import com.example.data.model.DownloadProgress
import com.example.data.model.DownloadState
import com.example.data.model.ResolvedStream
import com.example.data.model.Track
import com.example.data.network.InnerTubeClient
import com.example.data.network.NewPipeStreamResolver
import com.example.data.repository.MusicRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Policy-compliant offline track downloader powered by NewPipeExtractor (primary),
 * with InnerTube ANDROID_VR/IOS/ANDROID, Piped, and Invidious fallbacks.
 * Saves offline audio (.m4a preferred, with .webm/.opus/.ogg/.mp4 audio fallback),
 * high-resolution artwork, and synced/plain lyrics (never Canvas or music videos).
 */
class OfflineDownloadManager(
    private val context: Context,
    baseHttpClient: OkHttpClient,
    private val repository: MusicRepository,
    private val offlineMediaStore: OfflineMediaStore =
        repository.offlineMediaStore ?: OfflineMediaStore(File(context.filesDir, "downloads")),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val downloadDir: File = offlineMediaStore.downloadsDir
    private val downloadSemaphore = Semaphore(2)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val downloadHttpClient: OkHttpClient = baseHttpClient.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val _progressMap = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())
    val progressMap: StateFlow<Map<String, DownloadProgress>> = _progressMap.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private fun safeId(trackId: String): String =
        trackId.replace(Regex("[^A-Za-z0-9_-]"), "_")

    fun downloadTrack(track: Track) {
        if (track.id.isBlank()) {
            _events.tryEmit("Download failed: Invalid track ID")
            return
        }
        val currentState = _progressMap.value[track.id]?.state
        if (currentState == DownloadState.DOWNLOADING && activeJobs[track.id]?.isActive == true) {
            return
        }

        _progressMap.update {
            it + (
                track.id to DownloadProgress(
                    trackId = track.id,
                    state = DownloadState.DOWNLOADING,
                    progress = 0.02f,
                    track = track,
                )
            )
        }

        val job = scope.launch {
            try {
                downloadSemaphore.withPermit {
                    if (!downloadDir.exists()) downloadDir.mkdirs()

                    _progressMap.update { map ->
                        val prev = map[track.id]
                        map + (
                            track.id to DownloadProgress(
                                trackId = track.id,
                                state = DownloadState.DOWNLOADING,
                                progress = (prev?.progress ?: 0.02f).coerceAtLeast(0.05f),
                                track = track,
                            )
                        )
                    }

                    // Save offline artwork & lyrics alongside audio (never Canvas or Music Video)
                    val artworkDeferred = async {
                        offlineMediaStore.downloadArtwork(
                            trackId = track.id,
                            thumbnailUrl = track.thumbnailUrl,
                            httpClient = downloadHttpClient,
                        )
                    }
                    val lyricsDeferred = async {
                        val fetched = repository.fetchRemoteLyricsOnly(track, provider = null).getOrNull()
                        if (fetched != null) {
                            offlineMediaStore.saveLyrics(track.id, fetched)
                        } else {
                            false
                        }
                    }

                    val baseId = safeId(track.id)
                    var savedAudioFile: File? = null
                    var lastError: Throwable? = null
                    val attemptedUrls = mutableSetOf<String>()

                    // Phase 1: Reuse or resolve the exact verified playable audio stream (M4A or Opus/WebM)
                    val primaryStream = repository.fetchRemoteAudioStreamUrl(
                        videoId = track.id,
                        audioOnly = true,
                        m4aOnly = false,
                    ).getOrNull()

                    if (primaryStream != null && !primaryStream.isHls && attemptedUrls.add(primaryStream.url)) {
                        val primaryResult = downloadCandidateToFile(track, baseId, primaryStream)
                        if (primaryResult.isSuccess) {
                            savedAudioFile = primaryResult.getOrNull()
                        } else {
                            lastError = primaryResult.exceptionOrNull()
                        }
                    }

                    // Phase 2: Fall back to all direct YouTube audio (and muxed fallback if needed) candidates
                    if (savedAudioFile == null) {
                        val directCandidates = repository.fetchDownloadCandidates(
                            videoId = track.id,
                            audioOnly = false,
                            includeMirrors = false,
                            m4aOnly = false,
                        ).getOrElse { err ->
                            if (lastError != null) emptyList() else throw err
                        }
                        for (candidate in directCandidates) {
                            if (candidate.isHls || !attemptedUrls.add(candidate.url)) continue
                            val result = downloadCandidateToFile(track, baseId, candidate)
                            if (result.isSuccess) {
                                savedAudioFile = result.getOrNull()
                                break
                            } else {
                                lastError = result.exceptionOrNull() ?: lastError
                            }
                        }
                    }

                    // Phase 3: Fall back to Piped/Invidious mirror candidates if direct YouTube streams failed
                    if (savedAudioFile == null) {
                        val mirrorCandidates = repository.fetchDownloadCandidates(
                            videoId = track.id,
                            audioOnly = true,
                            includeMirrors = true,
                            m4aOnly = false,
                        ).getOrDefault(emptyList())
                        for (candidate in mirrorCandidates) {
                            if (candidate.isHls || !attemptedUrls.add(candidate.url)) continue
                            val result = downloadCandidateToFile(track, baseId, candidate)
                            if (result.isSuccess) {
                                savedAudioFile = result.getOrNull()
                                break
                            } else {
                                lastError = result.exceptionOrNull() ?: lastError
                            }
                        }
                    }

                    val finalAudio = savedAudioFile
                        ?: throw (lastError ?: IllegalStateException("All download sources failed"))

                    runCatching { artworkDeferred.await() }
                    runCatching { lyricsDeferred.await() }
                    val remoteThumb = InnerTubeClient.resolveRemoteArtworkUrl(track.id, track.thumbnailUrl)

                    repository.saveDownload(
                        DownloadedTrackEntity(
                            id = track.id,
                            title = track.title,
                            artist = track.artist,
                            artistId = track.artistId,
                            album = track.album,
                            albumId = track.albumId,
                            thumbnailUrl = remoteThumb,
                            durationMs = track.durationMs,
                            isExplicit = track.isExplicit,
                            localFilePath = finalAudio.absolutePath,
                            fileSizeBytes = finalAudio.length(),
                        ),
                    )

                    _progressMap.update {
                        it + (
                            track.id to DownloadProgress(
                                trackId = track.id,
                                state = DownloadState.DOWNLOADED,
                                progress = 1f,
                                localPath = finalAudio.absolutePath,
                                track = track,
                            )
                        )
                    }
                }
            } catch (ce: CancellationException) {
                runCatching { File(downloadDir, "${safeId(track.id)}.download.tmp").delete() }
                throw ce
            } catch (err: Throwable) {
                val reason = err.message?.take(120)?.ifBlank { null } ?: "Stream unavailable"
                _progressMap.update {
                    it + (
                        track.id to DownloadProgress(
                            trackId = track.id,
                            state = DownloadState.FAILED,
                            progress = 0f,
                            errorMessage = reason,
                            track = track,
                        )
                    )
                }
                _events.tryEmit("Download failed: $reason")
            } finally {
                activeJobs.remove(track.id)
            }
        }
        activeJobs[track.id] = job
    }

    private fun downloadCandidateToFile(
        track: Track,
        baseId: String,
        candidate: ResolvedStream,
    ): Result<File> {
        val tempFile = File(downloadDir, "$baseId.download.tmp")
        val isGoogleVideo = candidate.url.contains("googlevideo.com", ignoreCase = true) &&
            !candidate.url.contains(".m3u8", ignoreCase = true)

        var attempt = if (isGoogleVideo) {
            downloadChunkedRange(track, candidate, tempFile)
        } else {
            downloadDirectGet(track, candidate, tempFile)
        }

        if (attempt.isFailure || !isValidAudioFile(tempFile)) {
            val firstErr = attempt.exceptionOrNull()
            if (firstErr is CancellationException) throw firstErr
            if (tempFile.exists()) tempFile.delete()
            attempt = if (isGoogleVideo) {
                downloadDirectGet(track, candidate, tempFile)
            } else {
                downloadChunkedRange(track, candidate, tempFile)
            }
            if (attempt.isFailure) {
                val secondErr = attempt.exceptionOrNull()
                if (secondErr is CancellationException) throw secondErr
                if (tempFile.exists()) tempFile.delete()
                return Result.failure(secondErr ?: firstErr ?: IllegalStateException("Download failed"))
            }
        }

        if (!isValidAudioFile(tempFile)) {
            tempFile.delete()
            return Result.failure(IllegalStateException("${candidate.source}: invalid or empty audio file"))
        }

        val resolvedExt = resolveExtensionForCandidate(candidate, attempt.getOrNull())
        val targetFile = File(downloadDir, "$baseId.$resolvedExt")
        SUPPORTED_AUDIO_EXTENSIONS.forEach { oldExt ->
            if (oldExt != resolvedExt) File(downloadDir, "$baseId.$oldExt").delete()
        }
        if (targetFile.exists()) targetFile.delete()
        if (!tempFile.renameTo(targetFile)) {
            tempFile.copyTo(targetFile, overwrite = true)
            tempFile.delete()
        }
        return Result.success(targetFile)
    }

    private fun downloadDirectGet(
        track: Track,
        candidate: ResolvedStream,
        tempFile: File,
    ): Result<String?> = runCatching {
        if (tempFile.exists()) tempFile.delete()
        val reqBuilder = Request.Builder()
            .url(candidate.url)
            .header("User-Agent", candidate.userAgent)
            .header("Accept", "*/*")
            .header("Accept-Encoding", "identity")
        candidate.requestHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

        val allowVideoMime = candidate.source == NewPipeStreamResolver.SOURCE_MUXED
        downloadHttpClient.newCall(reqBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("${candidate.source}: HTTP ${response.code}")
            }
            val contentType = response.header("Content-Type").orEmpty().lowercase(Locale.ROOT)
            if (isInvalidPayloadContentType(contentType, allowVideoMime)) {
                throw IllegalStateException("${candidate.source}: unexpected $contentType")
            }
            val body = response.body ?: throw IllegalStateException("Empty stream body")
            val totalBytes = body.contentLength()
            var readTotal = 0L

            FileOutputStream(tempFile, false).use { output ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(32 * 1024)
                    var r: Int
                    while (input.read(buffer).also { r = it } != -1) {
                        output.write(buffer, 0, r)
                        readTotal += r
                        if (totalBytes > 0L) {
                            updateProgress(track, readTotal, totalBytes)
                        }
                    }
                }
                output.flush()
            }

            if (totalBytes > 0L && readTotal < (totalBytes * 0.98).toLong()) {
                throw IllegalStateException("${candidate.source}: incomplete ($readTotal/$totalBytes bytes)")
            }
            if (!isValidAudioFile(tempFile)) {
                throw IllegalStateException("${candidate.source}: file too small (${tempFile.length()} bytes)")
            }
            contentType.ifBlank { null }
        }
    }

    private fun downloadChunkedRange(
        track: Track,
        candidate: ResolvedStream,
        tempFile: File,
    ): Result<String?> = runCatching {
        if (tempFile.exists()) tempFile.delete()
        val chunkSize = 2L * 1024L * 1024L
        var currentByte = 0L
        var totalBytes = extractClenFromUrl(candidate.url) ?: -1L
        var consecutiveErrors = 0
        var detectedContentType: String? = null
        val allowVideoMime = candidate.source == NewPipeStreamResolver.SOURCE_MUXED

        FileOutputStream(tempFile, true).use { output ->
            while (totalBytes == -1L || currentByte < totalBytes) {
                val endByte = if (totalBytes > 0L) {
                    minOf(currentByte + chunkSize - 1L, totalBytes - 1L)
                } else {
                    currentByte + chunkSize - 1L
                }
                val reqBuilder = Request.Builder()
                    .url(candidate.url)
                    .header("User-Agent", candidate.userAgent)
                    .header("Range", "bytes=$currentByte-$endByte")
                    .header("Accept", "*/*")
                    .header("Accept-Encoding", "identity")
                candidate.requestHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

                val chunkResult = runCatching {
                    downloadHttpClient.newCall(reqBuilder.build()).execute().use { response ->
                        if (response.code == 416) {
                            if (currentByte > 0L) return@use true
                            throw IllegalStateException("${candidate.source}: HTTP 416")
                        }
                        if (response.code != 200 && response.code != 206) {
                            throw IllegalStateException("${candidate.source}: HTTP ${response.code}")
                        }
                        val contentType = response.header("Content-Type").orEmpty().lowercase(Locale.ROOT)
                        if (isInvalidPayloadContentType(contentType, allowVideoMime)) {
                            throw IllegalStateException("${candidate.source}: unexpected $contentType")
                        }
                        if (detectedContentType == null && contentType.isNotBlank()) {
                            detectedContentType = contentType
                        }
                        val isFullBody200 = response.code == 200
                        val cr = response.header("Content-Range")
                        val slash = cr?.lastIndexOf('/') ?: -1
                        if (slash >= 0) {
                            val headerTotal = cr?.substring(slash + 1)?.trim()?.toLongOrNull() ?: -1L
                            if (headerTotal > 0L) totalBytes = headerTotal
                        } else if (totalBytes == -1L && isFullBody200) {
                            totalBytes = response.body?.contentLength() ?: -1L
                        }
                        val body = response.body ?: throw IllegalStateException("Empty chunk body")
                        var bytesReadInChunk = 0L
                        body.byteStream().use { input ->
                            val buffer = ByteArray(32 * 1024)
                            var r: Int
                            while (input.read(buffer).also { r = it } != -1) {
                                output.write(buffer, 0, r)
                                currentByte += r
                                bytesReadInChunk += r
                                if (totalBytes > 0L) {
                                    updateProgress(track, currentByte, totalBytes)
                                }
                            }
                        }
                        output.flush()
                        isFullBody200 || bytesReadInChunk == 0L
                    }
                }

                if (chunkResult.isSuccess) {
                    consecutiveErrors = 0
                    if (chunkResult.getOrDefault(false)) break
                } else {
                    val err = chunkResult.exceptionOrNull()
                    if (err is CancellationException) throw err
                    consecutiveErrors++
                    val isHardHttpFail = err?.message?.contains("HTTP 403") == true ||
                        err?.message?.contains("HTTP 404") == true ||
                        err?.message?.contains("HTTP 410") == true ||
                        err?.message?.contains("HTTP 416") == true ||
                        err?.message?.contains("unexpected ") == true
                    if (isHardHttpFail || consecutiveErrors >= 2) {
                        throw (err ?: IllegalStateException("Chunk transfer failed"))
                    }
                }
            }
        }

        if (totalBytes > 0L && currentByte < (totalBytes * 0.98).toLong()) {
            throw IllegalStateException("${candidate.source}: incomplete ($currentByte/$totalBytes bytes)")
        }
        if (!isValidAudioFile(tempFile)) {
            throw IllegalStateException("${candidate.source}: file too small (${tempFile.length()} bytes)")
        }
        detectedContentType
    }

    private fun extractClenFromUrl(url: String): Long? =
        CLEN_PARAM_REGEX.find(url)?.groupValues?.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0L }

    private fun resolveExtensionForCandidate(candidate: ResolvedStream, contentType: String?): String {
        val rawMime = MIME_PARAM_REGEX.find(candidate.url)?.groupValues?.getOrNull(1)
        val decodedMime = runCatching {
            if (rawMime != null) URLDecoder.decode(rawMime, "UTF-8") else ""
        }.getOrDefault("").lowercase(Locale.ROOT)
        val ct = contentType.orEmpty().lowercase(Locale.ROOT)
        val extLower = candidate.extension.lowercase(Locale.ROOT)

        return when {
            extLower == "m4a" -> "m4a"
            ct.contains("webm") || decodedMime.contains("webm") || extLower == "webm" -> "webm"
            ct.contains("opus") || decodedMime.contains("opus") || extLower == "opus" -> "webm"
            ct.contains("ogg") || decodedMime.contains("ogg") || extLower == "ogg" -> "ogg"
            extLower == "mp3" -> "mp3"
            candidate.source == NewPipeStreamResolver.SOURCE_MUXED || ct.startsWith("video/mp4") -> "mp4"
            ct.contains("mp4") || decodedMime.contains("mp4") || extLower == "mp4" -> "m4a"
            extLower in SUPPORTED_AUDIO_EXTENSIONS -> extLower
            else -> DEFAULT_EXTENSION
        }
    }

    private fun isInvalidPayloadContentType(contentType: String, allowVideo: Boolean): Boolean {
        if (contentType.isBlank()) return false
        return contentType.startsWith("text/") ||
            contentType.startsWith("image/") ||
            (!allowVideo && contentType.startsWith("video/")) ||
            contentType.contains("json") ||
            contentType.contains("mpegurl") ||
            contentType.contains("xml")
    }

    private fun updateProgress(track: Track, currentByte: Long, totalBytes: Long) {
        val pct = (currentByte.toFloat() / totalBytes.toFloat()).coerceIn(0.05f, 0.99f)
        val prev = _progressMap.value[track.id]?.progress ?: 0f
        if (pct - prev >= 0.02f || pct >= 0.99f) {
            _progressMap.update { map ->
                map + (
                    track.id to DownloadProgress(
                        trackId = track.id,
                        state = DownloadState.DOWNLOADING,
                        progress = pct,
                        track = track,
                    )
                )
            }
        }
    }

    private fun isValidAudioFile(file: File): Boolean =
        file.exists() && file.length() >= MIN_AUDIO_BYTES

    fun cancelPendingDownload(trackId: String) {
        activeJobs.remove(trackId)?.cancel()
        _progressMap.update { it - trackId }
        scope.launch {
            runCatching { File(downloadDir, "${safeId(trackId)}.download.tmp").delete() }
        }
    }

    fun removeDownload(trackId: String) {
        activeJobs.remove(trackId)?.cancel()
        _progressMap.update { it - trackId }
        scope.launch {
            repository.removeDownload(trackId)
        }
    }

    companion object {
        private const val DEFAULT_EXTENSION = "m4a"
        private const val MIN_AUDIO_BYTES = 24L * 1024L
        private val SUPPORTED_AUDIO_EXTENSIONS = listOf("m4a", "mp4", "webm", "ogg", "opus", "mp3")
        private val MIME_PARAM_REGEX = Regex("""[?&]mime=([^&]+)""")
        private val CLEN_PARAM_REGEX = Regex("""[?&]clen=(\d+)""")
    }
}
