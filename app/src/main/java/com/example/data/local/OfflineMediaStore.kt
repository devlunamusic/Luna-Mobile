package com.example.data.local

import com.example.data.model.LyricLine
import com.example.data.model.LyricWord
import com.example.data.model.LyricsData
import com.example.data.network.InnerTubeClient
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Manages offline sidecar files (artwork image + full synced/plain lyrics JSON + Apple Music Canvas)
 * alongside downloaded audio tracks inside app-private storage.
 */
class OfflineMediaStore(
    val downloadsDir: File,
) {
    val canvasCacheDir: File = File(downloadsDir.parentFile ?: downloadsDir, "canvas_cache")

    init {
        if (!downloadsDir.exists()) downloadsDir.mkdirs()
        if (!canvasCacheDir.exists()) canvasCacheDir.mkdirs()
    }

    private fun safeId(trackId: String): String =
        trackId.replace(Regex("[^A-Za-z0-9_-]"), "_")

    fun lyricsFile(trackId: String): File =
        File(downloadsDir, "${safeId(trackId)}.lyrics.json")

    fun findArtworkFile(trackId: String): File? {
        val base = safeId(trackId)
        for (ext in ARTWORK_EXTENSIONS) {
            val f = File(downloadsDir, "$base.$ext")
            if (f.exists() && f.length() >= 512L) return f
        }
        return null
    }

    fun findCanvasFile(trackId: String): File? {
        val base = safeId(trackId)
        for (ext in CANVAS_EXTENSIONS) {
            val f = File(canvasCacheDir, "$base.$ext")
            if (f.exists() && f.length() >= MIN_CANVAS_BYTES) return f
        }
        return null
    }

    fun saveLyrics(trackId: String, data: LyricsData): Boolean {
        val hasContent = data.syncedLines.isNotEmpty() || !data.plainText.isNullOrBlank()
        if (!hasContent) return false
        return runCatching {
            val linesArr = JSONArray()
            data.syncedLines.forEach { line ->
                val obj = JSONObject()
                    .put("t", line.timestampMs)
                    .put("x", line.text)
                if (line.endMs != null) {
                    obj.put("e", line.endMs)
                }
                if (line.words.isNotEmpty()) {
                    val wordsArr = JSONArray()
                    line.words.forEach { w ->
                        wordsArr.put(
                            JSONObject()
                                .put("t", w.timestampMs)
                                .put("e", w.endMs)
                                .put("x", w.text),
                        )
                    }
                    obj.put("w", wordsArr)
                }
                linesArr.put(obj)
            }
            val root = JSONObject()
                .put("trackId", data.trackId)
                .put("providerName", data.providerName)
                .put("isSynced", data.isSynced)
                .put("plainText", data.plainText ?: JSONObject.NULL)
                .put("syncedLines", linesArr)

            val target = lyricsFile(trackId)
            val tmp = File(downloadsDir, "${safeId(trackId)}.lyrics.tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            true
        }.getOrDefault(false)
    }

    fun loadLyrics(trackId: String): LyricsData? {
        val file = lyricsFile(trackId)
        if (!file.exists() || file.length() == 0L) return null
        return runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val linesArr = root.optJSONArray("syncedLines") ?: JSONArray()
            val lines = buildList {
                for (i in 0 until linesArr.length()) {
                    val obj = linesArr.optJSONObject(i) ?: continue
                    val wordsArr = obj.optJSONArray("w")
                    val words = if (wordsArr != null) {
                        buildList {
                            for (j in 0 until wordsArr.length()) {
                                val w = wordsArr.optJSONObject(j) ?: continue
                                add(
                                    LyricWord(
                                        timestampMs = w.optLong("t", 0L),
                                        endMs = w.optLong("e", 0L),
                                        text = w.optString("x"),
                                    ),
                                )
                            }
                        }
                    } else {
                        emptyList()
                    }
                    add(
                        LyricLine(
                            timestampMs = obj.optLong("t", 0L),
                            text = obj.optString("x"),
                            endMs = if (obj.has("e") && !obj.isNull("e")) obj.optLong("e") else null,
                            words = words,
                        ),
                    )
                }
            }
            val plain = if (root.isNull("plainText")) null else root.optString("plainText").takeIf { it.isNotBlank() }
            if (lines.isEmpty() && plain.isNullOrBlank()) return null
            LyricsData(
                trackId = root.optString("trackId", trackId),
                syncedLines = lines,
                plainText = plain,
                isSynced = root.optBoolean("isSynced", lines.isNotEmpty()),
                providerName = root.optString("providerName", "Offline").ifBlank { "Offline" },
            )
        }.getOrNull()
    }

    fun downloadArtwork(
        trackId: String,
        thumbnailUrl: String,
        httpClient: OkHttpClient,
    ): File? {
        if (thumbnailUrl.isBlank()) return null
        if (thumbnailUrl.startsWith("file://")) {
            val existing = File(thumbnailUrl.removePrefix("file://"))
            return existing.takeIf { it.exists() && it.length() >= 512L }
        }
        val upgraded = InnerTubeClient.upgradeArtworkUrl(thumbnailUrl)
        return runCatching {
            val req = Request.Builder()
                .url(upgraded)
                .header("Accept", "image/*")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                if (contentType.startsWith("text/") || contentType.contains("json")) return@use null
                val ext = when {
                    contentType.contains("png") -> "png"
                    contentType.contains("webp") -> "webp"
                    else -> "jpg"
                }
                val bytes = resp.body?.bytes() ?: return@use null
                if (bytes.size < 512) return@use null
                val base = safeId(trackId)
                ARTWORK_EXTENSIONS.forEach { oldExt ->
                    if (oldExt != ext) File(downloadsDir, "$base.$oldExt").delete()
                }
                val target = File(downloadsDir, "$base.$ext")
                target.writeBytes(bytes)
                target
            }
        }.getOrNull()
    }

    /**
     * Downloads Apple Music Motion Artwork Canvas (highest-quality HLS variant or direct MP4)
     * into [canvasCacheDir] for offline playback. Never downloads YouTube music videos.
     */
    fun downloadCanvasMedia(
        trackId: String,
        videoUrl: String,
        httpClient: OkHttpClient,
        maxCanvasCacheMb: Int = 256,
        smartTrimmerEnabled: Boolean = true,
    ): File? {
        if (videoUrl.isBlank() || videoUrl.startsWith("file://")) {
            return findCanvasFile(trackId)
        }
        if (!canvasCacheDir.exists()) canvasCacheDir.mkdirs()

        val base = safeId(trackId)
        val tmpFile = File(canvasCacheDir, "$base.canvas.tmp")

        val resolvedExt = runCatching {
            if (tmpFile.exists()) tmpFile.delete()

            fun appleRequest(url: String): Request = Request.Builder()
                .url(url)
                .header("User-Agent", APPLE_CANVAS_UA)
                .header("Origin", "https://music.apple.com")
                .header("Referer", "https://music.apple.com/")
                .header("Accept", "*/*")
                .build()

            fun fetchText(url: String): String? = httpClient.newCall(appleRequest(url)).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }

            if (!videoUrl.contains(".m3u8", ignoreCase = true)) {
                httpClient.newCall(appleRequest(videoUrl)).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    val body = resp.body ?: return@runCatching null
                    tmpFile.outputStream().use { out -> body.byteStream().copyTo(out) }
                }
                return@runCatching "mp4"
            }

            var playlistUrl = videoUrl
            var playlistText = fetchText(playlistUrl) ?: return@runCatching null

            // Resolve master playlist to highest resolution/bitrate variant if needed
            if (playlistText.contains("#EXT-X-STREAM-INF", ignoreCase = true)) {
                val lines = playlistText.lines()
                var bestUri: String? = null
                var bestArea = -1L
                var bestBandwidth = -1L
                var i = 0
                while (i < lines.size) {
                    val line = lines[i].trim()
                    if (line.startsWith("#EXT-X-STREAM-INF", ignoreCase = true)) {
                        val res = CANVAS_RES_REGEX.find(line)
                        val area = if (res != null) {
                            (res.groupValues[1].toLongOrNull() ?: 0L) * (res.groupValues[2].toLongOrNull() ?: 0L)
                        } else {
                            0L
                        }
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
                        if (!nextUri.isNullOrBlank() && (area > bestArea || (area == bestArea && bw > bestBandwidth))) {
                            bestArea = area
                            bestBandwidth = bw
                            bestUri = nextUri
                        }
                        i = j
                    } else {
                        i++
                    }
                }
                if (!bestUri.isNullOrBlank()) {
                    playlistUrl = java.net.URI(playlistUrl).resolve(bestUri).toString()
                    playlistText = fetchText(playlistUrl) ?: return@runCatching null
                }
            }

            // Abort safely if encrypted
            val keyLine = playlistText.lines().firstOrNull { it.trim().startsWith("#EXT-X-KEY", ignoreCase = true) }
            if (keyLine != null && !keyLine.contains("METHOD=NONE", ignoreCase = true)) {
                return@runCatching null
            }

            val baseUri = java.net.URI(playlistUrl)
            val partUrls = mutableListOf<String>()
            var isFragmentedMp4 = false

            for (rawLine in playlistText.lines()) {
                val line = rawLine.trim()
                if (line.startsWith("#EXT-X-MAP:", ignoreCase = true)) {
                    val mapPath = CANVAS_MAP_URI_REGEX.find(line)?.groupValues?.getOrNull(1)
                    if (!mapPath.isNullOrBlank()) {
                        isFragmentedMp4 = true
                        partUrls.add(baseUri.resolve(mapPath).toString())
                    }
                } else if (line.isNotEmpty() && !line.startsWith("#")) {
                    val absUrl = baseUri.resolve(line).toString()
                    if (absUrl.contains(".mp4", ignoreCase = true) || absUrl.contains(".m4s", ignoreCase = true)) {
                        isFragmentedMp4 = true
                    }
                    partUrls.add(absUrl)
                }
            }

            if (partUrls.isEmpty()) return@runCatching null

            tmpFile.outputStream().use { out ->
                for (partUrl in partUrls) {
                    val ok = httpClient.newCall(appleRequest(partUrl)).execute().use { resp ->
                        if (!resp.isSuccessful) return@use false
                        val stream = resp.body?.byteStream() ?: return@use false
                        stream.copyTo(out)
                        true
                    }
                    if (!ok) return@runCatching null
                }
                out.flush()
            }

            if (isFragmentedMp4) "mp4" else "ts"
        }.getOrNull()

        if (resolvedExt == null || !tmpFile.exists() || tmpFile.length() < MIN_CANVAS_BYTES) {
            runCatching { tmpFile.delete() }
            return null
        }

        CANVAS_EXTENSIONS.forEach { oldExt ->
            if (oldExt != resolvedExt) File(canvasCacheDir, "$base.$oldExt").delete()
        }
        val target = File(canvasCacheDir, "$base.$resolvedExt")
        if (target.exists()) target.delete()
        if (!tmpFile.renameTo(target)) {
            tmpFile.copyTo(target, overwrite = true)
            tmpFile.delete()
        }
        target.setLastModified(System.currentTimeMillis())

        if (smartTrimmerEnabled) {
            pruneCanvasCache(maxCanvasCacheMb = maxCanvasCacheMb, protectedFile = target)
        }
        return target
    }

    fun pruneCanvasCache(maxCanvasCacheMb: Int, protectedFile: File? = null) {
        val maxBytes = maxCanvasCacheMb.coerceAtLeast(16) * 1024L * 1024L
        if (!canvasCacheDir.exists()) return
        runCatching {
            val files = canvasCacheDir.listFiles()?.filter { it.isFile && it.extension.lowercase() in CANVAS_EXTENSIONS }
                ?.sortedBy { it.lastModified() }
                .orEmpty()
            var total = files.sumOf { it.length().coerceAtLeast(0L) }
            for (file in files) {
                if (total <= maxBytes) break
                if (protectedFile != null && file.absolutePath == protectedFile.absolutePath) continue
                val size = file.length().coerceAtLeast(0L)
                if (file.delete()) {
                    total -= size
                }
            }
        }
    }

    fun deleteCanvas(trackId: String) {
        val base = safeId(trackId)
        CANVAS_EXTENSIONS.forEach { ext ->
            runCatching { File(canvasCacheDir, "$base.$ext").delete() }
        }
        runCatching { File(canvasCacheDir, "$base.canvas.tmp").delete() }
    }

    fun clearAllCanvases() {
        runCatching {
            canvasCacheDir.listFiles()?.forEach { it.deleteRecursively() }
        }
    }

    fun deleteAudioOnly(trackId: String) {
        val base = safeId(trackId)
        AUDIO_EXTENSIONS.forEach { ext ->
            runCatching { File(downloadsDir, "$base.$ext").delete() }
        }
        runCatching { File(downloadsDir, "$base.download.tmp").delete() }
    }

    /**
     * Deletes ONLY audio track files and incomplete download temps in [downloadsDir],
     * leaving artwork images, offline canvases, and lyrics sidecars completely intact.
     */
    fun deleteAudioOnlyForAll() {
        runCatching {
            downloadsDir.listFiles()?.forEach { file ->
                if (!file.isFile) return@forEach
                val name = file.name.lowercase()
                val ext = file.extension.lowercase()
                if (ext in AUDIO_EXTENSIONS || name.endsWith(".download.tmp")) {
                    runCatching { file.delete() }
                }
            }
        }
    }

    fun deleteSidecars(trackId: String, artworkUri: String? = null) {
        val base = safeId(trackId)
        runCatching { lyricsFile(trackId).delete() }
        runCatching { File(downloadsDir, "$base.lyrics.tmp").delete() }
        ARTWORK_EXTENSIONS.forEach { ext ->
            runCatching { File(downloadsDir, "$base.$ext").delete() }
        }
        if (!artworkUri.isNullOrBlank() && artworkUri.startsWith("file://")) {
            runCatching { File(artworkUri.removePrefix("file://")).delete() }
        }
    }

    /**
     * Removes every downloaded artifact belonging to [trackId]: audio file(s),
     * artwork sidecar(s), offline Canvas media, synced/plain lyrics JSON, and temp files.
     */
    fun deleteAllForTrack(trackId: String, artworkUri: String? = null) {
        deleteAudioOnly(trackId)
        deleteSidecars(trackId, artworkUri)
        deleteCanvas(trackId)
        val basePrefix = "${safeId(trackId)}."
        runCatching {
            downloadsDir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.startsWith(basePrefix)) {
                    runCatching { file.delete() }
                }
            }
        }
    }

    companion object {
        private val ARTWORK_EXTENSIONS = listOf("jpg", "png", "webp")
        private val AUDIO_EXTENSIONS = listOf("m4a", "mp4", "webm", "ogg", "opus", "mp3")
        private val CANVAS_EXTENSIONS = listOf("mp4", "ts")
        private const val MIN_CANVAS_BYTES = 4096L
        private const val APPLE_CANVAS_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
        private val CANVAS_RES_REGEX = Regex("""RESOLUTION=\s*(\d+)x(\d+)""", RegexOption.IGNORE_CASE)
        private val CANVAS_BW_REGEX = Regex("""BANDWIDTH=(\d+)""", RegexOption.IGNORE_CASE)
        private val CANVAS_MAP_URI_REGEX = Regex("""URI="([^"]+)"""")
    }
}
