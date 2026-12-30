package com.example.data.network

import com.example.data.model.LyricLine
import com.example.data.model.LyricsData
import com.example.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

class LrclibClient(
    private val httpClient: OkHttpClient,
) {
    private val baseUrl = "https://lrclib.net/api"
    private val userAgent = "LunaMusic/1.0 (Android)"

    suspend fun fetchLyrics(track: Track): Result<LyricsData> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanArtist = track.artist.split(",", "&", "feat.", "ft.").firstOrNull()?.trim().orEmpty()
            val cleanTitle = track.title
                .replace(Regex("\\s*\\((?:Official|Lyrics|Audio|Visualizer|Video)[^)]*\\)", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s*\\[(?:Official|Lyrics|Audio|Visualizer|Video)[^]]*\\]", RegexOption.IGNORE_CASE), "")
                .trim()

            // 1. Exact get request
            val durationSec = (track.durationMs / 1000L).toInt()
            val getParams = buildString {
                append("track_name=").append(enc(cleanTitle))
                append("&artist_name=").append(enc(cleanArtist))
                if (!track.album.isNullOrBlank()) {
                    append("&album_name=").append(enc(track.album))
                }
                if (durationSec > 10) {
                    append("&duration=").append(durationSec)
                }
            }

            val exact = runCatching { fetchJsonObject("$baseUrl/get?$getParams") }.getOrNull()
            if (exact != null) {
                val parsed = parseLyricsObject(track.id, exact)
                if (parsed.syncedLines.isNotEmpty() || !parsed.plainText.isNullOrBlank()) {
                    return@runCatching parsed
                }
            }

            // 2. Fallback search endpoint
            val query = "$cleanTitle $cleanArtist".trim()
            val searchArr = runCatching { fetchJsonArray("$baseUrl/search?q=${enc(query)}") }.getOrNull()
            if (searchArr != null && searchArr.length() > 0) {
                // Prefer synced lyrics closest to duration
                var bestObj: JSONObject? = null
                var bestScore = Int.MIN_VALUE
                for (i in 0 until searchArr.length()) {
                    val item = searchArr.optJSONObject(i) ?: continue
                    val hasSynced = !item.optString("syncedLyrics").isNullOrBlank()
                    val hasPlain = !item.optString("plainLyrics").isNullOrBlank()
                    if (!hasSynced && !hasPlain) continue
                    val itemDur = item.optDouble("duration", 0.0).toInt()
                    val durPenalty = if (durationSec > 0 && itemDur > 0) kotlin.math.abs(durationSec - itemDur) else 10
                    val score = (if (hasSynced) 1000 else 100) - durPenalty
                    if (score > bestScore) {
                        bestScore = score
                        bestObj = item
                    }
                }
                if (bestObj != null) {
                    return@runCatching parseLyricsObject(track.id, bestObj)
                }
            }

            LyricsData(trackId = track.id)
        }
    }

    private fun parseLyricsObject(trackId: String, obj: JSONObject): LyricsData {
        val syncedRaw = obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
        val plainRaw = obj.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
        val parsedLines = if (syncedRaw != null) parseLrc(syncedRaw) else emptyList()
        return LyricsData(
            trackId = trackId,
            syncedLines = parsedLines,
            plainText = plainRaw,
            isSynced = parsedLines.isNotEmpty(),
            providerName = "LRCLIB",
        )
    }

    private fun parseLrc(raw: String): List<LyricLine> {
        val lineRegex = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?]")
        val wordRegex = Regex("<(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?>")
        val lines = mutableListOf<LyricLine>()
        raw.lineSequence().forEach { line ->
            val matches = lineRegex.findAll(line).toList()
            if (matches.isEmpty()) return@forEach
            val body = line.replace(lineRegex, "").trim()
            if (body.isEmpty()) return@forEach

            val wordMatches = wordRegex.findAll(body).toList()
            val cleanText = body.replace(wordRegex, "").replace(Regex("\\s+"), " ").trim()
            if (cleanText.isEmpty()) return@forEach

            val parsedWords = if (wordMatches.isNotEmpty()) {
                val words = mutableListOf<com.example.data.model.LyricWord>()
                for (i in wordMatches.indices) {
                    val m = wordMatches[i]
                    val startMs = toMillis(m.groupValues[1], m.groupValues[2], m.groupValues[3])
                    val nextStartIndex = if (i + 1 < wordMatches.size) wordMatches[i + 1].range.first else body.length
                    val token = body.substring(m.range.last + 1, nextStartIndex)
                    val endMs = if (i + 1 < wordMatches.size) {
                        val nm = wordMatches[i + 1]
                        toMillis(nm.groupValues[1], nm.groupValues[2], nm.groupValues[3])
                    } else {
                        startMs + 450L
                    }
                    if (token.isNotEmpty()) {
                        words.add(
                            com.example.data.model.LyricWord(
                                timestampMs = startMs,
                                endMs = endMs.coerceAtLeast(startMs + 60L),
                                text = token,
                            ),
                        )
                    }
                }
                words
            } else {
                emptyList()
            }

            matches.forEach { m ->
                val timestamp = toMillis(m.groupValues[1], m.groupValues[2], m.groupValues[3])
                lines.add(
                    LyricLine(
                        timestampMs = timestamp,
                        text = cleanText,
                        words = parsedWords,
                    ),
                )
            }
        }
        val sorted = lines.sortedBy { it.timestampMs }
        return sorted.mapIndexed { idx, line ->
            val nextStart = sorted.getOrNull(idx + 1)?.timestampMs ?: (line.timestampMs + 3500L)
            line.copy(endMs = nextStart.coerceAtLeast(line.timestampMs + 350L))
        }
    }

    private fun toMillis(minStr: String, secStr: String, fracRaw: String): Long {
        val min = minStr.toLongOrNull() ?: 0L
        val sec = secStr.toLongOrNull() ?: 0L
        val ms = when (fracRaw.length) {
            1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
            2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
            3 -> fracRaw.toLongOrNull() ?: 0L
            else -> 0L
        }
        return (min * 60 + sec) * 1000L + ms
    }

    private fun fetchJsonObject(url: String): JSONObject? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return null
            return JSONObject(body)
        }
    }

    private fun fetchJsonArray(url: String): JSONArray? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return null
            return JSONArray(body)
        }
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
}
