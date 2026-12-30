package com.example.data.network

import android.util.Xml
import com.example.data.model.LyricLine
import com.example.data.model.LyricWord
import com.example.data.model.LyricsData
import com.example.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.URLEncoder

/**
 * Client for Better Lyrics (free YouTube Music TTML word- & line-synced lyrics API).
 * Endpoint: https://lyrics-api.boidu.dev/getLyrics
 */
class BetterLyricsClient(
    private val httpClient: OkHttpClient,
) {
    private val baseUrl = "https://lyrics-api.boidu.dev"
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

            val candidateUrls = buildList {
                val baseParams = buildString {
                    append("s=").append(enc(cleanTitle))
                    if (cleanArtist.isNotBlank()) {
                        append("&a=").append(enc(cleanArtist))
                    }
                    if (durationSec > 10) {
                        append("&d=").append(durationSec)
                    }
                }
                add("$baseUrl/getLyrics?$baseParams")
                add("$baseUrl/ttml/getLyrics?$baseParams")
                if (cleanArtist.isNotBlank() && cleanArtist != track.artist.trim()) {
                    val altParams = "s=${enc(cleanTitle)}&a=${enc(track.artist.trim())}"
                    add("$baseUrl/getLyrics?$altParams")
                }
            }

            for (url in candidateUrls) {
                val rawBody = runCatching { fetchRaw(url) }.getOrNull() ?: continue
                val parsed = parseResponse(track.id, rawBody)
                if (parsed.syncedLines.isNotEmpty() || !parsed.plainText.isNullOrBlank()) {
                    return@runCatching parsed
                }
            }

            LyricsData(
                trackId = track.id,
                providerName = "Better Lyrics",
            )
        }
    }

    private fun parseResponse(trackId: String, rawBody: String): LyricsData {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty()) {
            return LyricsData(trackId = trackId, providerName = "Better Lyrics")
        }

        val ttmlPayload: String? = if (trimmed.startsWith("{")) {
            val obj = runCatching { JSONObject(trimmed) }.getOrNull()
            val directTtml = obj?.optString("ttml")?.takeIf { it.isNotBlank() && it != "null" }
                ?: obj?.optString("lyrics")?.takeIf { it.contains("<tt", ignoreCase = true) || it.contains("<p", ignoreCase = true) }
            if (!directTtml.isNullOrBlank()) {
                directTtml
            } else {
                val plain = obj?.optString("lyrics")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: obj?.optString("plainLyrics")?.takeIf { it.isNotBlank() && it != "null" }
                if (!plain.isNullOrBlank()) {
                    return LyricsData(
                        trackId = trackId,
                        plainText = plain,
                        isSynced = false,
                        providerName = "Better Lyrics",
                    )
                }
                null
            }
        } else if (trimmed.contains("<tt", ignoreCase = true) || trimmed.contains("<p", ignoreCase = true)) {
            trimmed
        } else {
            null
        }

        if (ttmlPayload.isNullOrBlank()) {
            return LyricsData(trackId = trackId, providerName = "Better Lyrics")
        }

        val lines = parseTtml(ttmlPayload)
        val plainJoined = lines.joinToString("\n") { it.text }.takeIf { it.isNotBlank() }
        return LyricsData(
            trackId = trackId,
            syncedLines = lines,
            plainText = plainJoined,
            isSynced = lines.any { it.timestampMs >= 0L } && lines.isNotEmpty(),
            providerName = "Better Lyrics",
        )
    }

    private fun parseTtml(ttml: String): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(ttml))

        var inParagraph = false
        var pBeginMs = 0L
        var pEndMs: Long? = null
        val pText = StringBuilder()
        val pWords = mutableListOf<LyricWord>()

        var inWordSpan = false
        var spanBeginMs: Long? = null
        var spanEndMs: Long? = null
        val spanText = StringBuilder()

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tagName = parser.name?.substringAfter(':')?.lowercase().orEmpty()
                    if (tagName == "p") {
                        inParagraph = true
                        pBeginMs = parseTtmlTimeMs(parser.getAttributeValue(null, "begin")) ?: 0L
                        pEndMs = parseTtmlTimeMs(parser.getAttributeValue(null, "end"))
                        pText.clear()
                        pWords.clear()
                    } else if (tagName == "span" && inParagraph) {
                        val role = parser.getAttributeValue(null, "ttm:role")?.lowercase().orEmpty()
                        // Skip metadata/translation sub-spans if tagged explicitly as non-lyric background annotations unless main text
                        val begin = parseTtmlTimeMs(parser.getAttributeValue(null, "begin"))
                        val end = parseTtmlTimeMs(parser.getAttributeValue(null, "end"))
                        if (begin != null && role != "x-translation" && role != "x-roman") {
                            inWordSpan = true
                            spanBeginMs = begin
                            spanEndMs = end
                            spanText.clear()
                        } else if (role == "x-translation" || role == "x-roman") {
                            inWordSpan = true
                            spanBeginMs = -1L
                            spanEndMs = null
                            spanText.clear()
                        }
                    } else if (tagName == "br" && inParagraph) {
                        pText.append(' ')
                    }
                }

                XmlPullParser.TEXT -> {
                    val txt = parser.text.orEmpty()
                    if (inWordSpan) {
                        if (spanBeginMs != -1L) {
                            spanText.append(txt)
                        }
                    } else if (inParagraph) {
                        if (txt.any { it.isWhitespace() } && pWords.isNotEmpty()) {
                            val last = pWords.last()
                            if (!last.text.endsWith(" ")) {
                                pWords[pWords.lastIndex] = last.copy(text = "${last.text} ")
                            }
                        }
                        pText.append(txt)
                    }
                }

                XmlPullParser.END_TAG -> {
                    val tagName = parser.name?.substringAfter(':')?.lowercase().orEmpty()
                    if (tagName == "span" && inWordSpan) {
                        if (spanBeginMs != null && spanBeginMs!! >= 0L) {
                            val token = spanText.toString()
                            if (token.isNotEmpty()) {
                                val start = spanBeginMs!!
                                val end = (spanEndMs ?: (start + 350L)).coerceAtLeast(start + 40L)
                                pWords.add(
                                    LyricWord(
                                        timestampMs = start,
                                        endMs = end,
                                        text = token,
                                    ),
                                )
                                pText.append(token)
                            }
                        }
                        inWordSpan = false
                        spanBeginMs = null
                        spanEndMs = null
                        spanText.clear()
                    } else if (tagName == "p" && inParagraph) {
                        inParagraph = false
                        val normalizedWords = normalizeParagraphWords(pWords)
                        val lineText = pText.toString().replace(Regex("\\s+"), " ").trim()
                        if (lineText.isNotEmpty()) {
                            val resolvedStart = normalizedWords.firstOrNull()?.timestampMs ?: pBeginMs
                            val resolvedEnd = pEndMs ?: normalizedWords.lastOrNull()?.endMs
                            lines.add(
                                LyricLine(
                                    timestampMs = resolvedStart.coerceAtLeast(0L),
                                    text = lineText,
                                    endMs = resolvedEnd,
                                    words = normalizedWords,
                                ),
                            )
                        }
                    }
                }
            }
            eventType = parser.next()
        }

        // Fill missing line endMs using next line start
        val sorted = lines.sortedBy { it.timestampMs }
        return sorted.mapIndexed { idx, line ->
            val nextStart = sorted.getOrNull(idx + 1)?.timestampMs
            val fixedEnd = line.endMs ?: nextStart ?: (line.timestampMs + 3500L)
            line.copy(endMs = fixedEnd.coerceAtLeast(line.timestampMs + 250L))
        }
    }

    /**
     * Normalizes whitespace inside TTML tokens while preserving explicit single-space
     * boundaries between words so intra-word syllables stay joined without fake spaces.
     */
    private fun normalizeParagraphWords(rawWords: List<LyricWord>): List<LyricWord> {
        if (rawWords.isEmpty()) return emptyList()
        val result = ArrayList<LyricWord>(rawWords.size)
        rawWords.forEachIndexed { idx, w ->
            val cleaned = w.text.replace(Regex("\\s+"), " ")
            if (cleaned.isBlank()) {
                if (result.isNotEmpty() && !result.last().text.endsWith(" ")) {
                    result[result.lastIndex] = result.last().copy(text = "${result.last().text} ")
                }
                return@forEachIndexed
            }
            val token = if (idx == rawWords.lastIndex) cleaned.trimEnd() else cleaned
            result.add(w.copy(text = token))
        }
        return result
    }

    private fun parseTtmlTimeMs(raw: String?): Long? {
        val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (value.endsWith("ms", ignoreCase = true)) {
            return value.dropLast(2).toDoubleOrNull()?.toLong()
        }
        if (value.endsWith("s", ignoreCase = true)) {
            return value.dropLast(1).toDoubleOrNull()?.times(1000.0)?.toLong()
        }
        val parts = value.split(":")
        return when (parts.size) {
            1 -> parts[0].toDoubleOrNull()?.times(1000.0)?.toLong()
            2 -> {
                val mins = parts[0].toLongOrNull() ?: return null
                val secs = parts[1].toDoubleOrNull() ?: return null
                mins * 60_000L + (secs * 1000.0).toLong()
            }
            3 -> {
                val hrs = parts[0].toLongOrNull() ?: return null
                val mins = parts[1].toLongOrNull() ?: return null
                val secs = parts[2].toDoubleOrNull() ?: return null
                hrs * 3_600_000L + mins * 60_000L + (secs * 1000.0).toLong()
            }
            else -> null
        }
    }

    private fun fetchRaw(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            return resp.body?.string()?.takeIf { it.isNotBlank() }
        }
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
}
