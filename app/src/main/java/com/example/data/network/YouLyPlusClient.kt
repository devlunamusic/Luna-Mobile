package com.example.data.network

import com.example.data.model.LyricLine
import com.example.data.model.LyricWord
import com.example.data.model.LyricsData
import com.example.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Client for YouLy+ / LyricsPlus v2 lyrics API (word- and line-synced lyrics across
 * Apple Music, LyricsPlus, Musixmatch, and Spotify sources without API keys).
 */
class YouLyPlusClient(
    private val httpClient: OkHttpClient,
) {
    private val mirrorBaseUrls = listOf(
        "https://lyricsplus.prjktla.workers.dev",
        "https://lyricsplus.atomix.one",
        "https://lyricsplus-seven.vercel.app",
    )
    private val userAgent = "LunaMusic/1.0 (Android)"

    suspend fun fetchLyrics(track: Track): Result<LyricsData> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanArtist = track.artist
                .split(",", "&", "feat.", "ft.", "•")
                .firstOrNull()
                ?.trim()
                .orEmpty()
            val cleanTitle = track.title
                .replace(Regex("\\s*\\((?:Official|Lyrics|Audio|Visualizer|Video|HD|4K)[^)]*\\)", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s*\\[(?:Official|Lyrics|Audio|Visualizer|Video|HD|4K)[^]]*\\]", RegexOption.IGNORE_CASE), "")
                .trim()
            val durationSec = (track.durationMs / 1000L).toInt()

            val query = buildString {
                append("title=").append(enc(cleanTitle.ifBlank { track.title }))
                if (cleanArtist.isNotBlank()) {
                    append("&artist=").append(enc(cleanArtist))
                }
                if (!track.album.isNullOrBlank()) {
                    append("&album=").append(enc(track.album))
                }
                if (durationSec > 10) {
                    append("&duration=").append(durationSec)
                }
                append("&source=apple,lyricsplus,musixmatch,spotify")
            }

            for (baseUrl in mirrorBaseUrls) {
                val url = "$baseUrl/v2/lyrics/get?$query"
                val rawBody = runCatching { fetchRaw(url) }.getOrNull() ?: continue
                val parsed = parseResponse(track.id, rawBody)
                if (parsed != null && (parsed.syncedLines.isNotEmpty() || !parsed.plainText.isNullOrBlank())) {
                    return@runCatching parsed
                }
            }

            LyricsData(trackId = track.id, providerName = "YouLyPlus")
        }
    }

    private fun fetchRaw(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "application/json")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            return resp.body?.string()?.takeIf { it.isNotBlank() }
        }
    }

    private fun parseResponse(trackId: String, rawBody: String): LyricsData? {
        return runCatching {
            val root = JSONObject(rawBody)
            val type = root.optString("type").trim()
            val arr = root.optJSONArray("lyrics") ?: return@runCatching null
            if (arr.length() == 0) return@runCatching null

            val isStatic = type.equals("Static", ignoreCase = true)
            if (isStatic) {
                val plain = buildString {
                    for (i in 0 until arr.length()) {
                        val line = arr.optJSONObject(i)?.optString("text")?.trim().orEmpty()
                        if (line.isNotEmpty()) {
                            if (isNotEmpty()) append('\n')
                            append(line)
                        }
                    }
                }.ifBlank { null }
                return@runCatching plain?.let {
                    LyricsData(
                        trackId = trackId,
                        plainText = it,
                        isSynced = false,
                        providerName = "YouLyPlus",
                    )
                }
            }

            val lines = mutableListOf<LyricLine>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val lineTime = obj.optLong("time", -1L).coerceAtLeast(0L)
                val lineDuration = obj.optLong("duration", 0L).coerceAtLeast(0L)
                val lineEnd = if (lineDuration > 0L) lineTime + lineDuration else null

                val words = mutableListOf<LyricWord>()
                val syllabus = obj.optJSONArray("syllabus")
                if (syllabus != null && syllabus.length() > 0) {
                    for (j in 0 until syllabus.length()) {
                        val sObj = syllabus.optJSONObject(j) ?: continue
                        val wText = sObj.optString("text")
                        if (wText.isEmpty()) continue
                        val wTime = sObj.optLong("time", lineTime).coerceAtLeast(0L)
                        val wDur = sObj.optLong("duration", 0L).coerceAtLeast(0L)
                        val wEnd = (wTime + wDur).coerceAtLeast(wTime + 1L)
                        words.add(
                            LyricWord(
                                timestampMs = wTime,
                                endMs = wEnd,
                                text = wText,
                            ),
                        )
                    }
                }

                val text = obj.optString("text").trim().ifBlank {
                    words.joinToString(separator = "") { it.text }.trim()
                }
                if (text.isEmpty()) continue

                lines.add(
                    LyricLine(
                        timestampMs = lineTime,
                        text = text,
                        endMs = lineEnd,
                        words = if (words.size > 1) words else emptyList(),
                    ),
                )
            }

            if (lines.isEmpty()) return@runCatching null
            LyricsData(
                trackId = trackId,
                syncedLines = lines.sortedBy { it.timestampMs },
                isSynced = true,
                providerName = "YouLyPlus",
            )
        }.getOrNull()
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
}
