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
 * Manages offline sidecar files (artwork image + full synced/plain lyrics JSON)
 * alongside downloaded audio tracks inside app-private storage.
 */
class OfflineMediaStore(
    val downloadsDir: File,
) {
    init {
        if (!downloadsDir.exists()) downloadsDir.mkdirs()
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

    fun deleteAudioOnly(trackId: String) {
        val base = safeId(trackId)
        AUDIO_EXTENSIONS.forEach { ext ->
            runCatching { File(downloadsDir, "$base.$ext").delete() }
        }
        runCatching { File(downloadsDir, "$base.download.tmp").delete() }
    }

    /**
     * Deletes ONLY audio track files and incomplete download temps in [downloadsDir],
     * leaving artwork images and lyrics sidecars completely intact.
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
     * artwork sidecar(s), synced/plain lyrics JSON, and temp files.
     */
    fun deleteAllForTrack(trackId: String, artworkUri: String? = null) {
        deleteAudioOnly(trackId)
        deleteSidecars(trackId, artworkUri)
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
    }
}
