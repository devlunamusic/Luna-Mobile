package com.example.data.network

import android.net.Uri
import android.util.LruCache
import com.example.data.model.CanvasMedia
import com.example.data.model.CanvasSource
import com.example.data.model.TrackCanvasResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URI

/**
 * Coordinates online-only Apple Music Motion Artwork Canvas lookups.
 *
 * Fetches each song's Canvas ONCE per track into an ephemeral single-song active cache
 * inside [activeCacheDir] (automatically deleting the previous song's temp file) so looping
 * the animation or reopening the player during the same song never re-downloads over mobile data.
 * Zero canvases are stored for offline downloads or offline playback.
 */
class CanvasMetadataRepository(
    private val appleMusicClient: AppleMusicCanvasClient,
    private val httpClient: OkHttpClient? = null,
    private val activeCacheDir: File? = null,
) {
    private data class CachedCanvas(
        val result: TrackCanvasResult,
        val cachedAtMs: Long = System.currentTimeMillis(),
    )

    private val cache = LruCache<String, CachedCanvas>(32)
    private val sessionMutex = Mutex()
    private var activeTrackKey: String? = null
    private var activeLocalFile: File? = null
    private var inFlightFetch: Pair<String, CompletableDeferred<File?>>? = null

    fun getCached(trackKey: String): TrackCanvasResult? {
        val entry = cache.get(trackKey) ?: return null
        val ttl = if (entry.result.hasAny) HIT_TTL_MS else MISS_TTL_MS
        return if (System.currentTimeMillis() - entry.cachedAtMs < ttl) {
            entry.result
        } else {
            cache.remove(trackKey)
            null
        }
    }

    fun clearActiveSessionCanvas() {
        activeTrackKey = null
        activeLocalFile = null
        activeCacheDir?.let { dir ->
            runCatching {
                dir.listFiles()?.forEach { it.deleteRecursively() }
            }
        }
    }

    fun clearAllCaches() {
        cache.evictAll()
        appleMusicClient.clearTokenCache()
        clearActiveSessionCanvas()
    }

    suspend fun resolveCanvas(
        trackKey: String,
        title: String,
        artist: String,
    ): TrackCanvasResult {
        if (trackKey.isBlank() || title.isBlank()) {
            return TrackCanvasResult(trackKey = trackKey)
        }

        // Reuse the single-song materialized Canvas if it is still active for this exact song
        sessionMutex.withLock {
            val existing = activeLocalFile
            if (activeTrackKey == trackKey && existing != null && existing.exists() && existing.length() >= MIN_CANVAS_BYTES) {
                return TrackCanvasResult(
                    trackKey = trackKey,
                    appleMusic = CanvasMedia(
                        source = CanvasSource.APPLE_MUSIC,
                        videoUrl = Uri.fromFile(existing).toString(),
                        isHls = false,
                    ),
                )
            }
        }

        val remoteMedia = getCached(trackKey)?.appleMusic
            ?: runCatching { appleMusicClient.fetchCanvas(title, artist) }.getOrNull().also { fetched ->
                cache.put(
                    trackKey,
                    CachedCanvas(
                        TrackCanvasResult(
                            trackKey = trackKey,
                            appleMusic = fetched,
                        ),
                    ),
                )
            }

        if (remoteMedia == null || remoteMedia.videoUrl.isBlank()) {
            return TrackCanvasResult(trackKey = trackKey)
        }

        val localFile = loadOnceForActiveSong(trackKey, remoteMedia.videoUrl)
        return if (localFile != null && localFile.exists() && localFile.length() >= MIN_CANVAS_BYTES) {
            TrackCanvasResult(
                trackKey = trackKey,
                appleMusic = CanvasMedia(
                    source = CanvasSource.APPLE_MUSIC,
                    videoUrl = Uri.fromFile(localFile).toString(),
                    isHls = false,
                ),
            )
        } else {
            TrackCanvasResult(
                trackKey = trackKey,
                appleMusic = remoteMedia,
            )
        }
    }

    private suspend fun loadOnceForActiveSong(trackKey: String, remoteUrl: String): File? {
        val client = httpClient ?: return null
        val dir = activeCacheDir ?: return null

        val (deferred, shouldDownload) = sessionMutex.withLock {
            val existing = activeLocalFile
            if (activeTrackKey == trackKey && existing != null && existing.exists() && existing.length() >= MIN_CANVAS_BYTES) {
                return existing
            }
            val currentInFlight = inFlightFetch
            if (currentInFlight != null && currentInFlight.first == trackKey && !currentInFlight.second.isCompleted) {
                currentInFlight.second to false
            } else {
                if (activeTrackKey != trackKey) {
                    activeTrackKey = trackKey
                    activeLocalFile = null
                    runCatching { dir.listFiles()?.forEach { it.deleteRecursively() } }
                }
                val newDeferred = CompletableDeferred<File?>()
                inFlightFetch = trackKey to newDeferred
                newDeferred to true
            }
        }

        if (!shouldDownload) {
            return deferred.await()
        }

        val downloaded = withContext(Dispatchers.IO) {
            downloadSingleSongCanvas(trackKey, remoteUrl, client, dir)
        }
        sessionMutex.withLock {
            if (activeTrackKey == trackKey) {
                activeLocalFile = downloaded
            } else {
                runCatching { downloaded?.delete() }
            }
            if (inFlightFetch?.second === deferred) {
                inFlightFetch = null
            }
        }
        deferred.complete(if (activeTrackKey == trackKey) downloaded else null)
        return if (activeTrackKey == trackKey) downloaded else null
    }

    private fun downloadSingleSongCanvas(
        trackKey: String,
        videoUrl: String,
        client: OkHttpClient,
        dir: File,
    ): File? {
        if (videoUrl.isBlank()) return null
        if (!dir.exists()) dir.mkdirs()

        val safeHash = trackKey.hashCode().toUInt().toString(16)
        val tmpFile = File(dir, "active_$safeHash.tmp")

        val ext = runCatching {
            if (tmpFile.exists()) tmpFile.delete()

            fun appleReq(url: String): Request = Request.Builder()
                .url(url)
                .header("User-Agent", APPLE_CANVAS_UA)
                .header("Origin", "https://music.apple.com")
                .header("Referer", "https://music.apple.com/")
                .header("Accept", "*/*")
                .build()

            fun fetchText(url: String): String? = client.newCall(appleReq(url)).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }

            if (!videoUrl.contains(".m3u8", ignoreCase = true)) {
                client.newCall(appleReq(videoUrl)).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    val stream = resp.body?.byteStream() ?: return@runCatching null
                    tmpFile.outputStream().use { out -> stream.copyTo(out) }
                }
                return@runCatching "mp4"
            }

            var playlistUrl = videoUrl
            var playlistText = fetchText(playlistUrl) ?: return@runCatching null

            if (playlistText.contains("#EXT-X-STREAM-INF", ignoreCase = true)) {
                val lines = playlistText.lines()
                var bestUri: String? = null
                var bestArea = -1L
                var bestBw = -1L
                var i = 0
                while (i < lines.size) {
                    val line = lines[i].trim()
                    if (line.startsWith("#EXT-X-STREAM-INF", ignoreCase = true)) {
                        val res = CANVAS_RES_REGEX.find(line)
                        val area = if (res != null) {
                            (res.groupValues[1].toLongOrNull() ?: 0L) * (res.groupValues[2].toLongOrNull() ?: 0L)
                        } else 0L
                        val bw = CANVAS_BW_REGEX.find(line)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                        var nextUri: String? = null
                        var j = i + 1
                        while (j < lines.size) {
                            val cand = lines[j].trim()
                            if (cand.isNotEmpty() && !cand.startsWith("#")) {
                                nextUri = cand
                                break
                            }
                            j++
                        }
                        if (!nextUri.isNullOrBlank() && (area > bestArea || (area == bestArea && bw > bestBw))) {
                            bestArea = area
                            bestBw = bw
                            bestUri = nextUri
                        }
                        i = j
                    } else {
                        i++
                    }
                }
                if (!bestUri.isNullOrBlank()) {
                    playlistUrl = URI(playlistUrl).resolve(bestUri).toString()
                    playlistText = fetchText(playlistUrl) ?: return@runCatching null
                }
            }

            val keyLine = playlistText.lines().firstOrNull { it.trim().startsWith("#EXT-X-KEY", ignoreCase = true) }
            if (keyLine != null && !keyLine.contains("METHOD=NONE", ignoreCase = true)) {
                return@runCatching null
            }

            val baseUri = URI(playlistUrl)
            val partUrls = mutableListOf<String>()
            var isFmp4 = false
            for (rawLine in playlistText.lines()) {
                val line = rawLine.trim()
                if (line.startsWith("#EXT-X-MAP:", ignoreCase = true)) {
                    val mapPath = CANVAS_MAP_URI_REGEX.find(line)?.groupValues?.getOrNull(1)
                    if (!mapPath.isNullOrBlank()) {
                        isFmp4 = true
                        partUrls.add(baseUri.resolve(mapPath).toString())
                    }
                } else if (line.isNotEmpty() && !line.startsWith("#")) {
                    val absUrl = baseUri.resolve(line).toString()
                    if (absUrl.contains(".mp4", ignoreCase = true) || absUrl.contains(".m4s", ignoreCase = true)) {
                        isFmp4 = true
                    }
                    partUrls.add(absUrl)
                }
            }
            if (partUrls.isEmpty()) return@runCatching null

            tmpFile.outputStream().use { out ->
                for (partUrl in partUrls) {
                    val ok = client.newCall(appleReq(partUrl)).execute().use { resp ->
                        if (!resp.isSuccessful) return@use false
                        val stream = resp.body?.byteStream() ?: return@use false
                        stream.copyTo(out)
                        true
                    }
                    if (!ok) return@runCatching null
                }
                out.flush()
            }
            if (isFmp4) "mp4" else "ts"
        }.getOrNull()

        if (ext == null || !tmpFile.exists() || tmpFile.length() < MIN_CANVAS_BYTES) {
            runCatching { tmpFile.delete() }
            return null
        }

        val target = File(dir, "active_$safeHash.$ext")
        if (target.exists()) target.delete()
        if (!tmpFile.renameTo(target)) {
            tmpFile.copyTo(target, overwrite = true)
            tmpFile.delete()
        }
        return target
    }

    companion object {
        private const val HIT_TTL_MS = 30L * 60L * 1000L
        private const val MISS_TTL_MS = 30L * 1000L
        private const val MIN_CANVAS_BYTES = 4096L
        private const val APPLE_CANVAS_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
        private val CANVAS_RES_REGEX = Regex("""RESOLUTION=\s*(\d+)x(\d+)""", RegexOption.IGNORE_CASE)
        private val CANVAS_BW_REGEX = Regex("""BANDWIDTH=(\d+)""", RegexOption.IGNORE_CASE)
        private val CANVAS_MAP_URI_REGEX = Regex("""URI="([^"]+)"""")
    }
}
