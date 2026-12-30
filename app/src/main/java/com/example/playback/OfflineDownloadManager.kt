package com.example.playback

import android.content.Context
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.OfflineMediaStore
import com.example.data.model.DownloadProgress
import com.example.data.model.DownloadState
import com.example.data.model.ResolvedStream
import com.example.data.model.Track
import com.example.data.network.CanvasMetadataRepository
import com.example.data.network.InnerTubeClient
import com.example.data.repository.MusicRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Policy-compliant offline track downloader powered by NewPipeExtractor (primary),
 * with InnerTube ANDROID_VR/IOS/ANDROID, Piped, and Invidious fallbacks.
 * Mirrors ExoPlayer's 2 MB chunked Range strategy for googlevideo.com URLs and reuses
 * verified playable streams when already resolved.
 */
class OfflineDownloadManager(
    private val context: Context,
    baseHttpClient: OkHttpClient,
    private val repository: MusicRepository,
    private val offlineMediaStore: OfflineMediaStore =
        repository.offlineMediaStore ?: OfflineMediaStore(File(context.filesDir, "downloads")),
    private val canvasRepository: CanvasMetadataRepository? = null,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val downloadDir: File = offlineMediaStore.downloadsDir

    private val downloadHttpClient: OkHttpClient = baseHttpClient.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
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
        val currentState = _progressMap.value[track.id]?.state
        if (currentState == DownloadState.DOWNLOADING) return

        _progressMap.update {
            it + (track.id to DownloadProgress(track.id, DownloadState.DOWNLOADING, 0.04f))
        }

        scope.launch {
            runCatching {
                if (!downloadDir.exists()) downloadDir.mkdirs()

                // Save artwork, lyrics, and Apple Music Canvas in parallel (never download YouTube music video)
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
                val canvasDeferred = async {
                    if (canvasRepository == null) return@async null
                    val customization = runCatching { repository.playerCustomization.firstOrNull() }.getOrNull()
                    if (customization?.artworkCanvas == false) return@async null
                    if (offlineMediaStore.findCanvasFile(track.id) != null) return@async offlineMediaStore.findCanvasFile(track.id)
                    val storage = runCatching { repository.storageSettings.firstOrNull() }.getOrNull()
                    val canvasUrl = runCatching {
                        canvasRepository.resolveCanvas(track.id, track.title, track.artist).appleMusic?.videoUrl
                    }.getOrNull() ?: return@async null
                    offlineMediaStore.downloadCanvasMedia(
                        trackId = track.id,
                        videoUrl = canvasUrl,
                        httpClient = downloadHttpClient,
                        maxCanvasCacheMb = storage?.maxCanvasCacheMb ?: 256,
                        smartTrimmerEnabled = storage?.smartTrimmerEnabled ?: true,
                    )
                }

                val baseId = safeId(track.id)
                var savedAudioFile: File? = null
                var lastError: Throwable? = null
                val attemptedUrls = mutableSetOf<String>()

                // Phase 1: Reuse or resolve the exact verified playable M4A stream first
                val primaryStream = repository.fetchRemoteAudioStreamUrl(
                    videoId = track.id,
                    audioOnly = true,
                    m4aOnly = true,
                ).getOrNull()

                if (primaryStream != null && !primaryStream.isHls && isM4aCandidate(primaryStream) && attemptedUrls.add(primaryStream.url)) {
                    val primaryResult = downloadCandidateToFile(track.id, baseId, primaryStream)
                    if (primaryResult.isSuccess) {
                        savedAudioFile = primaryResult.getOrNull()
                    } else {
                        lastError = primaryResult.exceptionOrNull()
                    }
                }

                // Phase 2: Fall back to direct YouTube M4A candidate streams only if primary failed
                if (savedAudioFile == null) {
                    val directCandidates = repository.fetchDownloadCandidates(
                        videoId = track.id,
                        audioOnly = true,
                        includeMirrors = false,
                        m4aOnly = true,
                    ).getOrElse { err ->
                        if (lastError != null) emptyList() else throw err
                    }
                    for (candidate in directCandidates) {
                        if (candidate.isHls || !isM4aCandidate(candidate) || !attemptedUrls.add(candidate.url)) continue
                        val result = downloadCandidateToFile(track.id, baseId, candidate)
                        if (result.isSuccess) {
                            savedAudioFile = result.getOrNull()
                            break
                        } else {
                            lastError = result.exceptionOrNull() ?: lastError
                        }
                    }
                }

                // Phase 3: Fall back to Piped/Invidious mirror M4A streams only if all direct streams failed
                if (savedAudioFile == null) {
                    val mirrorCandidates = repository.fetchDownloadCandidates(
                        videoId = track.id,
                        audioOnly = true,
                        includeMirrors = true,
                        m4aOnly = true,
                    ).getOrDefault(emptyList())
                    for (candidate in mirrorCandidates) {
                        if (candidate.isHls || !isM4aCandidate(candidate) || !attemptedUrls.add(candidate.url)) continue
                        val result = downloadCandidateToFile(track.id, baseId, candidate)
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

                val savedArtwork = runCatching { artworkDeferred.await() }.getOrNull()
                val savedLyrics = runCatching { lyricsDeferred.await() }.getOrDefault(false)
                runCatching { canvasDeferred.await() }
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
                        )
                    )
                }
            }.onFailure { err ->
                val reason = err.message?.take(120)?.ifBlank { null } ?: "Stream unavailable"
                _progressMap.update {
                    it + (
                        track.id to DownloadProgress(
                            trackId = track.id,
                            state = DownloadState.FAILED,
                            progress = 0f,
                            errorMessage = reason,
                        )
                    )
                }
                _events.tryEmit("Download failed: $reason")
            }
        }
    }

    private fun downloadCandidateToFile(
        trackId: String,
        baseId: String,
        candidate: ResolvedStream,
    ): Result<File> {
        val tempFile = File(downloadDir, "$baseId.download.tmp")
        val isGoogleVideo = candidate.url.contains("googlevideo.com", ignoreCase = true) &&
            !candidate.url.contains(".m3u8", ignoreCase = true)

        // googlevideo.com strongly prefers bounded 2 MB Range requests (matching YouTubeChunkedDataSource);
        // un-ranged full GETs on googlevideo.com frequently trigger HTTP 403 or mid-stream throttling.
        var attempt = if (isGoogleVideo) {
            downloadChunkedRange(trackId, candidate, tempFile)
        } else {
            downloadDirectGet(trackId, candidate, tempFile)
        }

        if (attempt.isFailure || !isValidAudioFile(tempFile)) {
            val firstErr = attempt.exceptionOrNull()
            if (tempFile.exists()) tempFile.delete()
            attempt = if (isGoogleVideo) {
                downloadDirectGet(trackId, candidate, tempFile)
            } else {
                downloadChunkedRange(trackId, candidate, tempFile)
            }
            if (attempt.isFailure) {
                if (tempFile.exists()) tempFile.delete()
                return Result.failure(attempt.exceptionOrNull() ?: firstErr ?: IllegalStateException("Download failed"))
            }
        }

        if (!isValidAudioFile(tempFile)) {
            tempFile.delete()
            return Result.failure(IllegalStateException("${candidate.source}: invalid or empty audio file"))
        }

        val targetFile = File(downloadDir, "$baseId.$DOWNLOAD_FORMAT_EXTENSION")
        LEGACY_AUDIO_EXTENSIONS.forEach { oldExt ->
            if (oldExt != DOWNLOAD_FORMAT_EXTENSION) File(downloadDir, "$baseId.$oldExt").delete()
        }
        if (targetFile.exists()) targetFile.delete()
        if (!tempFile.renameTo(targetFile)) {
            tempFile.copyTo(targetFile, overwrite = true)
            tempFile.delete()
        }
        return Result.success(targetFile)
    }

    private fun downloadDirectGet(
        trackId: String,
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

        downloadHttpClient.newCall(reqBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("${candidate.source}: HTTP ${response.code}")
            }
            val contentType = response.header("Content-Type").orEmpty().lowercase(Locale.ROOT)
            if (isInvalidPayloadContentType(contentType)) {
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
                            updateProgress(trackId, readTotal, totalBytes)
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
        trackId: String,
        candidate: ResolvedStream,
        tempFile: File,
    ): Result<String?> = runCatching {
        if (tempFile.exists()) tempFile.delete()
        val chunkSize = 2L * 1024L * 1024L
        var currentByte = 0L
        var totalBytes = -1L
        var consecutiveErrors = 0
        var detectedContentType: String? = null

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
                        if (isInvalidPayloadContentType(contentType)) {
                            throw IllegalStateException("${candidate.source}: unexpected $contentType")
                        }
                        if (detectedContentType == null && contentType.isNotBlank()) {
                            detectedContentType = contentType
                        }
                        val isFullBody200 = response.code == 200
                        if (totalBytes == -1L) {
                            val cr = response.header("Content-Range")
                            val slash = cr?.lastIndexOf('/') ?: -1
                            if (slash >= 0) {
                                totalBytes = cr?.substring(slash + 1)?.trim()?.toLongOrNull() ?: -1L
                            }
                            if (totalBytes == -1L && isFullBody200) {
                                totalBytes = response.body?.contentLength() ?: -1L
                            }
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
                                    updateProgress(trackId, currentByte, totalBytes)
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
                    consecutiveErrors++
                    val err = chunkResult.exceptionOrNull()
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

    private fun isM4aCandidate(candidate: ResolvedStream): Boolean {
        if (!candidate.extension.equals(DOWNLOAD_FORMAT_EXTENSION, ignoreCase = true)) return false
        val rawMime = MIME_PARAM_REGEX.find(candidate.url)?.groupValues?.getOrNull(1)
        val decodedMime = runCatching {
            if (rawMime != null) URLDecoder.decode(rawMime, "UTF-8") else ""
        }.getOrDefault("").lowercase(Locale.ROOT)
        if (decodedMime.isNotBlank() &&
            (decodedMime.contains("webm") || decodedMime.contains("opus") || decodedMime.contains("ogg") || decodedMime.startsWith("video/"))
        ) {
            return false
        }
        return true
    }

    private fun isInvalidPayloadContentType(contentType: String): Boolean {
        if (contentType.isBlank()) return false
        return contentType.startsWith("text/") ||
            contentType.startsWith("video/") ||
            contentType.contains("json") ||
            contentType.contains("mpegurl") ||
            contentType.contains("xml") ||
            contentType.contains("webm") ||
            contentType.contains("opus") ||
            contentType.contains("ogg")
    }

    private fun updateProgress(trackId: String, currentByte: Long, totalBytes: Long) {
        val pct = (currentByte.toFloat() / totalBytes.toFloat()).coerceIn(0.05f, 0.99f)
        val prev = _progressMap.value[trackId]?.progress ?: 0f
        if (pct - prev >= 0.02f || pct >= 0.99f) {
            _progressMap.update { map ->
                map + (trackId to DownloadProgress(trackId, DownloadState.DOWNLOADING, pct))
            }
        }
    }

    private fun isValidAudioFile(file: File): Boolean =
        file.exists() && file.length() >= MIN_AUDIO_BYTES

    fun removeDownload(trackId: String) {
        scope.launch {
            repository.removeDownload(trackId)
            _progressMap.update { it - trackId }
        }
    }

    companion object {
        private const val DOWNLOAD_FORMAT_EXTENSION = "m4a"
        private const val MIN_AUDIO_BYTES = 32L * 1024L
        private val LEGACY_AUDIO_EXTENSIONS = listOf("m4a", "mp4", "webm", "ogg", "opus", "mp3")
        private val MIME_PARAM_REGEX = Regex("""[?&]mime=([^&]+)""")
    }
}
