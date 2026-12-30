package com.example.data.network

import com.example.data.model.CanvasMedia
import com.example.data.model.CanvasSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Fetches looping Apple Music Motion Artwork (HLS `.m3u8`) using a multi-strategy approach:
 * 1. Tokenless public lookup: iTunes Search API (`itunes.apple.com/search`, song + album) ->
 *    top matching album pages on `music.apple.com` -> extract `editorialVideo` / `amp-ambient-video` `.m3u8`.
 * 2. Fallback: `amp-api.music.apple.com/v1/catalog/us/albums/{id}?extend=editorialVideo` using
 *    either a user-supplied token override from Settings or a scraped public web-player JWT.
 */
class AppleMusicCanvasClient(
    baseHttpClient: OkHttpClient,
    private val tokenOverrideProvider: () -> String? = { null },
) {
    private val httpClient: OkHttpClient = baseHttpClient.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val tokenMutex = Mutex()

    @Volatile
    private var cachedAutoToken: String? = null

    @Volatile
    private var cachedAutoTokenFetchedAtMs: Long = 0L

    fun clearTokenCache() {
        cachedAutoToken = null
        cachedAutoTokenFetchedAtMs = 0L
    }

    suspend fun fetchCanvas(title: String, artist: String): CanvasMedia? = withContext(Dispatchers.IO) {
        val cleanTitle = cleanQueryText(title)
        val cleanArtist = primaryArtist(artist)
        if (cleanTitle.isBlank()) return@withContext null

        fun buildHighestQualityMedia(rawUrl: String): CanvasMedia {
            val bestUrl = resolveHighestQualityPlaylistUrl(rawUrl)
            return CanvasMedia(
                source = CanvasSource.APPLE_MUSIC,
                videoUrl = bestUrl,
                isHls = bestUrl.contains(".m3u8", ignoreCase = true),
            )
        }

        // 1. Find candidate matching albums via the free, no-auth iTunes Search API (songs + albums)
        val candidateAlbums = searchAlbumsViaItunes(cleanTitle, cleanArtist)

        // 2. Prefer user-provided token if explicitly set in Settings
        val overrideToken = tokenOverrideProvider()?.trim()?.removePrefix("Bearer ")?.trim()
            ?.takeIf { it.isNotBlank() }
        if (overrideToken != null && candidateAlbums.isNotEmpty()) {
            for (album in candidateAlbums) {
                val res = queryAmpApiAlbum(album.albumId, overrideToken)
                if (res.media != null) return@withContext buildHighestQualityMedia(res.media.videoUrl)
            }
        }

        // 3. Primary tokenless path: scrape public music.apple.com album HTML for mvod .m3u8
        for (album in candidateAlbums) {
            val scrapedUrl = scrapeMotionVideoFromAlbumPage(album.collectionViewUrl, album.albumId)
            if (!scrapedUrl.isNullOrBlank()) {
                return@withContext buildHighestQualityMedia(scrapedUrl)
            }
        }

        // 4. Fallback: amp-api with auto-fetched public web-player JWT
        val token = resolveToken(forceRefresh = false) ?: return@withContext null
        if (candidateAlbums.isNotEmpty()) {
            for (album in candidateAlbums) {
                val res = queryAmpApiAlbum(album.albumId, token)
                if (res.statusCode == 401 && overrideToken == null) {
                    val refreshed = resolveToken(forceRefresh = true) ?: return@withContext null
                    val retry = queryAmpApiAlbum(album.albumId, refreshed)
                    if (retry.media != null) return@withContext buildHighestQualityMedia(retry.media.videoUrl)
                    break
                }
                if (res.media != null) return@withContext buildHighestQualityMedia(res.media.videoUrl)
            }
        }

        val firstAttempt = queryCatalogMotionArtwork(cleanTitle, cleanArtist, token)
        if (firstAttempt.statusCode == 401 && overrideToken == null) {
            val refreshed = resolveToken(forceRefresh = true) ?: return@withContext null
            return@withContext queryCatalogMotionArtwork(cleanTitle, cleanArtist, refreshed).media
                ?.let { buildHighestQualityMedia(it.videoUrl) }
        }
        return@withContext firstAttempt.media?.let { buildHighestQualityMedia(it.videoUrl) }
    }

    /**
     * Fetches a master HLS `.m3u8` and picks the highest resolution/bitrate variant playlist
     * so Apple Music Canvas always streams and downloads at maximum visual quality immediately.
     */
    private fun resolveHighestQualityPlaylistUrl(masterUrl: String): String {
        if (!masterUrl.contains(".m3u8", ignoreCase = true)) return masterUrl
        val playlistBody = runCatching {
            val req = Request.Builder()
                .url(masterUrl)
                .header("User-Agent", WEB_USER_AGENT)
                .header("Origin", "https://music.apple.com")
                .header("Referer", "https://music.apple.com/")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        }.getOrNull() ?: return masterUrl

        if (!playlistBody.contains("#EXT-X-STREAM-INF", ignoreCase = true)) {
            return masterUrl
        }

        val lines = playlistBody.lines()
        var bestUri: String? = null
        var bestArea = -1L
        var bestBandwidth = -1L

        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            if (line.startsWith("#EXT-X-STREAM-INF", ignoreCase = true)) {
                val resMatch = RESOLUTION_REGEX.find(line)
                val area = if (resMatch != null) {
                    val w = resMatch.groupValues[1].toLongOrNull() ?: 0L
                    val h = resMatch.groupValues[2].toLongOrNull() ?: 0L
                    w * h
                } else {
                    0L
                }
                val bw = BANDWIDTH_REGEX.find(line)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L

                var nextUri: String? = null
                var j = i + 1
                while (j < lines.size) {
                    val candidate = lines[j].trim()
                    if (candidate.isNotEmpty() && !candidate.startsWith("#")) {
                        nextUri = candidate
                        break
                    }
                    j++
                }
                if (!nextUri.isNullOrBlank()) {
                    if (area > bestArea || (area == bestArea && bw > bestBandwidth)) {
                        bestArea = area
                        bestBandwidth = bw
                        bestUri = nextUri
                    }
                }
                i = j
            } else {
                i++
            }
        }

        val picked = bestUri ?: return masterUrl
        return runCatching { java.net.URI(masterUrl).resolve(picked).toString() }.getOrDefault(masterUrl)
    }

    private data class AlbumCandidate(
        val albumId: String,
        val collectionViewUrl: String?,
        val score: Int,
    )

    private data class LookupOutcome(val media: CanvasMedia?, val statusCode: Int)

    private fun searchAlbumsViaItunes(title: String, artist: String): List<AlbumCandidate> {
        val rawTerm = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" ")
        val term = URLEncoder.encode(rawTerm, "UTF-8")
        val scored = mutableListOf<AlbumCandidate>()

        val songUrl = "https://itunes.apple.com/search?term=$term&entity=song&limit=12&country=US"
        parseItunesSearch(songUrl, title, artist, isAlbumEntity = false, out = scored)

        if (scored.size < 2 && artist.isNotBlank()) {
            val artistTerm = URLEncoder.encode("$title $artist album", "UTF-8")
            val albumUrl = "https://itunes.apple.com/search?term=$artistTerm&entity=album&limit=6&country=US"
            parseItunesSearch(albumUrl, title, artist, isAlbumEntity = true, out = scored)
        }

        return scored
            .sortedByDescending { it.score }
            .distinctBy { it.albumId }
            .take(4)
    }

    private fun parseItunesSearch(
        url: String,
        title: String,
        artist: String,
        isAlbumEntity: Boolean,
        out: MutableList<AlbumCandidate>,
    ) {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", WEB_USER_AGENT)
            .header("Accept", "application/json")
            .build()

        val json = runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return
                resp.body?.string().orEmpty()
            }
        }.getOrNull() ?: return

        runCatching {
            val results = JSONObject(json).optJSONArray("results") ?: return
            val normTargetTitle = normalize(title)
            val normTargetArtist = normalize(artist)

            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val collectionId = item.optLong("collectionId", 0L)
                if (collectionId <= 0L) continue
                val itemName = normalize(
                    if (isAlbumEntity) item.optString("collectionName") else item.optString("trackName"),
                )
                val artistName = normalize(item.optString("artistName"))

                val titleScore = when {
                    isAlbumEntity -> 32
                    itemName == normTargetTitle -> 60
                    normTargetTitle.isNotBlank() && (itemName.contains(normTargetTitle) || normTargetTitle.contains(itemName)) -> 40
                    sharesMostWords(normTargetTitle, itemName) -> 28
                    else -> 0
                }
                val artistScore = when {
                    normTargetArtist.isBlank() -> 15
                    artistName == normTargetArtist -> 40
                    artistName.contains(normTargetArtist) || normTargetArtist.contains(artistName) -> 26
                    sharesMostWords(normTargetArtist, artistName) -> 18
                    else -> 0
                }

                if (titleScore >= 28 && artistScore >= 15) {
                    val colUrl = item.optString("collectionViewUrl").takeIf { it.startsWith("http") }
                        ?.substringBefore("?")
                    val isSingle = item.optString("collectionName").contains("Single", ignoreCase = true)
                    val albumBonus = if (isSingle) 0 else 8
                    out.add(
                        AlbumCandidate(
                            albumId = collectionId.toString(),
                            collectionViewUrl = colUrl,
                            score = titleScore + artistScore + albumBonus,
                        ),
                    )
                }
            }
        }
    }

    private fun scrapeMotionVideoFromAlbumPage(collectionViewUrl: String?, albumId: String): String? {
        val pageUrl = collectionViewUrl
            ?.replace("https://itunes.apple.com/", "https://music.apple.com/")
            ?: "https://music.apple.com/us/album/$albumId"

        val req = Request.Builder()
            .url(pageUrl)
            .header("User-Agent", WEB_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()

        val rawHtml = runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string().orEmpty()
            }
        }.getOrNull() ?: return null

        if (rawHtml.isBlank()) return null
        val unescaped = rawHtml
            .replace("\\/", "/")
            .replace("\\u0026", "&")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")

        // 1. Scan 1800-char window after each editorialVideo key (handles nested previewFrame objects!)
        val keyedOrder = listOf(
            "motionSquareVideo1x1",
            "motionDetailSquare",
            "motionTallVideo3x4",
            "motionDetailTall",
        )
        for (key in keyedOrder) {
            val token = "\"$key\""
            var searchFrom = 0
            while (true) {
                val idx = unescaped.indexOf(token, startIndex = searchFrom)
                if (idx < 0) break
                val windowEnd = minOf(idx + 1800, unescaped.length)
                val window = unescaped.substring(idx, windowEnd)
                VIDEO_URL_IN_WINDOW_REGEX.find(window)?.groupValues?.getOrNull(1)
                    ?.takeIf { it.startsWith("https://") }
                    ?.let { return it }
                MVOD_M3U8_REGEX.find(window)?.value
                    ?.takeIf { it.startsWith("https://") }
                    ?.let { return it }
                searchFrom = idx + token.length
            }
        }

        // 2. Check <amp-ambient-video src="...">
        AMBIENT_VIDEO_TAG_REGEX.find(unescaped)?.groupValues?.getOrNull(1)
            ?.takeIf { it.startsWith("https://") }
            ?.let { return it }

        // 3. Fallback: first mvod.itunes.apple.com HLS playlist embedded in album page
        return MVOD_M3U8_REGEX.find(unescaped)?.value
            ?.takeIf { it.startsWith("https://") }
    }

    private fun queryAmpApiAlbum(albumId: String, bearerToken: String): LookupOutcome {
        val albumUrl = "https://amp-api.music.apple.com/v1/catalog/us/albums/$albumId?extend=editorialVideo"
        val albumReq = Request.Builder()
            .url(albumUrl)
            .header("Authorization", "Bearer $bearerToken")
            .header("Origin", "https://music.apple.com")
            .header("Referer", "https://music.apple.com/")
            .header("User-Agent", WEB_USER_AGENT)
            .build()

        val albumJson = runCatching {
            httpClient.newCall(albumReq).execute().use { resp ->
                if (resp.code == 401) return LookupOutcome(null, 401)
                if (!resp.isSuccessful) return LookupOutcome(null, resp.code)
                resp.body?.string().orEmpty()
            }
        }.getOrNull() ?: return LookupOutcome(null, 0)

        val videoUrl = extractMotionVideoUrl(albumJson) ?: return LookupOutcome(null, 200)
        return LookupOutcome(
            media = CanvasMedia(
                source = CanvasSource.APPLE_MUSIC,
                videoUrl = videoUrl,
                isHls = videoUrl.contains(".m3u8", ignoreCase = true),
            ),
            statusCode = 200,
        )
    }

    private fun queryCatalogMotionArtwork(
        title: String,
        artist: String,
        bearerToken: String,
    ): LookupOutcome {
        val term = URLEncoder.encode(listOf(title, artist).filter { it.isNotBlank() }.joinToString(" "), "UTF-8")
        val searchUrl = "https://amp-api.music.apple.com/v1/catalog/us/search?term=$term&types=songs&limit=6"

        val searchReq = Request.Builder()
            .url(searchUrl)
            .header("Authorization", "Bearer $bearerToken")
            .header("Origin", "https://music.apple.com")
            .header("Referer", "https://music.apple.com/")
            .header("User-Agent", WEB_USER_AGENT)
            .build()

        val searchJson = runCatching {
            httpClient.newCall(searchReq).execute().use { resp ->
                if (resp.code == 401) return LookupOutcome(null, 401)
                if (!resp.isSuccessful) return LookupOutcome(null, resp.code)
                resp.body?.string().orEmpty()
            }
        }.getOrNull() ?: return LookupOutcome(null, 0)

        val matchedAlbumId = findBestAlbumId(searchJson, title, artist)
            ?: return LookupOutcome(null, 200)

        return queryAmpApiAlbum(matchedAlbumId, bearerToken)
    }

    private fun findBestAlbumId(searchJson: String, targetTitle: String, targetArtist: String): String? {
        return runCatching {
            val root = JSONObject(searchJson)
            val songs = root.optJSONObject("results")
                ?.optJSONObject("songs")
                ?.optJSONArray("data")
                ?: return null

            var bestScore = -1
            var bestAlbumId: String? = null
            val normTargetTitle = normalize(targetTitle)
            val normTargetArtist = normalize(targetArtist)

            for (i in 0 until songs.length()) {
                val item = songs.optJSONObject(i) ?: continue
                val attrs = item.optJSONObject("attributes") ?: continue
                val name = normalize(attrs.optString("name"))
                val artistName = normalize(attrs.optString("artistName"))

                val titleScore = when {
                    name == normTargetTitle -> 60
                    normTargetTitle.isNotBlank() && (name.contains(normTargetTitle) || normTargetTitle.contains(name)) -> 38
                    else -> 0
                }
                val artistScore = when {
                    normTargetArtist.isBlank() -> 15
                    artistName == normTargetArtist -> 40
                    artistName.contains(normTargetArtist) || normTargetArtist.contains(artistName) -> 24
                    else -> 0
                }
                val totalScore = titleScore + artistScore
                if (titleScore >= 38 && artistScore >= 15 && totalScore > bestScore) {
                    val albumId = item.optJSONObject("relationships")
                        ?.optJSONObject("albums")
                        ?.optJSONArray("data")
                        ?.optJSONObject(0)
                        ?.optString("id")
                        ?.takeIf { it.isNotBlank() }
                        ?: attrs.optString("url").substringAfterLast("/").substringBefore("?")
                            .takeIf { it.all(Char::isDigit) && it.isNotBlank() }
                    if (!albumId.isNullOrBlank()) {
                        bestScore = totalScore
                        bestAlbumId = albumId
                    }
                }
            }
            bestAlbumId
        }.getOrNull()
    }

    private fun extractMotionVideoUrl(albumJson: String): String? {
        return runCatching {
            val attrs = JSONObject(albumJson)
                .optJSONArray("data")
                ?.optJSONObject(0)
                ?.optJSONObject("attributes")
                ?: return null
            val editorial = attrs.optJSONObject("editorialVideo") ?: return null
            val preferredKeys = listOf(
                "motionSquareVideo1x1",
                "motionDetailSquare",
                "motionTallVideo3x4",
                "motionDetailTall",
            )
            for (key in preferredKeys) {
                val videoUrl = editorial.optJSONObject(key)
                    ?.optString("video")
                    ?.takeIf { it.startsWith("http") }
                if (videoUrl != null) return videoUrl
            }
            null
        }.getOrNull()
    }

    private suspend fun resolveToken(forceRefresh: Boolean): String? {
        tokenOverrideProvider()?.trim()?.removePrefix("Bearer ")?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }

        val age = System.currentTimeMillis() - cachedAutoTokenFetchedAtMs
        if (!forceRefresh && !cachedAutoToken.isNullOrBlank() && age < TOKEN_TTL_MS) {
            return cachedAutoToken
        }

        return tokenMutex.withLock {
            val recheckAge = System.currentTimeMillis() - cachedAutoTokenFetchedAtMs
            if (!forceRefresh && !cachedAutoToken.isNullOrBlank() && recheckAge < TOKEN_TTL_MS) {
                return@withLock cachedAutoToken
            }
            val fetched = fetchPublicAppleMusicWebToken()
            if (!fetched.isNullOrBlank()) {
                cachedAutoToken = fetched
                cachedAutoTokenFetchedAtMs = System.currentTimeMillis()
            }
            fetched
        }
    }

    private fun fetchPublicAppleMusicWebToken(): String? {
        return runCatching {
            val pageReq = Request.Builder()
                .url("https://music.apple.com/us/browse")
                .header("User-Agent", WEB_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml")
                .build()
            val html = httpClient.newCall(pageReq).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string().orEmpty()
            }

            JWT_REGEX.find(html)?.value?.let { return it }

            val scriptPaths = JS_BUNDLE_REGEX.findAll(html)
                .map { it.value }
                .distinct()
                .take(5)
                .toList()

            for (scriptMatch in scriptPaths) {
                val bundleUrl = if (scriptMatch.startsWith("http")) scriptMatch else "https://music.apple.com$scriptMatch"
                val jsReq = Request.Builder()
                    .url(bundleUrl)
                    .header("User-Agent", WEB_USER_AGENT)
                    .build()
                val js = runCatching {
                    httpClient.newCall(jsReq).execute().use { resp ->
                        if (!resp.isSuccessful) return@use ""
                        resp.body?.string().orEmpty()
                    }
                }.getOrDefault("")
                JWT_REGEX.find(js)?.value?.let { return it }
            }
            null
        }.getOrNull()
    }

    private fun sharesMostWords(a: String, b: String): Boolean {
        val wa = a.split(' ').filter { it.length >= 2 }.toSet()
        val wb = b.split(' ').filter { it.length >= 2 }.toSet()
        if (wa.isEmpty() || wb.isEmpty()) return false
        val common = wa.intersect(wb).size
        return common >= minOf(wa.size, wb.size) && common >= 1
    }

    private fun cleanQueryText(raw: String): String {
        return raw
            .replace(Regex("\\([^)]*(official|audio|video|lyrics?|mv|hd|4k|visualizer|remaster\\w*|explicit)[^)]*\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\[[^]]*(official|audio|video|lyrics?|mv|hd|4k|visualizer|remaster\\w*|explicit)[^]]*]", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*-\\s*(remastered|official|single|audio|video).*$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+(feat\\.|ft\\.).*$", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private fun primaryArtist(raw: String): String {
        return raw.split(ARTIST_SPLIT_REGEX).firstOrNull()?.trim().orEmpty()
    }

    private fun normalize(text: String): String {
        return text.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    companion object {
        private const val WEB_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
        private const val TOKEN_TTL_MS = 6L * 60L * 60L * 1000L
        private val ARTIST_SPLIT_REGEX = Regex("""\s*(?:,|&|\bfeat\.|\bft\.|\bx\b)\s*""", RegexOption.IGNORE_CASE)
        private val JS_BUNDLE_REGEX = Regex("""/assets/[^"'\s<>]+\.js""")
        private val JWT_REGEX = Regex("""eyJhbGciOiJFUzI1Ni[A-Za-z0-9_-]{20,}\.[A-Za-z0-9_-]{20,}\.[A-Za-z0-9_-]{20,}""")
        private val VIDEO_URL_IN_WINDOW_REGEX = Regex(""""video"\s*:\s*"(https://[^"]+\.m3u8[^"]*)"""")
        private val AMBIENT_VIDEO_TAG_REGEX = Regex("""<amp-ambient-video[^>]+src=["'](https://[^"']+\.m3u8[^"']*)["']""", RegexOption.IGNORE_CASE)
        private val MVOD_M3U8_REGEX = Regex("""https://mvod\.itunes\.apple\.com/itunes-assets/[^"'\s<>\\]+\.m3u8[^"'\s<>\\]*""")
        private val RESOLUTION_REGEX = Regex("""RESOLUTION=\s*(\d+)x(\d+)""", RegexOption.IGNORE_CASE)
        private val BANDWIDTH_REGEX = Regex("""BANDWIDTH=(\d+)""", RegexOption.IGNORE_CASE)
    }
}
