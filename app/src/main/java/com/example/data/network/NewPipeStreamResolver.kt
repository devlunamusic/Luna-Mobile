package com.example.data.network

import com.example.data.model.CardItem
import com.example.data.model.CardType
import com.example.data.model.CollectionDetail
import com.example.data.model.ResolvedStream
import com.example.data.model.Track
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NpRequest
import org.schabi.newpipe.extractor.downloader.Response as NpResponse
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.Locale
import java.util.concurrent.TimeUnit

data class NewPipeArtistSnapshot(
    val channelId: String,
    val name: String = "",
    val avatarUrl: String = "",
    val bannerUrl: String = "",
    val description: String = "",
    val subscriberCount: Long = -1L,
    val isVerified: Boolean = false,
    val topTracks: List<Track> = emptyList(),
    val videos: List<Track> = emptyList(),
    val albums: List<CardItem> = emptyList(),
    val playlists: List<CardItem> = emptyList(),
)

class NewPipeStreamResolver(
    baseHttpClient: OkHttpClient,
    private val youtubeCookieProvider: () -> String? = { null },
) {
    private val npHttpClient: OkHttpClient = baseHttpClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    @Volatile
    private var initialized = false

    private val downloader = object : Downloader() {
        override fun execute(request: NpRequest): NpResponse {
            val url = request.url()
            val method = request.httpMethod()
            val reqBuilder = okhttp3.Request.Builder().url(url)

            var hasUserAgent = false
            request.headers().forEach { (key, values) ->
                if (key.equals("User-Agent", ignoreCase = true)) {
                    hasUserAgent = true
                }
                reqBuilder.removeHeader(key)
                values.forEach { value ->
                    reqBuilder.addHeader(key, value)
                }
            }
            if (!hasUserAgent) {
                reqBuilder.header("User-Agent", DESKTOP_USER_AGENT)
            }

            val cookie = youtubeCookieProvider()?.takeIf { it.isNotBlank() }
            if (cookie != null && isYouTubeHost(url)) {
                reqBuilder.header("Cookie", cookie)
            }

            val bodyBytes = request.dataToSend()
            when (method) {
                "POST" -> {
                    val body = (bodyBytes ?: ByteArray(0)).toRequestBody(null)
                    reqBuilder.post(body)
                }
                "HEAD" -> reqBuilder.head()
                "GET" -> reqBuilder.get()
                else -> reqBuilder.method(method, bodyBytes?.toRequestBody(null))
            }

            npHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 429) {
                    throw ReCaptchaException(
                        "reCaptcha Challenge requested",
                        resp.request.url.toString(),
                    )
                }
                val bodyString = resp.body?.string().orEmpty()
                return NpResponse(
                    resp.code,
                    resp.message,
                    resp.headers.toMultimap(),
                    bodyString,
                    resp.request.url.toString(),
                )
            }
        }
    }

    @Synchronized
    private fun ensureInitialized() {
        if (initialized) return
        val lang = Locale.getDefault().language.ifBlank { "en" }
        val country = Locale.getDefault().country.ifBlank { "US" }
        NewPipe.init(downloader, Localization(lang, country))
        initialized = true
    }

    fun resolveAudioStream(
        videoId: String,
        excludedSources: Set<String>,
        allowHls: Boolean,
        allowMuxed: Boolean = true,
        m4aOnly: Boolean = false,
        probeStreamFn: (url: String, userAgent: String, headers: Map<String, String>) -> Int,
        probeHlsFn: (url: String, userAgent: String, headers: Map<String, String>) -> Int,
        diagnostics: MutableList<String>,
    ): ResolvedStream? {
        val audioExcluded = SOURCE_AUDIO in excludedSources
        val hlsExcluded = m4aOnly || !allowHls || SOURCE_HLS in excludedSources
        val muxedExcluded = m4aOnly || !allowMuxed || SOURCE_MUXED in excludedSources
        if (audioExcluded && hlsExcluded && muxedExcluded) return null

        return runCatching {
            ensureInitialized()
            val watchUrl = "https://www.youtube.com/watch?v=$videoId"
            val extractor = ServiceList.YouTube.getStreamExtractor(watchUrl)
            extractor.fetchPage()

            // 1. Progressive audio-only streams extracted & descrambled by NewPipeExtractor
            //    Prioritize non-WEB clients (ANDROID_VR, IOS, ANDROID, TVHTML5) first because
            //    WEB/WEB_REMIX streams frequently return HTTP 403 without a PO token.
            if (!audioExcluded) {
                val audioCandidates = extractor.audioStreams
                    .asSequence()
                    .filter { it.isUrl && it.content.isNotBlank() && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
                    .filter { !m4aOnly || isM4aAudioStream(it) }
                    .sortedWith(
                        compareByDescending<org.schabi.newpipe.extractor.stream.AudioStream> {
                            clientPriority(it.content)
                        }.thenByDescending {
                            it.format == MediaFormat.M4A || it.format?.mimeType?.contains("mp4") == true
                        }.thenByDescending { it.averageBitrate },
                    )
                    .distinctBy { it.content }
                    .take(4)
                    .toList()

                for (stream in audioCandidates) {
                    val streamUrl = stream.content
                    val (ua, headers) = deriveHeadersForStreamUrl(streamUrl)
                    val code = probeStreamFn(streamUrl, ua, headers)
                    if (code == 200 || code == 206) {
                        return@runCatching ResolvedStream(
                            url = streamUrl,
                            userAgent = ua,
                            isLocal = false,
                            source = SOURCE_AUDIO,
                            requestHeaders = headers,
                            extension = extensionForFormat(stream.format, defaultExt = "m4a"),
                        )
                    }
                    diagnostics.add("$SOURCE_AUDIO: HTTP $code")
                }
            }

            // 2. HLS manifest URL from NewPipeExtractor (when ExoPlayer playback allows HLS)
            if (!hlsExcluded) {
                val hlsUrl = runCatching { extractor.hlsUrl }.getOrNull().orEmpty()
                if (hlsUrl.isNotBlank()) {
                    val (ua, headers) = deriveHeadersForStreamUrl(hlsUrl)
                    val hlsCode = probeHlsFn(hlsUrl, ua, headers)
                    if (hlsCode in 200..299) {
                        return@runCatching ResolvedStream(
                            url = hlsUrl,
                            userAgent = ua,
                            isLocal = false,
                            source = SOURCE_HLS,
                            requestHeaders = headers,
                            isHls = true,
                        )
                    }
                    diagnostics.add("$SOURCE_HLS: HTTP $hlsCode")
                }
            }

            // 3. Muxed progressive streams (e.g. 360p MP4 itag=18 with audio) as fallback
            if (!muxedExcluded) {
                val muxedCandidates = extractor.videoStreams
                    .asSequence()
                    .filter { it.isUrl && it.content.isNotBlank() && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
                    .sortedWith(
                        compareByDescending<org.schabi.newpipe.extractor.stream.VideoStream> {
                            it.format == MediaFormat.MPEG_4
                        }.thenByDescending {
                            val res = runCatching { it.getResolution() }.getOrNull().orEmpty()
                            res.startsWith("360")
                        }.thenBy { it.bitrate },
                    )
                    .distinctBy { it.content }
                    .take(3)
                    .toList()

                for (stream in muxedCandidates) {
                    val streamUrl = stream.content
                    val (ua, headers) = deriveHeadersForStreamUrl(streamUrl)
                    val code = probeStreamFn(streamUrl, ua, headers)
                    if (code == 200 || code == 206) {
                        return@runCatching ResolvedStream(
                            url = streamUrl,
                            userAgent = ua,
                            isLocal = false,
                            source = SOURCE_MUXED,
                            requestHeaders = headers,
                            extension = extensionForFormat(stream.format, defaultExt = "mp4"),
                        )
                    }
                    diagnostics.add("$SOURCE_MUXED: HTTP $code")
                }
            }

            null
        }.onFailure { err ->
            val msg = err.message?.take(80) ?: err::class.simpleName.orEmpty()
            diagnostics.add("NewPipe: $msg")
        }.getOrNull()
    }

    /**
     * Resolves a streamable music video URL for muted synced playback inside the Full Player cover box.
     * Prefers progressive video-only MP4 streams up to [maxHeight] (zero audio overhead),
     * then muxed progressive MP4, then HLS manifest.
     */
    fun resolveVideoStream(
        videoId: String,
        maxHeight: Int = 720,
        allowHls: Boolean = true,
        probeStreamFn: (url: String, userAgent: String, headers: Map<String, String>) -> Int,
        probeHlsFn: (url: String, userAgent: String, headers: Map<String, String>) -> Int,
        diagnostics: MutableList<String>,
    ): ResolvedStream? {
        return runCatching {
            ensureInitialized()
            val watchUrl = "https://www.youtube.com/watch?v=$videoId"
            val extractor = ServiceList.YouTube.getStreamExtractor(watchUrl)
            extractor.fetchPage()

            fun scoreHeight(height: Int): Int {
                if (height <= 0) return -10_000
                return if (height <= maxHeight) height + 100_000 else maxHeight - (height - maxHeight)
            }

            fun videoCodecPriority(stream: org.schabi.newpipe.extractor.stream.VideoStream): Int {
                val codec = runCatching { stream.codec }.getOrNull().orEmpty().lowercase(Locale.ROOT)
                val mime = stream.format?.mimeType.orEmpty().lowercase(Locale.ROOT)
                val combined = "$codec $mime"
                return when {
                    combined.contains("av01") || combined.contains("av1") -> -10
                    combined.contains("avc") || combined.contains("h264") -> 30
                    stream.format == MediaFormat.MPEG_4 -> 20
                    combined.contains("vp9") || combined.contains("vp09") -> 15
                    combined.contains("vp8") -> 5
                    else -> 0
                }
            }

            // 1. Progressive video-only MP4/WebM streams matching requested maxHeight first
            val videoOnlyCandidates = extractor.videoOnlyStreams
                .asSequence()
                .filter { it.isUrl && it.content.isNotBlank() && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
                .sortedWith(
                    compareByDescending<org.schabi.newpipe.extractor.stream.VideoStream> {
                        scoreHeight(it.height)
                    }.thenByDescending {
                        videoCodecPriority(it)
                    }.thenByDescending {
                        clientPriority(it.content)
                    }.thenByDescending { it.bitrate },
                )
                .distinctBy { it.content }
                .take(6)
                .toList()

            for (stream in videoOnlyCandidates.take(2)) {
                val streamUrl = stream.content
                val (ua, headers) = deriveHeadersForStreamUrl(streamUrl)
                val code = probeStreamFn(streamUrl, ua, headers)
                if (code == 200 || code == 206) {
                    return@runCatching ResolvedStream(
                        url = streamUrl,
                        userAgent = ua,
                        isLocal = false,
                        source = SOURCE_VIDEO_ONLY,
                        requestHeaders = headers,
                        extension = extensionForFormat(stream.format, defaultExt = "mp4"),
                    )
                }
                diagnostics.add("$SOURCE_VIDEO_ONLY: HTTP $code")
            }

            // 2. Muxed progressive streams matching requested maxHeight (played muted)
            val muxedCandidates = extractor.videoStreams
                .asSequence()
                .filter { it.isUrl && it.content.isNotBlank() && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
                .sortedWith(
                    compareByDescending<org.schabi.newpipe.extractor.stream.VideoStream> {
                        scoreHeight(it.height)
                    }.thenByDescending {
                        videoCodecPriority(it)
                    }.thenByDescending {
                        clientPriority(it.content)
                    }.thenByDescending { it.bitrate },
                )
                .distinctBy { it.content }
                .take(4)
                .toList()

            for (stream in muxedCandidates.take(2)) {
                val streamUrl = stream.content
                val (ua, headers) = deriveHeadersForStreamUrl(streamUrl)
                val code = probeStreamFn(streamUrl, ua, headers)
                if (code == 200 || code == 206) {
                    return@runCatching ResolvedStream(
                        url = streamUrl,
                        userAgent = ua,
                        isLocal = false,
                        source = SOURCE_MUXED,
                        requestHeaders = headers,
                        extension = extensionForFormat(stream.format, defaultExt = "mp4"),
                    )
                }
                diagnostics.add("$SOURCE_MUXED: HTTP $code")
            }

            // 3. HLS manifest URL fallback
            val hlsUrl = runCatching { extractor.hlsUrl }.getOrNull().orEmpty()
            if (allowHls && hlsUrl.isNotBlank()) {
                val (ua, headers) = deriveHeadersForStreamUrl(hlsUrl)
                val hlsCode = probeHlsFn(hlsUrl, ua, headers)
                if (hlsCode in 200..299) {
                    return@runCatching ResolvedStream(
                        url = hlsUrl,
                        userAgent = ua,
                        isLocal = false,
                        source = SOURCE_HLS,
                        requestHeaders = headers,
                        isHls = true,
                    )
                }
                diagnostics.add("$SOURCE_HLS: HTTP $hlsCode")
            }

            // 4. Best-effort fallback: let ExoPlayer play top extracted NewPipe candidate directly
            //    (handles cases where OkHttp range-probing returns 403/0 despite ExoPlayer playback succeeding)
            videoOnlyCandidates.firstOrNull()?.let { stream ->
                val (ua, headers) = deriveHeadersForStreamUrl(stream.content)
                return@runCatching ResolvedStream(
                    url = stream.content,
                    userAgent = ua,
                    isLocal = false,
                    source = SOURCE_VIDEO_ONLY,
                    requestHeaders = headers,
                    extension = extensionForFormat(stream.format, defaultExt = "mp4"),
                )
            }
            muxedCandidates.firstOrNull()?.let { stream ->
                val (ua, headers) = deriveHeadersForStreamUrl(stream.content)
                return@runCatching ResolvedStream(
                    url = stream.content,
                    userAgent = ua,
                    isLocal = false,
                    source = SOURCE_MUXED,
                    requestHeaders = headers,
                    extension = extensionForFormat(stream.format, defaultExt = "mp4"),
                )
            }
            if (allowHls && hlsUrl.isNotBlank()) {
                val (ua, headers) = deriveHeadersForStreamUrl(hlsUrl)
                return@runCatching ResolvedStream(
                    url = hlsUrl,
                    userAgent = ua,
                    isLocal = false,
                    source = SOURCE_HLS,
                    requestHeaders = headers,
                    isHls = true,
                )
            }

            null
        }.onFailure { err ->
            val msg = err.message?.take(80) ?: err::class.simpleName.orEmpty()
            diagnostics.add("NewPipeVideo: $msg")
        }.getOrNull()
    }

    /**
     * Searches YouTube videos directly via NewPipeExtractor to find the official music video ID
     * corresponding to a track's title and artist.
     */
    fun searchMusicVideoId(
        title: String,
        artist: String,
        durationMs: Long = 0L,
    ): String? {
        val cleanTitle = title
            .replace(Regex("\\([^)]*(official|audio|video|lyrics?|mv|hd|4k|visualizer)[^)]*\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\[[^]]*(official|audio|video|lyrics?|mv|hd|4k|visualizer)[^]]*]", RegexOption.IGNORE_CASE), "")
            .trim()
        val primaryArtist = artist.split(Regex("""\s*(?:,|&|\bfeat\.|\bft\.)\s*""", RegexOption.IGNORE_CASE))
            .firstOrNull()?.trim().orEmpty()
        if (cleanTitle.isBlank()) return null

        val queries = listOfNotNull(
            "$cleanTitle $primaryArtist official video".trim(),
            "$cleanTitle $primaryArtist".trim().takeIf { primaryArtist.isNotBlank() },
        ).distinct()

        val normTitle = cleanTitle.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9 ]"), " ").trim()
        val normArtist = primaryArtist.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9 ]"), " ").trim()

        return runCatching {
            ensureInitialized()
            for (query in queries) {
                val candidates = runCatching {
                    val searchExtractor = ServiceList.YouTube.getSearchExtractor(
                        query,
                        listOf("videos"),
                        "",
                    )
                    searchExtractor.fetchPage()
                    searchExtractor.initialPage.items.orEmpty()
                        .filterIsInstance<StreamInfoItem>()
                        .filter { !it.isShortFormContent }
                        .take(10)
                }.getOrDefault(emptyList())

                if (candidates.isEmpty()) continue

                val best = candidates.mapNotNull { item ->
                    val vid = extractYouTubeVideoId(item.url) ?: return@mapNotNull null
                    val itemTitle = item.name.orEmpty().lowercase(Locale.ROOT)
                    val uploader = item.uploaderName.orEmpty().lowercase(Locale.ROOT)
                    var score = 0
                    if (normTitle.isNotBlank() && itemTitle.contains(normTitle)) score += 55
                    if (normArtist.isNotBlank() && (itemTitle.contains(normArtist) || uploader.contains(normArtist))) score += 25
                    if (itemTitle.contains("official music video")) score += 35
                    else if (itemTitle.contains("official video") || itemTitle.contains("music video")) score += 26
                    if (itemTitle.contains("lyric") || itemTitle.contains("audio only")) score -= 35
                    if (itemTitle.contains("1 hour") || itemTitle.contains("loop") || itemTitle.contains("slowed")) score -= 45
                    if (durationMs > 0L && item.duration > 0L) {
                        val diff = kotlin.math.abs(item.duration * 1000L - durationMs)
                        if (diff <= 50_000L) score += 20 else if (diff > 180_000L) score -= 30
                    }
                    vid to score
                }.maxByOrNull { it.second }

                if (best != null && best.second >= 20) {
                    return@runCatching best.first
                }
            }
            null
        }.getOrNull()
    }

    /**
     * Extracts ALL progressive audio (and muxed MP4 fallback) download candidates via
     * NewPipeExtractor in a single fetchPage() call, preserving exact format extensions
     * and client-matched headers so OfflineDownloadManager can fall through candidates
     * immediately without repeating page extraction.
     */
    fun resolveDownloadCandidates(
        videoId: String,
        diagnostics: MutableList<String>,
        allowMuxed: Boolean = true,
        m4aOnly: Boolean = true,
    ): List<ResolvedStream> {
        val out = mutableListOf<ResolvedStream>()
        val seenUrls = mutableSetOf<String>()

        runCatching {
            ensureInitialized()
            val watchUrl = "https://www.youtube.com/watch?v=$videoId"
            val extractor = ServiceList.YouTube.getStreamExtractor(watchUrl)
            extractor.fetchPage()

            val audioStreams = extractor.audioStreams
                .asSequence()
                .filter { it.isUrl && it.content.isNotBlank() && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
                .filter { !m4aOnly || isM4aAudioStream(it) }
                .sortedWith(
                    compareByDescending<org.schabi.newpipe.extractor.stream.AudioStream> {
                        clientPriority(it.content)
                    }.thenByDescending {
                        it.format == MediaFormat.M4A || it.format?.mimeType?.contains("mp4") == true
                    }.thenByDescending { it.averageBitrate },
                )
                .toList()

            for (stream in audioStreams) {
                if (!seenUrls.add(stream.content)) continue
                val (ua, headers) = deriveHeadersForStreamUrl(stream.content)
                val rawExt = extensionForFormat(stream.format, defaultExt = "m4a")
                val ext = if (rawExt == "mp4") "m4a" else rawExt
                out.add(
                    ResolvedStream(
                        url = stream.content,
                        userAgent = ua,
                        isLocal = false,
                        source = SOURCE_AUDIO,
                        requestHeaders = headers,
                        extension = ext,
                    ),
                )
            }

            if (allowMuxed && !m4aOnly) {
                val muxedStreams = extractor.videoStreams
                    .asSequence()
                    .filter { it.isUrl && it.content.isNotBlank() && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
                    .sortedWith(
                        compareByDescending<org.schabi.newpipe.extractor.stream.VideoStream> {
                            clientPriority(it.content)
                        }.thenByDescending {
                            it.format == MediaFormat.MPEG_4
                        }.thenBy { it.bitrate },
                    )
                    .take(4)
                    .toList()

                for (stream in muxedStreams) {
                    if (!seenUrls.add(stream.content)) continue
                    val (ua, headers) = deriveHeadersForStreamUrl(stream.content)
                    out.add(
                        ResolvedStream(
                            url = stream.content,
                            userAgent = ua,
                            isLocal = false,
                            source = SOURCE_MUXED,
                            requestHeaders = headers,
                            extension = extensionForFormat(stream.format, defaultExt = "mp4"),
                        ),
                    )
                }
            }

            if (out.isEmpty()) {
                diagnostics.add("NewPipe: No progressive streams found")
            }
        }.onFailure { err ->
            val msg = err.message?.take(80) ?: err::class.simpleName.orEmpty()
            diagnostics.add("NewPipe: $msg")
        }

        return out
    }

    private fun isM4aAudioStream(stream: org.schabi.newpipe.extractor.stream.AudioStream): Boolean {
        if (stream.format == MediaFormat.M4A) return true
        val mime = stream.format?.mimeType.orEmpty().lowercase(Locale.ROOT)
        if (mime.contains("webm") || mime.contains("opus") || mime.contains("ogg")) return false
        if (mime.contains("mp4") || mime.contains("m4a") || mime.contains("aac")) return true
        val urlLower = stream.content.lowercase(Locale.ROOT)
        return urlLower.contains("mime=audio%2fmp4") || urlLower.contains("mime=audio/mp4")
    }

    private fun extensionForFormat(format: MediaFormat?, defaultExt: String): String {
        val suffix = format?.suffix?.lowercase(Locale.ROOT)?.trim('.')
        return when {
            !suffix.isNullOrBlank() && suffix in setOf("m4a", "mp4", "webm", "ogg", "opus", "mp3") -> suffix
            format?.mimeType?.contains("webm", ignoreCase = true) == true -> "webm"
            format?.mimeType?.contains("opus", ignoreCase = true) == true -> "webm"
            format?.mimeType?.contains("ogg", ignoreCase = true) == true -> "ogg"
            format?.mimeType?.contains("mp4", ignoreCase = true) == true -> defaultExt
            else -> defaultExt
        }
    }

    private fun clientPriority(url: String): Int {
        return when (CLIENT_PARAM_REGEX.find(url)?.groupValues?.getOrNull(1)?.uppercase(Locale.ROOT)) {
            "ANDROID_VR" -> 5
            "IOS" -> 4
            "ANDROID", "ANDROID_MUSIC" -> 3
            "TVHTML5", "TVHTML5_SIMPLY_EMBEDDED_PLAYER" -> 2
            "MWEB" -> 1
            else -> 0
        }
    }

    private fun deriveHeadersForStreamUrl(url: String): Pair<String, Map<String, String>> {
        val clientParam = CLIENT_PARAM_REGEX.find(url)?.groupValues?.getOrNull(1)?.uppercase(Locale.ROOT)
        return when (clientParam) {
            "IOS" -> IOS_USER_AGENT to emptyMap()
            "ANDROID" -> ANDROID_USER_AGENT to emptyMap()
            "ANDROID_VR" -> ANDROID_VR_USER_AGENT to emptyMap()
            "ANDROID_MUSIC" -> ANDROID_MUSIC_USER_AGENT to emptyMap()
            "WEB_REMIX" -> DESKTOP_USER_AGENT to MUSIC_WEB_STREAM_HEADERS
            "TVHTML5", "TVHTML5_SIMPLY_EMBEDDED_PLAYER" -> TV_USER_AGENT to WEB_STREAM_HEADERS
            "WEB", "MWEB" -> DESKTOP_USER_AGENT to WEB_STREAM_HEADERS
            else -> ANDROID_USER_AGENT to emptyMap()
        }
    }

    private fun isYouTubeHost(url: String): Boolean {
        val lower = url.lowercase(Locale.ROOT)
        return lower.contains("youtube.com/") || lower.contains("youtu.be/")
    }

    fun fetchArtistChannel(channelId: String): NewPipeArtistSnapshot? {
        if (!channelId.startsWith("UC") || channelId.length < 16) return null
        return runCatching {
            ensureInitialized()
            val channelUrl = "https://www.youtube.com/channel/$channelId"
            val extractor = ServiceList.YouTube.getChannelExtractor(channelUrl)
            extractor.fetchPage()

            val name = runCatching { extractor.name }.getOrNull().orEmpty().trim()
            val avatarUrl = runCatching { pickBestImageUrl(extractor.avatars) }.getOrNull().orEmpty()
            val bannerUrl = runCatching { pickBestImageUrl(extractor.banners) }.getOrNull().orEmpty()
            val description = runCatching { extractor.description }.getOrNull().orEmpty().trim()
            val subscriberCount = runCatching { extractor.subscriberCount }.getOrDefault(-1L)
            val isVerified = runCatching { extractor.isVerified }.getOrDefault(false)

            val tracks = mutableListOf<Track>()
            val videos = mutableListOf<Track>()
            val albums = mutableListOf<CardItem>()
            val playlists = mutableListOf<CardItem>()

            val tabs = runCatching { extractor.tabs }.getOrDefault(emptyList())
            val seenIds = mutableSetOf<String>()
            for (tab in tabs) {
                val contentFilters = runCatching { tab.contentFilters }.getOrDefault(emptyList())
                val isTracksTab = contentFilters.any { it.equals(ChannelTabs.TRACKS, ignoreCase = true) }
                val isVideosTab = contentFilters.any { it.equals(ChannelTabs.VIDEOS, ignoreCase = true) }
                val isAlbumsTab = contentFilters.any { it.equals(ChannelTabs.ALBUMS, ignoreCase = true) }
                val isPlaylistsTab = contentFilters.any { it.equals(ChannelTabs.PLAYLISTS, ignoreCase = true) }
                if (!isTracksTab && !isVideosTab && !isAlbumsTab && !isPlaylistsTab) continue

                runCatching {
                    val tabExtractor = ServiceList.YouTube.getChannelTabExtractor(tab)
                    tabExtractor.fetchPage()
                    val pageItems = tabExtractor.initialPage.items.orEmpty()
                    for (item in pageItems) {
                        when (item) {
                            is StreamInfoItem -> {
                                if (item.isShortFormContent) continue
                                val vid = extractYouTubeVideoId(item.url) ?: continue
                                if (!seenIds.add("s_$vid")) continue
                                val thumb = InnerTubeClient.upgradeArtworkUrl(pickBestImageUrl(item.thumbnails))
                                val track = Track(
                                    id = vid,
                                    title = item.name.orEmpty().ifBlank { "Track" },
                                    artist = item.uploaderName?.takeIf { it.isNotBlank() } ?: name,
                                    artistId = channelId,
                                    thumbnailUrl = thumb,
                                    durationMs = if (item.duration > 0L) item.duration * 1000L else 0L,
                                    sourceLabel = name.ifBlank { "Artist" },
                                    isVideo = isVideosTab && !isTracksTab,
                                )
                                if (isTracksTab) {
                                    tracks.add(track)
                                } else {
                                    videos.add(track)
                                }
                            }
                            is PlaylistInfoItem -> {
                                val listId = extractYouTubeListId(item.url)
                                    ?: extractYouTubeBrowseId(item.url)
                                    ?: continue
                                if (!seenIds.add("p_$listId")) continue
                                val thumb = InnerTubeClient.upgradeArtworkUrl(pickBestImageUrl(item.thumbnails))
                                val count = item.streamCount
                                val sub = when {
                                    count > 0 -> "$count tracks"
                                    !item.uploaderName.isNullOrBlank() -> item.uploaderName
                                    else -> ""
                                }
                                val card = CardItem(
                                    id = listId,
                                    title = item.name.orEmpty().ifBlank { "Release" },
                                    subtitle = sub,
                                    thumbnailUrl = thumb,
                                    type = if (isAlbumsTab) CardType.ALBUM else CardType.PLAYLIST,
                                    artistId = channelId,
                                )
                                if (isAlbumsTab) {
                                    albums.add(card)
                                } else {
                                    playlists.add(card)
                                }
                            }
                        }
                    }
                }
            }

            NewPipeArtistSnapshot(
                channelId = channelId,
                name = name.removeSuffix(" - Topic").trim(),
                avatarUrl = InnerTubeClient.upgradeArtworkUrl(avatarUrl, highRes = true),
                bannerUrl = InnerTubeClient.upgradeArtworkUrl(bannerUrl, highRes = true),
                description = description,
                subscriberCount = subscriberCount,
                isVerified = isVerified,
                topTracks = tracks.take(25),
                videos = videos.take(15),
                albums = albums.take(20),
                playlists = playlists.take(15),
            )
        }.getOrNull()
    }

    /**
     * Fetches playlist/album/single/EP metadata and tracks directly via NewPipeExtractor
     * (handles PL, RDCLAK, RDTMAK, OLAK, UU, FL, LL, and VL-prefixed IDs across both
     * www.youtube.com and music.youtube.com playlist endpoints).
     */
    fun fetchPlaylist(
        playlistId: String,
        fallbackTitle: String = "",
        type: CardType = CardType.PLAYLIST,
    ): CollectionDetail? {
        val rawId = playlistId.trim()
        if (rawId.isBlank()) return null
        val cleanListId = rawId.removePrefix("VL").trim()
        if (cleanListId.isBlank() ||
            cleanListId.startsWith("card_") ||
            cleanListId.startsWith("row_") ||
            cleanListId.startsWith("MPRE")
        ) {
            return null
        }
        val candidateUrls = listOf(
            "https://www.youtube.com/playlist?list=$cleanListId",
            "https://music.youtube.com/playlist?list=$cleanListId",
        )
        for (url in candidateUrls) {
            val detail = fetchPlaylistFromUrl(
                url = url,
                rawId = rawId,
                fallbackTitle = fallbackTitle,
                type = type,
            )
            if (detail != null && detail.tracks.isNotEmpty()) {
                return detail
            }
        }
        return null
    }

    private fun fetchPlaylistFromUrl(
        url: String,
        rawId: String,
        fallbackTitle: String,
        type: CardType,
    ): CollectionDetail? {
        return runCatching {
            ensureInitialized()
            val extractor = ServiceList.YouTube.getPlaylistExtractor(url)
            extractor.fetchPage()

            val title = runCatching { extractor.name }.getOrNull().orEmpty().trim()
                .ifBlank { fallbackTitle.ifBlank { if (type == CardType.ALBUM) "Album" else "Playlist" } }
            val uploader = runCatching { extractor.uploaderName }.getOrNull().orEmpty()
                .removeSuffix(" - Topic").trim()
            val thumb = InnerTubeClient.upgradeArtworkUrl(
                runCatching { pickBestImageUrl(extractor.thumbnails) }.getOrNull().orEmpty(),
            )
            val streamCount = runCatching { extractor.streamCount }.getOrDefault(-1L)

            val tracks = mutableListOf<Track>()
            val seenIds = mutableSetOf<String>()
            fun collectItems(items: List<InfoItem>?) {
                if (items.isNullOrEmpty()) return
                for (rawItem in items) {
                    val item = rawItem as? StreamInfoItem ?: continue
                    val vid = extractYouTubeVideoId(item.url) ?: continue
                    if (!seenIds.add(vid)) continue
                    val itemThumb = InnerTubeClient.upgradeArtworkUrl(pickBestImageUrl(item.thumbnails))
                    val itemArtist = item.uploaderName?.removeSuffix(" - Topic")?.trim().orEmpty()
                    tracks.add(
                        Track(
                            id = vid,
                            title = item.name.orEmpty().ifBlank { "Track" },
                            artist = itemArtist.ifBlank { uploader.ifBlank { title } },
                            artistId = extractYouTubeChannelId(item.uploaderUrl),
                            thumbnailUrl = itemThumb.ifBlank { thumb },
                            durationMs = if (item.duration > 0L) item.duration * 1000L else 0L,
                            sourceLabel = title,
                            isVideo = false,
                        ),
                    )
                }
            }

            var page = extractor.initialPage
            collectItems(page.items)
            var extraPages = 0
            while (page.hasNextPage() && extraPages < 5 && tracks.size < 300) {
                val nextPage = page.nextPage ?: break
                val fetched = runCatching { extractor.getPage(nextPage) }.getOrNull() ?: break
                if (fetched.items.isNullOrEmpty()) break
                val sizeBefore = tracks.size
                collectItems(fetched.items)
                if (tracks.size == sizeBefore) break
                page = fetched
                extraPages++
            }

            if (tracks.isEmpty()) return@runCatching null

            val effectiveCount = if (streamCount > tracks.size) streamCount else tracks.size.toLong()
            val subtitle = buildString {
                if (uploader.isNotBlank()) {
                    append(uploader)
                    append(" • ")
                }
                append(if (effectiveCount == 1L) "1 song" else "$effectiveCount songs")
            }

            CollectionDetail(
                id = rawId,
                title = title,
                subtitle = subtitle,
                thumbnailUrl = thumb,
                type = type,
                tracks = tracks,
            )
        }.getOrNull()
    }

    /**
     * Searches YouTube Music / YouTube via NewPipeExtractor for a matching album, single, EP,
     * or playlist and fetches its tracklist via [fetchPlaylist].
     */
    fun findAndFetchCollectionByTitle(
        query: String,
        type: CardType,
        fallbackTitle: String = query,
    ): CollectionDetail? {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return null
        val filterOrder = if (type == CardType.ALBUM) {
            listOf("music_albums", "playlists", "music_playlists")
        } else {
            listOf("music_playlists", "playlists", "music_albums")
        }
        val targetNorm = trimmed.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9 ]"), "").trim()
        return runCatching {
            ensureInitialized()
            for (filter in filterOrder) {
                val candidates = runCatching {
                    val searchExtractor = ServiceList.YouTube.getSearchExtractor(
                        trimmed,
                        listOf(filter),
                        "",
                    )
                    searchExtractor.fetchPage()
                    searchExtractor.initialPage.items.orEmpty()
                        .filterIsInstance<PlaylistInfoItem>()
                        .take(8)
                }.getOrDefault(emptyList())

                if (candidates.isEmpty()) continue
                val ordered = candidates.sortedByDescending { item ->
                    val norm = item.name.orEmpty().lowercase(Locale.ROOT)
                        .replace(Regex("[^a-z0-9 ]"), "").trim()
                    when {
                        norm == targetNorm -> 3
                        targetNorm.isNotBlank() && (norm.contains(targetNorm) || targetNorm.contains(norm)) -> 2
                        else -> 0
                    }
                }

                for (match in ordered.take(3)) {
                    val listId = extractYouTubeListId(match.url) ?: continue
                    val fetched = fetchPlaylist(
                        playlistId = listId,
                        fallbackTitle = fallbackTitle.ifBlank { match.name.orEmpty() },
                        type = type,
                    )
                    if (fetched != null && fetched.tracks.isNotEmpty()) {
                        val matchThumb = InnerTubeClient.upgradeArtworkUrl(pickBestImageUrl(match.thumbnails))
                        return@runCatching fetched.copy(
                            title = fallbackTitle.ifBlank { fetched.title },
                            thumbnailUrl = fetched.thumbnailUrl.ifBlank { matchThumb },
                        )
                    }
                }
            }
            null
        }.getOrNull()
    }

    private fun pickBestImageUrl(images: List<Image>?): String {
        if (images.isNullOrEmpty()) return ""
        val best = images.maxByOrNull { it.width * it.height } ?: images.first()
        val url = best.url.orEmpty()
        return if (url.startsWith("//")) "https:$url" else url
    }

    private fun extractYouTubeVideoId(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return VIDEO_ID_REGEX.find(url)?.groupValues?.getOrNull(1)
    }

    private fun extractYouTubeListId(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return LIST_ID_REGEX.find(url)?.groupValues?.getOrNull(1)
    }

    private fun extractYouTubeBrowseId(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return BROWSE_ID_REGEX.find(url)?.groupValues?.getOrNull(1)
    }

    private fun extractYouTubeChannelId(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return CHANNEL_ID_REGEX.find(url)?.groupValues?.getOrNull(1)
    }

    companion object {
        const val SOURCE_AUDIO = "NewPipe_Audio"
        const val SOURCE_VIDEO_ONLY = "NewPipe_VideoOnly"
        const val SOURCE_HLS = "NewPipe_HLS"
        const val SOURCE_MUXED = "NewPipe_Muxed"

        private val CLIENT_PARAM_REGEX = Regex("""[?&]c=([^&]+)""")
        private val VIDEO_ID_REGEX = Regex("""(?:[?&]v=|youtu\.be/|/shorts/)([A-Za-z0-9_-]{8,16})""")
        private val LIST_ID_REGEX = Regex("""[?&]list=([A-Za-z0-9_-]+)""")
        private val BROWSE_ID_REGEX = Regex("""/browse/(MPRE[A-Za-z0-9_-]+|VL[A-Za-z0-9_-]+)""")
        private val CHANNEL_ID_REGEX = Regex("""/channel/(UC[A-Za-z0-9_-]{14,})""")

        private const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
        private const val IOS_USER_AGENT =
            "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
        private const val ANDROID_USER_AGENT =
            "com.google.android.youtube/20.10.38 (Linux; U; Android 15; en_US) gzip"
        private const val ANDROID_VR_USER_AGENT =
            "com.google.android.apps.youtube.vr.oculus/1.71.26 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
        private const val ANDROID_MUSIC_USER_AGENT =
            "com.google.android.apps.youtube.music/8.10.52 (Linux; U; Android 14; en_US) gzip"
        private const val TV_USER_AGENT =
            "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version"

        private val WEB_STREAM_HEADERS = mapOf(
            "Origin" to "https://www.youtube.com",
            "Referer" to "https://www.youtube.com/",
        )
        private val MUSIC_WEB_STREAM_HEADERS = mapOf(
            "Origin" to "https://music.youtube.com",
            "Referer" to "https://music.youtube.com/",
        )
    }
}
