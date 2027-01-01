package com.example.data.network

import com.example.data.model.ArtistPageData
import com.example.data.model.ArtistProfileInfo
import com.example.data.model.CardItem
import com.example.data.model.CardType
import com.example.data.model.CollectionDetail
import com.example.data.model.ExploreData
import com.example.data.model.HomeFeed
import com.example.data.model.HomeSection
import com.example.data.model.MoodGenreItem
import com.example.data.model.ResolvedStream
import com.example.data.model.SearchFilter
import com.example.data.model.SearchResults
import com.example.data.model.SectionStyle
import com.example.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.abs

class InnerTubeClient(
    private val httpClient: OkHttpClient,
    private val customPipedInstanceProvider: () -> String? = { null },
    private val youtubeCookieProvider: () -> String? = { null },
    private val appLanguageProvider: () -> String? = { null },
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val baseUrl = "https://music.youtube.com/youtubei/v1"
    private val webUserAgent =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private val defaultPipedInstances = listOf(
        "https://api.piped.yt",
        "https://pipedapi.kavin.rocks",
        "https://pipedapi.leptons.xyz",
        "https://pipedapi.owo.si",
        "https://pipedapi.ducks.party",
        "https://api.piped.private.coffee",
        "https://pipedapi.darkness.services",
    )

    private val defaultInvidiousInstances = listOf(
        "https://yt.chocolatemoo53.com",
        "https://inv.nadeko.net",
        "https://yewtu.be",
        "https://invidious.fdn.fr",
    )

    private val newPipeResolver = NewPipeStreamResolver(httpClient, youtubeCookieProvider)

    @Volatile
    private var cachedVisitorData: String? = null

    private suspend fun getVisitorData(): String {
        cachedVisitorData?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("https://music.youtube.com")
                    .header("User-Agent", webUserAgent)
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val html = resp.body?.string().orEmpty()
                    val match = VISITOR_DATA_REGEX.find(html)
                    val vd = match?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
                    if (vd != null) {
                        cachedVisitorData = vd
                        return@withContext vd
                    }
                }
            }
            DEFAULT_VISITOR_DATA
        }
    }

    private fun resolveClientLanguage(): String {
        val configured = appLanguageProvider()?.trim()?.takeIf { it.isNotBlank() && !it.equals("system", ignoreCase = true) }
        return configured ?: Locale.getDefault().language.ifBlank { "en" }
    }

    private suspend fun webRemixContext(): JSONObject {
        val vd = getVisitorData()
        val lang = resolveClientLanguage()
        val country = Locale.getDefault().country.ifBlank { "US" }
        return JSONObject()
            .put(
                "client",
                JSONObject()
                    .put("clientName", "WEB_REMIX")
                    .put("clientVersion", CLIENT_VERSION_WEB_REMIX)
                    .put("hl", lang)
                    .put("gl", country)
                    .put("visitorData", vd),
            )
            .put("user", JSONObject())
    }

    private fun buildSapisidHash(cookie: String, origin: String): String? {
        val sapisid = SAPISID_REGEX.find(cookie)?.groupValues?.getOrNull(1) ?: return null
        val timestamp = System.currentTimeMillis() / 1000L
        val raw = "$timestamp $sapisid $origin"
        val digest = MessageDigest.getInstance("SHA-1").digest(raw.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "SAPISIDHASH ${timestamp}_$hex"
    }

    private suspend fun postInnerTube(endpoint: String, body: JSONObject): JSONObject {
        val origin = "https://music.youtube.com"
        val url = "$baseUrl/$endpoint?prettyPrint=false"
        val vd = getVisitorData()
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", webUserAgent)
            .header("Content-Type", "application/json")
            .header("Origin", origin)
            .header("Referer", "$origin/")
            .header("X-YouTube-Client-Name", "67")
            .header("X-YouTube-Client-Version", CLIENT_VERSION_WEB_REMIX)
            .header("X-Goog-Visitor-Id", vd)
            .header("Accept", "*/*")
            .post(body.toString().toRequestBody(jsonMediaType))

        val cookie = youtubeCookieProvider()?.takeIf { it.isNotBlank() }
        if (cookie != null) {
            reqBuilder.header("Cookie", cookie)
            buildSapisidHash(cookie, origin)?.let { auth ->
                reqBuilder.header("Authorization", auth)
                reqBuilder.header("X-Origin", origin)
            }
        }

        return withContext(Dispatchers.IO) {
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("InnerTube HTTP ${resp.code}: ${raw.take(180)}")
                }
                JSONObject(raw)
            }
        }
    }

    suspend fun search(query: String, filter: SearchFilter): Result<SearchResults> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject()
                .put("context", webRemixContext())
                .put("query", query)
            if (filter.innerTubeParams != null) {
                body.put("params", filter.innerTubeParams)
            }
            val json = postInnerTube("search", body)
            val songs = mutableListOf<Track>()
            val videos = mutableListOf<Track>()
            val artists = mutableListOf<CardItem>()
            val albums = mutableListOf<CardItem>()
            val playlists = mutableListOf<CardItem>()
            val seenSongs = mutableSetOf<String>()
            val seenVideos = mutableSetOf<String>()
            val seenCards = mutableSetOf<String>()

            // 1. Parse top result card shelf FIRST so the best match appears at index 0
            val cardShelves = findObjectsByKey(json, "musicCardShelfRenderer")
            for (cardShelf in cardShelves) {
                parseTopResultCardShelf(
                    cardShelf = cardShelf,
                    filter = filter,
                    songs = songs,
                    videos = videos,
                    artists = artists,
                    albums = albums,
                    playlists = playlists,
                    seenSongs = seenSongs,
                    seenVideos = seenVideos,
                    seenCards = seenCards,
                )
            }

            // 2. Parse regular result shelves
            val shelves = findObjectsByKey(json, "musicShelfRenderer")
            for (shelf in shelves) {
                val shelfTitle = extractRunsText(shelf.optJSONObject("title"))
                val shelfIsVideo = shelfTitle.contains("video", ignoreCase = true)
                val shelfIsSong = shelfTitle.equals("songs", ignoreCase = true)
                val contents = shelf.optJSONArray("contents") ?: continue
                for (i in 0 until contents.length()) {
                    val row = contents.optJSONObject(i)?.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                    parseResponsiveRow(
                        row = row,
                        filter = filter,
                        shelfHintVideo = when {
                            shelfIsVideo -> true
                            shelfIsSong -> false
                            else -> null
                        },
                        songs = songs,
                        videos = videos,
                        artists = artists,
                        albums = albums,
                        playlists = playlists,
                        seenSongs = seenSongs,
                        seenVideos = seenVideos,
                        seenCards = seenCards,
                    )
                }
            }

            SearchResults(
                songs = songs,
                videos = videos,
                artists = artists,
                albums = albums,
                playlists = playlists,
            )
        }
    }

    private fun parseTopResultCardShelf(
        cardShelf: JSONObject,
        filter: SearchFilter,
        songs: MutableList<Track>,
        videos: MutableList<Track>,
        artists: MutableList<CardItem>,
        albums: MutableList<CardItem>,
        playlists: MutableList<CardItem>,
        seenSongs: MutableSet<String>,
        seenVideos: MutableSet<String>,
        seenCards: MutableSet<String>,
    ) {
        val titleObj = cardShelf.optJSONObject("title")
        val subtitleObj = cardShelf.optJSONObject("subtitle")
        val title = extractRunsText(titleObj)
        val subtext = extractRunsText(subtitleObj)
        val thumb = upgradeArtworkUrl(extractBestThumbnail(cardShelf.optJSONObject("thumbnail")))
        val onTap = cardShelf.optJSONObject("onTap")
            ?: titleObj?.optJSONArray("runs")?.optJSONObject(0)?.optJSONObject("navigationEndpoint")
        val videoId = extractVideoIdFromEndpoint(onTap)
        val browseObj = onTap?.optJSONObject("browseEndpoint")
        val browseId = browseObj?.optString("browseId")?.takeIf { it.isNotBlank() }

        val preferBrowse = filter == SearchFilter.ARTISTS ||
            filter == SearchFilter.ALBUMS ||
            filter == SearchFilter.PLAYLISTS

        if (!videoId.isNullOrBlank() && !preferBrowse) {
            val videoType = extractMusicVideoType(onTap)
            val isVideo = when {
                filter == SearchFilter.VIDEOS -> true
                filter == SearchFilter.SONGS -> false
                videoType == "MUSIC_VIDEO_TYPE_ATV" -> false
                videoType == "MUSIC_VIDEO_TYPE_OMV" ||
                    videoType == "MUSIC_VIDEO_TYPE_UGC" ||
                    videoType == "MUSIC_VIDEO_TYPE_LIVE" -> true
                else -> isLikelyVideoSubtitle(subtext)
            }
            val artistParts = extractArtistAndAlbum(subtitleObj)
            val track = Track(
                id = videoId,
                title = title.ifBlank { "Unknown Title" },
                artist = artistParts.artist.ifBlank { "Unknown Artist" },
                artistId = artistParts.artistId,
                album = artistParts.album,
                albumId = artistParts.albumId,
                thumbnailUrl = thumb,
                durationMs = artistParts.durationMs,
                isExplicit = isExplicitBadgePresent(cardShelf),
                sourceLabel = if (isVideo) "Video" else "Audio",
                isVideo = isVideo,
            )
            if (isVideo) {
                if (seenVideos.add(videoId)) videos.add(track)
            } else {
                if (seenSongs.add(videoId)) songs.add(track)
            }
        } else if (!browseId.isNullOrBlank() && seenCards.add(browseId)) {
            val pageType = browseObj.optJSONObject("browseEndpointContextSupportedConfigs")
                ?.optJSONObject("browseEndpointContextMusicConfig")
                ?.optString("pageType").orEmpty()
            val card = CardItem(
                id = browseId,
                title = title.ifBlank { "Untitled" },
                subtitle = subtext,
                thumbnailUrl = thumb,
                type = when {
                    pageType == "MUSIC_PAGE_TYPE_ARTIST" || browseId.startsWith("UC") -> CardType.ARTIST
                    pageType == "MUSIC_PAGE_TYPE_ALBUM" || browseId.startsWith("MPRE") -> CardType.ALBUM
                    else -> CardType.PLAYLIST
                },
                artistId = if (pageType == "MUSIC_PAGE_TYPE_ARTIST" || browseId.startsWith("UC")) browseId else null,
                albumId = if (pageType == "MUSIC_PAGE_TYPE_ALBUM" || browseId.startsWith("MPRE")) browseId else null,
            )
            when (card.type) {
                CardType.ARTIST -> artists.add(card)
                CardType.ALBUM -> albums.add(card)
                else -> playlists.add(card)
            }
        }

        // Also parse nested items inside the top result card shelf if present
        val nested = cardShelf.optJSONArray("contents") ?: return
        for (i in 0 until nested.length()) {
            val row = nested.optJSONObject(i)?.optJSONObject("musicResponsiveListItemRenderer") ?: continue
            parseResponsiveRow(
                row = row,
                filter = filter,
                shelfHintVideo = null,
                songs = songs,
                videos = videos,
                artists = artists,
                albums = albums,
                playlists = playlists,
                seenSongs = seenSongs,
                seenVideos = seenVideos,
                seenCards = seenCards,
            )
        }
    }

    private fun parseResponsiveRow(
        row: JSONObject,
        filter: SearchFilter,
        shelfHintVideo: Boolean?,
        songs: MutableList<Track>,
        videos: MutableList<Track>,
        artists: MutableList<CardItem>,
        albums: MutableList<CardItem>,
        playlists: MutableList<CardItem>,
        seenSongs: MutableSet<String>,
        seenVideos: MutableSet<String>,
        seenCards: MutableSet<String>,
    ) {
        val playEndpoint = row.optJSONObject("overlay")
            ?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")
            ?: row.optJSONObject("overlay")
                ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                ?.optJSONObject("playNavigationEndpoint")

        val navEndpoint = row.optJSONObject("navigationEndpoint")
            ?: row.optJSONObject("onTap")
        val flexCols = row.optJSONArray("flexColumns") ?: return
        val titleCol = flexCols.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
        val title = extractRunsText(titleCol)
        if (title.isBlank()) return
        val titleEndpoint = titleCol?.optJSONArray("runs")?.optJSONObject(0)?.optJSONObject("navigationEndpoint")

        val subCol = flexCols.optJSONObject(1)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
        val thirdCol = flexCols.optJSONObject(2)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
        val subtext = extractRunsText(subCol)
        val thumb = upgradeArtworkUrl(extractBestThumbnail(row.optJSONObject("thumbnail")))

        val browseObj = navEndpoint?.optJSONObject("browseEndpoint")
            ?: titleEndpoint?.optJSONObject("browseEndpoint")
        val browseId = browseObj?.optString("browseId")?.takeIf { it.isNotBlank() }

        val videoId = row.optJSONObject("playlistItemData")?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: extractVideoIdFromEndpoint(playEndpoint)
            ?: extractVideoIdFromEndpoint(titleEndpoint)
            ?: extractVideoIdFromEndpoint(navEndpoint)

        val preferBrowse = filter == SearchFilter.ARTISTS ||
            filter == SearchFilter.ALBUMS ||
            filter == SearchFilter.PLAYLISTS

        if (!videoId.isNullOrBlank() && !preferBrowse) {
            val videoType = extractMusicVideoType(playEndpoint)
                ?: extractMusicVideoType(titleEndpoint)
                ?: extractMusicVideoType(navEndpoint)
            val isVideo = when {
                filter == SearchFilter.VIDEOS -> true
                filter == SearchFilter.SONGS -> false
                videoType == "MUSIC_VIDEO_TYPE_ATV" -> false
                videoType == "MUSIC_VIDEO_TYPE_OMV" ||
                    videoType == "MUSIC_VIDEO_TYPE_UGC" ||
                    videoType == "MUSIC_VIDEO_TYPE_LIVE" -> true
                shelfHintVideo != null -> shelfHintVideo
                else -> isLikelyVideoSubtitle(subtext)
            }
            val parsedMeta = extractArtistAndAlbum(subCol)
            val fixedDuration = row.optJSONArray("fixedColumns")
                ?.optJSONObject(0)
                ?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")
                ?.optJSONObject("text")
                ?.let { parseDurationToMs(extractRunsText(it)) }
                ?: parseDurationToMs(extractRunsText(thirdCol))

            val track = Track(
                id = videoId,
                title = title,
                artist = parsedMeta.artist.ifBlank { "Unknown Artist" },
                artistId = parsedMeta.artistId,
                album = parsedMeta.album,
                albumId = parsedMeta.albumId,
                thumbnailUrl = thumb,
                durationMs = if (parsedMeta.durationMs > 0L) parsedMeta.durationMs else fixedDuration,
                isExplicit = isExplicitBadgePresent(row),
                sourceLabel = if (isVideo) "Video" else "Audio",
                isVideo = isVideo,
            )
            if (isVideo) {
                if (seenVideos.add(videoId)) videos.add(track)
            } else {
                if (seenSongs.add(videoId)) songs.add(track)
            }
            return
        }

        val resolvedBrowseId = browseId
            ?: playEndpoint?.optJSONObject("watchPlaylistEndpoint")?.optString("playlistId")
                ?.takeIf { it.isNotBlank() }
            ?: return
        if (!seenCards.add(resolvedBrowseId)) return
        val pageType = browseObj?.optJSONObject("browseEndpointContextSupportedConfigs")
            ?.optJSONObject("browseEndpointContextMusicConfig")
            ?.optString("pageType").orEmpty()

        val card = CardItem(
            id = resolvedBrowseId,
            title = title,
            subtitle = subtext,
            thumbnailUrl = thumb,
            type = when {
                filter == SearchFilter.ARTISTS || pageType == "MUSIC_PAGE_TYPE_ARTIST" || resolvedBrowseId.startsWith("UC") -> CardType.ARTIST
                filter == SearchFilter.ALBUMS || pageType == "MUSIC_PAGE_TYPE_ALBUM" || resolvedBrowseId.startsWith("MPRE") -> CardType.ALBUM
                else -> CardType.PLAYLIST
            },
            artistId = if (filter == SearchFilter.ARTISTS || pageType == "MUSIC_PAGE_TYPE_ARTIST" || resolvedBrowseId.startsWith("UC")) resolvedBrowseId else null,
            albumId = if (filter == SearchFilter.ALBUMS || pageType == "MUSIC_PAGE_TYPE_ALBUM" || resolvedBrowseId.startsWith("MPRE")) resolvedBrowseId else null,
        )
        when (card.type) {
            CardType.ARTIST -> artists.add(card)
            CardType.ALBUM -> albums.add(card)
            else -> playlists.add(card)
        }
    }

    private fun isLikelyVideoSubtitle(subtext: String): Boolean {
        val leading = subtext.split("•").firstOrNull()?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (leading == "video") return true
        if (leading == "song") return false
        return VIDEO_VIEWS_REGEX.containsMatchIn(subtext)
    }

    suspend fun fetchHomeFeed(): Result<HomeFeed> = withContext(Dispatchers.IO) {
        runCatching {
            val sections = mutableListOf<HomeSection>()
            val featured = mutableListOf<CardItem>()
            val seenSectionTitles = mutableSetOf<String>()
            val seenTokens = mutableSetOf<String>()

            // 1. Primary: FEmusic_home + continuation pages
            val homeBody = JSONObject()
                .put("context", webRemixContext())
                .put("browseId", "FEmusic_home")
            val firstJson = postInnerTube("browse", homeBody)
            parseHomeSectionsFromJson(firstJson, sections, seenSectionTitles, excludeCommunity = true)

            var continuationToken = extractContinuationToken(firstJson)
            var page = 0
            while (!continuationToken.isNullOrBlank() && page < 5 && sections.size < 16) {
                if (!seenTokens.add(continuationToken)) break
                val contJson = runCatching {
                    val contBody = JSONObject()
                        .put("context", webRemixContext())
                        .put("continuation", continuationToken)
                    postInnerTube("browse", contBody)
                }.getOrNull() ?: break
                val beforeCount = sections.size
                parseHomeSectionsFromJson(contJson, sections, seenSectionTitles, excludeCommunity = true)
                continuationToken = extractContinuationToken(contJson)
                if (sections.size == beforeCount && page >= 1) break
                page++
            }

            // 2. Supplement with FEmusic_explore (and new releases / charts if still sparse)
            if (sections.size < 8) {
                val extraBrowseIds = listOf("FEmusic_explore", "FEmusic_new_releases", "FEmusic_charts")
                val extraResponses = coroutineScope {
                    extraBrowseIds.map { browseId ->
                        async {
                            runCatching {
                                val extraBody = JSONObject()
                                    .put("context", webRemixContext())
                                    .put("browseId", browseId)
                                postInnerTube("browse", extraBody)
                            }.getOrNull()
                        }
                    }.awaitAll()
                }
                for (extraJson in extraResponses) {
                    if (extraJson != null && sections.size < 12) {
                        parseHomeSectionsFromJson(extraJson, sections, seenSectionTitles, excludeCommunity = true)
                    }
                }
            }

            // 3. Supplement with official Moods & Genres category carousels so Home always has 6+ rows
            if (sections.size < 6) {
                val moodsRoot = runCatching {
                    postInnerTube(
                        "browse",
                        JSONObject().put("context", webRemixContext()).put("browseId", "FEmusic_moods_and_genres"),
                    )
                }.getOrNull()

                if (moodsRoot != null) {
                    val skipBrowseIds = setOf("FEmusic_charts", "FEmusic_new_releases", "FEmusic_podcasts")
                    val categoryTargets = mutableListOf<Triple<String, String, String?>>()
                    val seenCatTitles = mutableSetOf<String>()
                    val buttons = findObjectsByKey(moodsRoot, "musicNavigationButtonRenderer")
                    for (btn in buttons) {
                        val catTitle = extractRunsText(btn.optJSONObject("buttonText")).trim()
                        if (catTitle.isBlank() || isBannedHomeSection(catTitle)) continue
                        val browseEp = btn.optJSONObject("clickCommand")?.optJSONObject("browseEndpoint") ?: continue
                        val catBrowseId = browseEp.optString("browseId").takeIf { it.isNotBlank() } ?: continue
                        if (catBrowseId in skipBrowseIds) continue
                        val catParams = browseEp.optString("params").takeIf { it.isNotBlank() }
                        if (seenCatTitles.add(catTitle.lowercase(Locale.ROOT))) {
                            categoryTargets.add(Triple(catTitle, catBrowseId, catParams))
                        }
                        if (categoryTargets.size >= 8) break
                    }

                    val catResponses = coroutineScope {
                        categoryTargets.map { (catTitle, catBrowseId, catParams) ->
                            async {
                                val json = runCatching {
                                    val catBody = JSONObject()
                                        .put("context", webRemixContext())
                                        .put("browseId", catBrowseId)
                                    if (!catParams.isNullOrBlank()) {
                                        catBody.put("params", catParams)
                                    }
                                    postInnerTube("browse", catBody)
                                }.getOrNull()
                                catTitle to json
                            }
                        }.awaitAll()
                    }

                    for ((catTitle, catJson) in catResponses) {
                        if (sections.size >= 6) break
                        if (catJson != null) {
                            parseHomeSectionsFromJson(
                                json = catJson,
                                sections = sections,
                                seenSectionTitles = seenSectionTitles,
                                excludeCommunity = true,
                                fallbackTitle = catTitle,
                                maxToAdd = 1,
                            )
                        }
                    }
                }
            }

            // 4. Final fallback: official Featured Playlists search so Home always shows at least 6 rows
            if (sections.size < 6) {
                val fallbackQueries = listOf(
                    "Chill vibes" to "Chill vibes",
                    "Workout energy" to "Workout energy",
                    "Late night indie" to "Late night indie",
                    "Pop mix" to "Pop mix",
                    "Feel good" to "Feel good",
                    "Focus & study" to "Focus & study",
                    "Acoustic" to "Acoustic",
                    "R&B" to "R&B",
                )
                val fallbackResults = coroutineScope {
                    fallbackQueries.map { (label, query) ->
                        async { label to searchFeaturedPlaylists(query) }
                    }.awaitAll()
                }
                for ((label, items) in fallbackResults) {
                    if (sections.size >= 6) break
                    if (isBannedHomeSection(label)) continue
                    val safeItems = items.filterNot { isBannedHomeItem(it) }
                    val key = canonicalHomeSectionKey(label)
                    if (safeItems.size >= 2 && seenSectionTitles.add(key)) {
                        sections.add(
                            HomeSection(
                                id = "sec_${sections.size}_${abs(key.hashCode())}",
                                title = label,
                                items = safeItems.distinctBy { it.id }.take(15),
                                style = SectionStyle.MIX_BADGE,
                            ),
                        )
                    }
                }
            }

            if (sections.isEmpty()) {
                throw IllegalStateException("No sections returned from YouTube Music")
            }

            HomeFeed(featuredItems = featured, sections = sections)
        }
    }

    private suspend fun searchFeaturedPlaylists(query: String): List<CardItem> {
        // Featured Playlists filter param (avoids community/user playlists)
        val featuredParams = "EgeKAQQoADgBagoQAxAEEAkQBRAK"
        val featured = runCatching {
            val body = JSONObject()
                .put("context", webRemixContext())
                .put("query", query)
                .put("params", featuredParams)
            val json = postInnerTube("search", body)
            val playlists = mutableListOf<CardItem>()
            val seenCards = mutableSetOf<String>()
            val shelves = findObjectsByKey(json, "musicShelfRenderer")
            for (shelf in shelves) {
                val contents = shelf.optJSONArray("contents") ?: continue
                for (i in 0 until contents.length()) {
                    val row = contents.optJSONObject(i)?.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                    parseResponsiveRow(
                        row = row,
                        filter = SearchFilter.PLAYLISTS,
                        shelfHintVideo = false,
                        songs = mutableListOf(),
                        videos = mutableListOf(),
                        artists = mutableListOf(),
                        albums = mutableListOf(),
                        playlists = playlists,
                        seenSongs = mutableSetOf(),
                        seenVideos = mutableSetOf(),
                        seenCards = seenCards,
                    )
                }
            }
            playlists
        }.getOrDefault(emptyList())
        if (featured.isNotEmpty()) return featured
        return search(query, SearchFilter.PLAYLISTS).getOrNull()?.playlists.orEmpty()
    }

    suspend fun fetchExploreData(): Result<ExploreData> = withContext(Dispatchers.IO) {
        runCatching {
            val (moodsJson, exploreJson) = coroutineScope {
                val m = async {
                    runCatching {
                        postInnerTube(
                            "browse",
                            JSONObject().put("context", webRemixContext()).put("browseId", "FEmusic_moods_and_genres"),
                        )
                    }.getOrNull()
                }
                val e = async {
                    runCatching {
                        postInnerTube(
                            "browse",
                            JSONObject().put("context", webRemixContext()).put("browseId", "FEmusic_explore"),
                        )
                    }.getOrNull()
                }
                m.await() to e.await()
            }

            // Extract Mood & Genres buttons
            val moods = mutableListOf<MoodGenreItem>()
            val seenMoods = mutableSetOf<String>()
            val skipTitles = setOf("new releases", "charts", "podcasts", "episodes for later")
            listOfNotNull(moodsJson, exploreJson).forEach { json ->
                val buttons = findObjectsByKey(json, "musicNavigationButtonRenderer")
                for (btn in buttons) {
                    val title = extractRunsText(btn.optJSONObject("buttonText")).trim()
                    if (title.isBlank() || title.lowercase(Locale.ROOT) in skipTitles) continue
                    if (!seenMoods.add(title.lowercase(Locale.ROOT))) continue
                    val browseEp = btn.optJSONObject("clickCommand")?.optJSONObject("browseEndpoint")
                    val browseId = browseEp?.optString("browseId")?.takeIf { it.isNotBlank() }
                    val params = browseEp?.optString("params")?.takeIf { it.isNotBlank() }
                    if (browseId == "FEmusic_charts" || browseId == "FEmusic_new_releases" || browseId == "FEmusic_podcasts") {
                        continue
                    }
                    moods.add(
                        MoodGenreItem(
                            id = "mood_${abs(title.hashCode())}",
                            title = title,
                            browseId = browseId,
                            params = params,
                        ),
                    )
                }
            }

            if (moods.isEmpty()) {
                listOf(
                    "Chill",
                    "Commute",
                    "Energize",
                    "Feel good",
                    "Focus",
                    "Party",
                    "Romance",
                    "Sleep",
                    "Workout",
                    "Pop",
                    "Indie",
                    "Hip-Hop",
                ).forEach { label ->
                    moods.add(
                        MoodGenreItem(
                            id = "mood_${abs(label.hashCode())}",
                            title = label,
                        ),
                    )
                }
            }

            if (moods.isEmpty()) {
                throw IllegalStateException("Unable to load Explore right now")
            }

            ExploreData(
                moodsAndGenres = moods.take(18),
            )
        }
    }

    suspend fun fetchMoodCategoryDetail(mood: MoodGenreItem): Result<CollectionDetail> = withContext(Dispatchers.IO) {
        runCatching {
            if (!mood.browseId.isNullOrBlank()) {
                val body = JSONObject()
                    .put("context", webRemixContext())
                    .put("browseId", mood.browseId)
                if (!mood.params.isNullOrBlank()) {
                    body.put("params", mood.params)
                }
                val json = runCatching { postInnerTube("browse", body) }.getOrNull()
                if (json != null) {
                    val sections = mutableListOf<HomeSection>()
                    parseHomeSectionsFromJson(json, sections, mutableSetOf())
                    val directTracks = sections.flatMap { it.items }
                        .filter { it.type == CardType.TRACK }
                        .map { item ->
                            Track(
                                id = item.id,
                                title = item.title,
                                artist = item.subtitle,
                                artistId = item.artistId,
                                albumId = item.albumId,
                                thumbnailUrl = item.thumbnailUrl,
                                durationMs = item.durationMs,
                                isExplicit = item.isExplicit,
                                sourceLabel = mood.title,
                            )
                        }
                    if (directTracks.isNotEmpty()) {
                        return@runCatching CollectionDetail(
                            id = mood.id,
                            title = mood.title,
                            subtitle = "${directTracks.size} tracks • ${mood.title}",
                            thumbnailUrl = directTracks.first().thumbnailUrl,
                            type = CardType.PLAYLIST,
                            tracks = directTracks,
                        )
                    }
                    val firstCollection = sections.flatMap { it.items }
                        .firstOrNull { it.type == CardType.PLAYLIST || it.type == CardType.ALBUM }
                    if (firstCollection != null) {
                        val detail = fetchCollectionDetail(
                            firstCollection.id,
                            firstCollection.type,
                            mood.title,
                        ).getOrNull()
                        if (detail != null && detail.tracks.isNotEmpty()) {
                            return@runCatching detail.copy(title = mood.title)
                        }
                    }
                }
            }

            val pl = search("${mood.title} mix", SearchFilter.PLAYLISTS)
                .getOrNull()
                ?.playlists
                ?.firstOrNull()
            if (pl != null) {
                val detail = fetchCollectionDetail(pl.id, CardType.PLAYLIST, mood.title).getOrNull()
                if (detail != null && detail.tracks.isNotEmpty()) {
                    return@runCatching detail.copy(title = mood.title)
                }
            }

            val songs = search("${mood.title} music", SearchFilter.SONGS).getOrThrow().songs
            CollectionDetail(
                id = mood.id,
                title = mood.title,
                subtitle = "${songs.size} tracks • ${mood.title}",
                thumbnailUrl = songs.firstOrNull()?.thumbnailUrl.orEmpty(),
                type = CardType.PLAYLIST,
                tracks = songs,
            )
        }
    }

    private fun isCommunityText(title: String, subtitle: String = ""): Boolean {
        return title.lowercase(Locale.ROOT).contains("community") ||
            subtitle.lowercase(Locale.ROOT).contains("community")
    }

    private fun parseHomeSectionsFromJson(
        json: JSONObject,
        sections: MutableList<HomeSection>,
        seenSectionTitles: MutableSet<String>,
        excludeCommunity: Boolean = false,
        fallbackTitle: String? = null,
        maxToAdd: Int = Int.MAX_VALUE,
    ) {
        val candidateShelves = mutableListOf<JSONObject>()
        collectHomeShelves(json, candidateShelves)
        var addedCount = 0

        for (shelf in candidateShelves) {
            if (addedCount >= maxToAdd) break
            val headerObj = shelf.optJSONObject("header")
            val rawTitle = extractRunsText(
                headerObj?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")?.optJSONObject("title")
                    ?: headerObj?.optJSONObject("musicShelfBasicHeaderRenderer")?.optJSONObject("title")
                    ?: headerObj?.optJSONObject("gridHeaderRenderer")?.optJSONObject("title")
                    ?: shelf.optJSONObject("title"),
            ).trim()

            val itemsArray = shelf.optJSONArray("contents")
                ?: shelf.optJSONArray("items")
                ?: continue

            val items = mutableListOf<CardItem>()
            val seenItemIds = mutableSetOf<String>()

            for (j in 0 until itemsArray.length()) {
                val entry = itemsArray.optJSONObject(j) ?: continue
                val twoRow = entry.optJSONObject("musicTwoRowItemRenderer")
                if (twoRow != null) {
                    val card = parseTwoRowHomeCard(twoRow, sections.size, j)
                    if (card != null && seenItemIds.add(card.id)) {
                        items.add(card)
                    }
                    continue
                }
                val responsiveRow = entry.optJSONObject("musicResponsiveListItemRenderer")
                if (responsiveRow != null) {
                    val card = parseResponsiveHomeCard(responsiveRow, sections.size, j)
                    if (card != null && seenItemIds.add(card.id)) {
                        items.add(card)
                    }
                }
            }

            val finalItems = if (excludeCommunity) {
                items.filterNot { isBannedHomeItem(it) }
            } else {
                items
            }
            if (finalItems.size < 2) continue

            val lowerRaw = rawTitle.lowercase(Locale.ROOT)
            val isGenericTitle = rawTitle.isBlank() ||
                lowerRaw == "playlists" ||
                lowerRaw == "featured" ||
                lowerRaw == "featured playlists"
            val resolvedTitle = when {
                !isGenericTitle -> rawTitle
                !fallbackTitle.isNullOrBlank() -> fallbackTitle
                sections.isEmpty() -> "Recommended for you"
                else -> continue
            }
            val normalizedKey = canonicalHomeSectionKey(resolvedTitle)
            if (excludeCommunity && isBannedHomeSection(resolvedTitle)) {
                continue
            }
            if (!seenSectionTitles.add(normalizedKey)) continue

            val style = when {
                finalItems.all { it.type == CardType.ARTIST } -> SectionStyle.ARTIST_CIRCLE
                sections.isEmpty() ||
                    normalizedKey.contains("mix") ||
                    normalizedKey.contains("playlist") ||
                    normalizedKey.contains("featured") ||
                    normalizedKey.contains("recommended") -> SectionStyle.MIX_BADGE
                else -> SectionStyle.STANDARD_SQUARE
            }

            sections.add(
                HomeSection(
                    id = "sec_${sections.size}_${abs(normalizedKey.hashCode())}",
                    title = resolvedTitle,
                    items = finalItems,
                    style = style,
                ),
            )
            addedCount++
        }
    }

    private fun collectHomeShelves(root: Any?, out: MutableList<JSONObject>) {
        when (root) {
            is JSONObject -> {
                val keys = root.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = root.opt(k)
                    if ((k == "musicCarouselShelfRenderer" ||
                            k == "musicImmersiveCarouselShelfRenderer" ||
                            k == "musicShelfRenderer" ||
                            k == "gridRenderer") && v is JSONObject
                    ) {
                        out.add(v)
                    } else {
                        collectHomeShelves(v, out)
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until root.length()) {
                    collectHomeShelves(root.opt(i), out)
                }
            }
        }
    }

    private fun parseTwoRowHomeCard(
        cardRenderer: JSONObject,
        sectionIndex: Int,
        itemIndex: Int,
    ): CardItem? {
        val endpoint = cardRenderer.optJSONObject("navigationEndpoint")
        val playEndpoint = cardRenderer.optJSONObject("thumbnailOverlay")
            ?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")
        val browseId = endpoint?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()
        val watchPlaylistId = endpoint?.optJSONObject("watchPlaylistEndpoint")?.optString("playlistId")
            ?.takeIf { it.isNotBlank() }
            ?: playEndpoint?.optJSONObject("watchPlaylistEndpoint")?.optString("playlistId")
                ?.takeIf { it.isNotBlank() }
            .orEmpty()
        val resolvedBrowseOrListId = browseId.ifBlank { watchPlaylistId }
        val pageType = endpoint?.optJSONObject("browseEndpoint")
            ?.optJSONObject("browseEndpointContextSupportedConfigs")
            ?.optJSONObject("browseEndpointContextMusicConfig")
            ?.optString("pageType").orEmpty()
        val videoId = extractVideoIdFromEndpoint(endpoint)
        val cardTitle = extractRunsText(cardRenderer.optJSONObject("title"))
        if (cardTitle.isBlank()) return null
        val cardSub = extractRunsText(cardRenderer.optJSONObject("subtitle"))
        val thumb = upgradeArtworkUrl(extractBestThumbnail(cardRenderer.optJSONObject("thumbnailRenderer")))
        val type = when {
            videoId != null && watchPlaylistId.isBlank() && browseId.isBlank() -> CardType.TRACK
            pageType == "MUSIC_PAGE_TYPE_ARTIST" || resolvedBrowseOrListId.startsWith("UC") -> CardType.ARTIST
            pageType == "MUSIC_PAGE_TYPE_ALBUM" || resolvedBrowseOrListId.startsWith("MPRE") || resolvedBrowseOrListId.startsWith("OLAK") -> CardType.ALBUM
            resolvedBrowseOrListId.isNotBlank() -> CardType.PLAYLIST
            videoId != null -> CardType.TRACK
            else -> CardType.PLAYLIST
        }
        val resolvedId = when {
            type == CardType.TRACK && videoId != null -> videoId
            resolvedBrowseOrListId.isNotBlank() -> resolvedBrowseOrListId
            videoId != null -> videoId
            else -> "card_${sectionIndex}_$itemIndex"
        }
        return CardItem(
            id = resolvedId,
            title = cardTitle,
            subtitle = cardSub,
            thumbnailUrl = thumb,
            type = type,
            isExplicit = isExplicitBadgePresent(cardRenderer),
            artistId = if (type == CardType.ARTIST) resolvedId else null,
            albumId = if (type == CardType.ALBUM) resolvedId else null,
        )
    }

    private fun parseResponsiveHomeCard(
        row: JSONObject,
        sectionIndex: Int,
        itemIndex: Int,
    ): CardItem? {
        val flexCols = row.optJSONArray("flexColumns") ?: return null
        val titleCol = flexCols.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
        val title = extractRunsText(titleCol)
        if (title.isBlank()) return null

        val subCol = flexCols.optJSONObject(1)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
        val subtext = extractRunsText(subCol)
        val thumb = upgradeArtworkUrl(extractBestThumbnail(row.optJSONObject("thumbnail")))

        val playEndpoint = row.optJSONObject("overlay")
            ?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")
        val navEndpoint = row.optJSONObject("navigationEndpoint")
        val titleEndpoint = titleCol?.optJSONArray("runs")?.optJSONObject(0)?.optJSONObject("navigationEndpoint")

        val videoId = row.optJSONObject("playlistItemData")?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: extractVideoIdFromEndpoint(playEndpoint)
            ?: extractVideoIdFromEndpoint(titleEndpoint)
            ?: extractVideoIdFromEndpoint(navEndpoint)

        val browseObj = navEndpoint?.optJSONObject("browseEndpoint")
            ?: titleEndpoint?.optJSONObject("browseEndpoint")
        val browseId = browseObj?.optString("browseId").orEmpty()
        val pageType = browseObj?.optJSONObject("browseEndpointContextSupportedConfigs")
            ?.optJSONObject("browseEndpointContextMusicConfig")
            ?.optString("pageType").orEmpty()

        val type = when {
            videoId != null -> CardType.TRACK
            pageType == "MUSIC_PAGE_TYPE_ARTIST" || browseId.startsWith("UC") -> CardType.ARTIST
            pageType == "MUSIC_PAGE_TYPE_ALBUM" || browseId.startsWith("MPRE") -> CardType.ALBUM
            browseId.isNotBlank() -> CardType.PLAYLIST
            else -> return null
        }

        val resolvedId = videoId ?: browseId.ifBlank { "row_${sectionIndex}_$itemIndex" }
        return CardItem(
            id = resolvedId,
            title = title,
            subtitle = subtext,
            thumbnailUrl = thumb,
            type = type,
            isExplicit = isExplicitBadgePresent(row),
            artistId = if (type == CardType.ARTIST) browseId else null,
            albumId = if (type == CardType.ALBUM) browseId else null,
        )
    }

    private fun extractContinuationToken(root: JSONObject): String? {
        val contArrays = findArrayByKey(root, "continuations")
        for (arr in contArrays) {
            for (i in 0 until arr.length()) {
                val next = arr.optJSONObject(i)
                    ?.optJSONObject("nextContinuationData")
                    ?.optString("continuation")
                    ?.takeIf { it.isNotBlank() }
                if (next != null) return next
            }
        }
        val contItems = findObjectsByKey(root, "continuationItemRenderer")
        for (item in contItems) {
            val token = item.optJSONObject("continuationEndpoint")
                ?.optJSONObject("continuationCommand")
                ?.optString("token")
                ?.takeIf { it.isNotBlank() }
            if (token != null) return token
        }
        return null
    }

    private fun isVideoThumbForTrack(url: String, videoId: String?): Boolean {
        if (url.isBlank() || videoId.isNullOrBlank()) return false
        val lower = url.lowercase(Locale.ROOT)
        return (lower.contains("i.ytimg.com/vi/") || lower.contains("img.youtube.com/vi/")) &&
            lower.contains("/vi/${videoId.lowercase(Locale.ROOT)}/")
    }

    private fun isBrokenOrPlaceholderThumb(url: String): Boolean {
        val lower = url.lowercase(Locale.ROOT)
        return lower.isBlank() ||
            lower.contains("no_thumbnail") ||
            lower.contains("/img/no_thumbnail")
    }

    private fun isGoogleMusicCoverUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.ROOT)
        return lower.contains("googleusercontent.com") || lower.contains("ggpht.com")
    }

    private fun pickCollectionArtwork(
        candidateA: String,
        candidateB: String,
        firstTrackId: String?,
    ): String {
        val a = candidateA.trim().takeUnless { isBrokenOrPlaceholderThumb(it) }.orEmpty()
        val b = candidateB.trim().takeUnless { isBrokenOrPlaceholderThumb(it) }.orEmpty()
        val aValid = a.isNotBlank() && !isVideoThumbForTrack(a, firstTrackId)
        val bValid = b.isNotBlank() && !isVideoThumbForTrack(b, firstTrackId)
        if (aValid && bValid) {
            // Prefer Google Music square collection artwork over desktop YouTube ytimg playlist thumbnails.
            if (!isGoogleMusicCoverUrl(a) && isGoogleMusicCoverUrl(b)) return b
            return a
        }
        if (aValid) return a
        if (bValid) return b
        return a.ifBlank { b }
    }

    suspend fun fetchCollectionDetail(
        id: String,
        type: CardType,
        fallbackTitle: String,
        fallbackThumbnailUrl: String = "",
    ): Result<CollectionDetail> = withContext(Dispatchers.IO) {
        runCatching {
            val rawId = id.trim()
            val cleanId = rawId.removePrefix("VL").trim()
            val cleanFallbackThumb = upgradeArtworkUrl(fallbackThumbnailUrl.trim())
            val isSyntheticId = cleanId.isBlank() || cleanId.startsWith("card_") || cleanId.startsWith("row_")
            val isListLikeId = !isSyntheticId && (
                cleanId.startsWith("OLAK") ||
                    cleanId.startsWith("PL") ||
                    cleanId.startsWith("RD") ||
                    cleanId.startsWith("UU") ||
                    cleanId.startsWith("FL") ||
                    cleanId.startsWith("LL")
                )

            // 1. Primary NewPipeExtractor fetch for playlists & list-backed albums/singles/EPs
            if (!isSyntheticId && (type == CardType.PLAYLIST || isListLikeId)) {
                val npPlaylist = newPipeResolver.fetchPlaylist(
                    playlistId = cleanId,
                    fallbackTitle = fallbackTitle,
                    type = type,
                )
                if (npPlaylist != null && npPlaylist.tracks.isNotEmpty()) {
                    val firstId = npPlaylist.tracks.firstOrNull()?.id
                    var resolvedThumb = pickCollectionArtwork(npPlaylist.thumbnailUrl, cleanFallbackThumb, firstId)
                    // If neither NewPipe nor the caller gave us a true collection cover, fetch InnerTube header art.
                    if (resolvedThumb.isBlank() || isVideoThumbForTrack(resolvedThumb, firstId)) {
                        val headerBrowseId = when (type) {
                            CardType.ALBUM -> if (cleanId.startsWith("MPRE")) cleanId else "VL$cleanId"
                            else -> if (rawId.startsWith("VL") || rawId.startsWith("RD")) rawId else "VL$cleanId"
                        }
                        val headerThumb = runCatching {
                            val body = JSONObject().put("context", webRemixContext()).put("browseId", headerBrowseId)
                            upgradeArtworkUrl(extractHeaderThumbnail(findHeaderRenderer(postInnerTube("browse", body))))
                        }.getOrDefault("")
                        resolvedThumb = pickCollectionArtwork(headerThumb, resolvedThumb, firstId)
                    }
                    return@runCatching npPlaylist.copy(
                        id = rawId,
                        thumbnailUrl = resolvedThumb,
                        type = type,
                    )
                }
            }

            var title = fallbackTitle
            var subtitle = ""
            var thumb = ""
            val tracks = mutableListOf<Track>()
            val seen = mutableSetOf<String>()
            var embeddedPlaylistId: String? = null

            // 2. InnerTube Music browse (parses modern twoColumnBrowseResultsRenderer + continuations)
            if (!isSyntheticId) {
                val browseId = when (type) {
                    CardType.ARTIST -> if (rawId.startsWith("UC")) rawId else "UC$cleanId"
                    CardType.ALBUM -> when {
                        cleanId.startsWith("MPRE") -> cleanId
                        isListLikeId -> "VL$cleanId"
                        else -> "MPRE$cleanId"
                    }
                    else -> if (rawId.startsWith("VL") || rawId.startsWith("RD")) rawId else "VL$cleanId"
                }

                val firstJson = runCatching {
                    val body = JSONObject().put("context", webRemixContext()).put("browseId", browseId)
                    postInnerTube("browse", body)
                }.getOrNull()

                if (firstJson != null) {
                    val header = findHeaderRenderer(firstJson)
                    title = extractHeaderTitle(header).ifBlank { fallbackTitle }
                    subtitle = extractHeaderSubtitle(header)
                    thumb = upgradeArtworkUrl(extractHeaderThumbnail(header))
                    embeddedPlaylistId = extractCollectionPlaylistId(firstJson, cleanId)

                    parseCollectionTracksFromJson(
                        json = firstJson,
                        collectionId = rawId,
                        collectionTitle = title,
                        collectionThumb = thumb,
                        type = type,
                        tracks = tracks,
                        seen = seen,
                    )

                    // Follow continuation tokens so full albums/playlists load
                    var contToken = extractContinuationToken(firstJson)
                    val seenTokens = mutableSetOf<String>()
                    var page = 0
                    while (!contToken.isNullOrBlank() && page < 4 && tracks.size < 250) {
                        if (!seenTokens.add(contToken)) break
                        val contJson = runCatching {
                            val contBody = JSONObject()
                                .put("context", webRemixContext())
                                .put("continuation", contToken)
                            postInnerTube("browse", contBody)
                        }.getOrNull() ?: break
                        val before = tracks.size
                        parseCollectionTracksFromJson(
                            json = contJson,
                            collectionId = rawId,
                            collectionTitle = title,
                            collectionThumb = thumb,
                            type = type,
                            tracks = tracks,
                            seen = seen,
                        )
                        contToken = extractContinuationToken(contJson)
                        if (tracks.size == before) break
                        page++
                    }
                }
            }

            // 3. If InnerTube returned empty tracks (or no inline list) for an MPRE album/single/EP
            //    or playlist, hand the extracted OLAK/PL/RD playlist ID to NewPipeExtractor.
            if (tracks.isEmpty()) {
                val npTargetId = embeddedPlaylistId?.takeIf { it.isNotBlank() }
                    ?: cleanId.takeIf { isListLikeId }
                if (!npTargetId.isNullOrBlank()) {
                    val npResolved = newPipeResolver.fetchPlaylist(
                        playlistId = npTargetId,
                        fallbackTitle = title.ifBlank { fallbackTitle },
                        type = type,
                    )
                    if (npResolved != null && npResolved.tracks.isNotEmpty()) {
                        val firstId = npResolved.tracks.firstOrNull()?.id
                        val bestThumb = pickCollectionArtwork(
                            pickCollectionArtwork(thumb, cleanFallbackThumb, firstId),
                            npResolved.thumbnailUrl,
                            firstId,
                        )
                        return@runCatching npResolved.copy(
                            id = rawId,
                            title = title.ifBlank { npResolved.title },
                            subtitle = subtitle.ifBlank { npResolved.subtitle },
                            thumbnailUrl = bestThumb,
                            type = type,
                        )
                    }
                }
            }

            // 4. InnerTube `next` queue fallback for RD/RDCLAK/RDTMAK/RDAMPL radio mixes
            if (tracks.isEmpty() && !isSyntheticId) {
                val mixId = embeddedPlaylistId?.takeIf { it.startsWith("RD") || it.startsWith("OLAK") }
                    ?: cleanId.takeIf { it.startsWith("RD") || it.startsWith("OLAK") || it.startsWith("PL") }
                if (!mixId.isNullOrBlank()) {
                    val nextTracks = runCatching {
                        val nextBody = JSONObject()
                            .put("context", webRemixContext())
                            .put("playlistId", mixId)
                            .put("enablePersistentPlaylistPanel", true)
                            .put("isAudioOnly", true)
                        parseUpNextTracks(postInnerTube("next", nextBody), excludeVideoId = "")
                    }.getOrDefault(emptyList())
                    if (nextTracks.isNotEmpty()) {
                        tracks.addAll(nextTracks)
                    }
                }
            }

            // 5. Final NewPipeExtractor search fallback by title (handles stale/region-locked IDs)
            if (tracks.isEmpty() && (title.isNotBlank() || fallbackTitle.isNotBlank())) {
                val searchTitle = title.ifBlank { fallbackTitle }
                val npSearch = newPipeResolver.findAndFetchCollectionByTitle(
                    query = searchTitle,
                    type = type,
                    fallbackTitle = searchTitle,
                )
                if (npSearch != null && npSearch.tracks.isNotEmpty()) {
                    val firstId = npSearch.tracks.firstOrNull()?.id
                    val bestThumb = pickCollectionArtwork(
                        pickCollectionArtwork(thumb, cleanFallbackThumb, firstId),
                        npSearch.thumbnailUrl,
                        firstId,
                    )
                    return@runCatching npSearch.copy(
                        id = rawId,
                        title = title.ifBlank { npSearch.title },
                        subtitle = subtitle.ifBlank { npSearch.subtitle },
                        thumbnailUrl = bestThumb,
                        type = type,
                    )
                }
            }

            if (tracks.isEmpty()) {
                val kind = if (type == CardType.ALBUM) "album or release" else "playlist"
                throw IllegalStateException("Couldn't load tracks for this $kind right now.")
            }

            val firstId = tracks.firstOrNull()?.id
            CollectionDetail(
                id = rawId,
                title = title.ifBlank { fallbackTitle },
                subtitle = subtitle,
                thumbnailUrl = pickCollectionArtwork(thumb, cleanFallbackThumb, firstId),
                type = type,
                tracks = tracks,
            )
        }
    }

    private fun parseCollectionTracksFromJson(
        json: JSONObject,
        collectionId: String,
        collectionTitle: String,
        collectionThumb: String,
        type: CardType,
        tracks: MutableList<Track>,
        seen: MutableSet<String>,
    ) {
        val listContents = findArrayByKey(json, "contents")
        listContents.forEach { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val row = obj.optJSONObject("musicResponsiveListItemRenderer")
                if (row != null) {
                    val playEp = row.optJSONObject("overlay")
                        ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                        ?.optJSONObject("content")
                        ?.optJSONObject("musicPlayButtonRenderer")
                        ?.optJSONObject("playNavigationEndpoint")
                    val videoId = row.optJSONObject("playlistItemData")?.optString("videoId")?.takeIf { it.isNotBlank() }
                        ?: extractVideoIdFromEndpoint(playEp)
                        ?: extractVideoIdFromEndpoint(row.optJSONObject("navigationEndpoint"))
                        ?: continue
                    if (!seen.add(videoId)) continue
                    val flexCols = row.optJSONArray("flexColumns") ?: continue
                    val songTitle = extractRunsText(
                        flexCols.optJSONObject(0)
                            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                            ?.optJSONObject("text"),
                    )
                    val subObj = flexCols.optJSONObject(1)
                        ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                        ?.optJSONObject("text")
                    val parsedMeta = extractArtistAndAlbum(subObj)
                    val fixedDuration = row.optJSONArray("fixedColumns")
                        ?.optJSONObject(0)
                        ?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")
                        ?.optJSONObject("text")
                        ?.let { parseDurationToMs(extractRunsText(it)) }
                        ?: 0L
                    val rowThumb = upgradeArtworkUrl(extractBestThumbnail(row.optJSONObject("thumbnail")))
                    tracks.add(
                        Track(
                            id = videoId,
                            title = songTitle.ifBlank { "Track" },
                            artist = parsedMeta.artist.ifBlank { collectionTitle },
                            artistId = parsedMeta.artistId ?: if (type == CardType.ARTIST) collectionId else null,
                            album = parsedMeta.album ?: if (type == CardType.ALBUM) collectionTitle else null,
                            albumId = parsedMeta.albumId ?: if (type == CardType.ALBUM) collectionId else null,
                            thumbnailUrl = rowThumb.ifBlank { collectionThumb },
                            durationMs = if (parsedMeta.durationMs > 0L) parsedMeta.durationMs else fixedDuration,
                            isExplicit = isExplicitBadgePresent(row),
                            sourceLabel = collectionTitle.ifBlank { "Audio" },
                            isVideo = false,
                        ),
                    )
                    continue
                }

                val pv = obj.optJSONObject("playlistVideoRenderer")
                if (pv != null) {
                    val videoId = pv.optString("videoId").takeIf { it.isNotBlank() } ?: continue
                    if (!seen.add(videoId)) continue
                    val songTitle = extractRunsText(pv.optJSONObject("title"))
                    val artistName = extractRunsText(pv.optJSONObject("shortBylineText"))
                    val lengthSec = pv.optString("lengthSeconds").toLongOrNull() ?: 0L
                    val lengthTextMs = parseDurationToMs(extractRunsText(pv.optJSONObject("lengthText")))
                    val rowThumb = upgradeArtworkUrl(extractBestThumbnail(pv.optJSONObject("thumbnail")))
                    tracks.add(
                        Track(
                            id = videoId,
                            title = songTitle.ifBlank { "Track" },
                            artist = artistName.removeSuffix(" - Topic").trim().ifBlank { collectionTitle },
                            thumbnailUrl = rowThumb.ifBlank { collectionThumb },
                            durationMs = if (lengthSec > 0L) lengthSec * 1000L else lengthTextMs,
                            sourceLabel = collectionTitle.ifBlank { "Audio" },
                            isVideo = false,
                        ),
                    )
                    continue
                }

                val panel = obj.optJSONObject("playlistPanelVideoRenderer")
                if (panel != null) {
                    val videoId = panel.optString("videoId").takeIf { it.isNotBlank() } ?: continue
                    if (!seen.add(videoId)) continue
                    val songTitle = extractRunsText(panel.optJSONObject("title"))
                    val byline = panel.optJSONObject("shortBylineText") ?: panel.optJSONObject("longBylineText")
                    val artistName = extractRunsText(byline).split("•").firstOrNull()?.trim().orEmpty()
                    val artistId = extractBrowseIdFromRuns(byline, "MUSIC_PAGE_TYPE_ARTIST")
                    val durMs = parseDurationToMs(extractRunsText(panel.optJSONObject("lengthText")))
                    val rowThumb = upgradeArtworkUrl(extractBestThumbnail(panel.optJSONObject("thumbnail")))
                    tracks.add(
                        Track(
                            id = videoId,
                            title = songTitle.ifBlank { "Track" },
                            artist = artistName.ifBlank { collectionTitle },
                            artistId = artistId,
                            thumbnailUrl = rowThumb.ifBlank { collectionThumb },
                            durationMs = durMs,
                            sourceLabel = collectionTitle.ifBlank { "Audio" },
                            isVideo = false,
                        ),
                    )
                }
            }
        }
    }

    private fun extractCollectionPlaylistId(json: JSONObject, currentCleanId: String): String? {
        fun isUsableListId(candidate: String): Boolean {
            val clean = candidate.removePrefix("VL").trim()
            return clean.isNotBlank() &&
                !clean.startsWith("MPRE") &&
                (clean.startsWith("OLAK") ||
                    clean.startsWith("PL") ||
                    clean.startsWith("RDCLAK") ||
                    clean.startsWith("RDTMAK") ||
                    clean.startsWith("RDAMPL") ||
                    clean.startsWith("UU") ||
                    clean.startsWith("FL") ||
                    (clean.startsWith("RD") && clean != currentCleanId))
        }

        val candidates = mutableListOf<String>()
        val watchPlEndpoints = findObjectsByKey(json, "watchPlaylistEndpoint")
        for (ep in watchPlEndpoints) {
            val pid = ep.optString("playlistId").trim()
            if (isUsableListId(pid)) candidates.add(pid.removePrefix("VL"))
        }
        val watchEndpoints = findObjectsByKey(json, "watchEndpoint")
        for (ep in watchEndpoints) {
            val pid = ep.optString("playlistId").trim()
            if (isUsableListId(pid)) candidates.add(pid.removePrefix("VL"))
        }
        val urlMatch = EMBEDDED_LIST_ID_REGEX.find(json.toString())?.groupValues?.getOrNull(1)
        if (!urlMatch.isNullOrBlank() && isUsableListId(urlMatch)) {
            candidates.add(urlMatch.removePrefix("VL"))
        }
        // Prefer OLAK (official album/single/EP playlist), then PL, then RD mixes
        return candidates.firstOrNull { it.startsWith("OLAK") }
            ?: candidates.firstOrNull { it.startsWith("PL") }
            ?: candidates.firstOrNull()
    }

    suspend fun fetchArtistDetail(id: String, fallbackTitle: String): Result<ArtistPageData> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanedFallback = fallbackTitle.removeSuffix(" - Topic").trim()
            var channelId = id.trim().takeIf { it.startsWith("UC") && it.length >= 16 }
            var fallbackSearchThumb = ""
            if (channelId == null && cleanedFallback.isNotBlank()) {
                val artistResults = search(cleanedFallback, SearchFilter.ARTISTS)
                    .getOrNull()
                    ?.artists
                    .orEmpty()
                val match = findBestMatchingArtistCard(artistResults, cleanedFallback, requireThumbnail = false)
                    ?: artistResults.singleOrNull()
                channelId = match?.artistId?.takeIf { it.startsWith("UC") && it.length >= 16 }
                    ?: match?.id?.takeIf { it.startsWith("UC") && it.length >= 16 }
                fallbackSearchThumb = match?.thumbnailUrl?.takeIf { it.isNotBlank() }
                    ?.let { upgradeArtworkUrl(it, highRes = true) }
                    .orEmpty()
            }

            val resolvedChannelId = channelId ?: id.trim()

            // Run NewPipeExtractor channel/tab fetch and InnerTube Music browse in parallel
            val (newPipeSnap, innerTubeJson) = coroutineScope {
                val npDeferred = async {
                    if (resolvedChannelId.startsWith("UC") && resolvedChannelId.length >= 16) {
                        newPipeResolver.fetchArtistChannel(resolvedChannelId)
                    } else {
                        null
                    }
                }
                val itDeferred = async {
                    if (resolvedChannelId.startsWith("UC") && resolvedChannelId.length >= 16) {
                        runCatching {
                            val body = JSONObject()
                                .put("context", webRemixContext())
                                .put("browseId", resolvedChannelId)
                            postInnerTube("browse", body)
                        }.getOrNull()
                    } else {
                        null
                    }
                }
                npDeferred.await() to itDeferred.await()
            }

            if (newPipeSnap == null && innerTubeJson == null) {
                throw IllegalStateException("Could not load artist profile")
            }

            val header = innerTubeJson?.let { findHeaderRenderer(it) }
            val headerTitle = extractHeaderTitle(header).removeSuffix(" - Topic").trim()
            val headerThumb = upgradeArtworkUrl(extractHeaderThumbnail(header), highRes = true)
            val headerDesc = extractRunsText(header?.optJSONObject("description")).trim()

            // Extract subscriber & monthly audience labels from InnerTube header
            val subButtonText = header?.optJSONObject("subscriptionButton")
                ?.optJSONObject("subscribeButtonRenderer")
                ?.optJSONObject("longSubscriberCountText")
                ?.let { extractRunsText(it) }
                ?: header?.optJSONObject("subscriptionButton")
                    ?.optJSONObject("subscribeButtonRenderer")
                    ?.optJSONObject("shortSubscriberCountText")
                    ?.let { extractRunsText(it) }
                ?: ""
            val monthlyAudienceRaw = header?.optJSONObject("monthlyListenerCount")
                ?.let { extractRunsText(it) }
                .orEmpty()
                .trim()

            // Parse InnerTube shelves (Songs, Albums, Singles & EPs, Videos, Playlists)
            val itSongs = mutableListOf<Track>()
            val itAlbums = mutableListOf<CardItem>()
            val itSingles = mutableListOf<CardItem>()
            val itVideos = mutableListOf<Track>()
            val itPlaylists = mutableListOf<CardItem>()
            var itAboutDesc = headerDesc

            if (innerTubeJson != null) {
                if (itAboutDesc.isBlank()) {
                    val descShelf = findObjectsByKey(innerTubeJson, "musicDescriptionShelfRenderer").firstOrNull()
                    itAboutDesc = extractRunsText(descShelf?.optJSONObject("description")).trim()
                }
                val shelves = mutableListOf<JSONObject>()
                collectHomeShelves(innerTubeJson, shelves)
                val seenSongIds = mutableSetOf<String>()
                val seenVideoIds = mutableSetOf<String>()
                val seenAlbumIds = mutableSetOf<String>()
                val seenSingleIds = mutableSetOf<String>()
                val seenPlIds = mutableSetOf<String>()

                for (shelf in shelves) {
                    val headerObj = shelf.optJSONObject("header")
                    val shelfTitle = extractRunsText(
                        headerObj?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")?.optJSONObject("title")
                            ?: headerObj?.optJSONObject("musicShelfBasicHeaderRenderer")?.optJSONObject("title")
                            ?: shelf.optJSONObject("title"),
                    ).trim().lowercase(Locale.ROOT)
                    val contents = shelf.optJSONArray("contents") ?: continue

                    val isSongsShelf = shelfTitle.contains("song")
                    val isSinglesShelf = shelfTitle.contains("single") || shelfTitle.contains("ep")
                    val isAlbumsShelf = shelfTitle.contains("album") && !isSinglesShelf
                    val isVideosShelf = shelfTitle.contains("video")
                    val isPlaylistsShelf = shelfTitle.contains("playlist") || shelfTitle.contains("featured")

                    for (j in 0 until contents.length()) {
                        val entry = contents.optJSONObject(j) ?: continue
                        val row = entry.optJSONObject("musicResponsiveListItemRenderer")
                        if (row != null) {
                            val playEp = row.optJSONObject("overlay")
                                ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                                ?.optJSONObject("content")
                                ?.optJSONObject("musicPlayButtonRenderer")
                                ?.optJSONObject("playNavigationEndpoint")
                            val videoId = row.optJSONObject("playlistItemData")?.optString("videoId")?.takeIf { it.isNotBlank() }
                                ?: extractVideoIdFromEndpoint(playEp)
                                ?: extractVideoIdFromEndpoint(row.optJSONObject("navigationEndpoint"))
                                ?: continue
                            val flexCols = row.optJSONArray("flexColumns") ?: continue
                            val songTitle = extractRunsText(
                                flexCols.optJSONObject(0)
                                    ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                                    ?.optJSONObject("text"),
                            )
                            val subObj = flexCols.optJSONObject(1)
                                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                                ?.optJSONObject("text")
                            val parsedMeta = extractArtistAndAlbum(subObj)
                            val fixedDur = row.optJSONArray("fixedColumns")
                                ?.optJSONObject(0)
                                ?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")
                                ?.optJSONObject("text")
                                ?.let { parseDurationToMs(extractRunsText(it)) }
                                ?: 0L
                            val rowThumb = upgradeArtworkUrl(extractBestThumbnail(row.optJSONObject("thumbnail")))
                            val track = Track(
                                id = videoId,
                                title = songTitle.ifBlank { "Track" },
                                artist = parsedMeta.artist.ifBlank { headerTitle.ifBlank { cleanedFallback } },
                                artistId = parsedMeta.artistId ?: resolvedChannelId,
                                album = parsedMeta.album,
                                albumId = parsedMeta.albumId,
                                thumbnailUrl = rowThumb.ifBlank { headerThumb },
                                durationMs = if (parsedMeta.durationMs > 0L) parsedMeta.durationMs else fixedDur,
                                isExplicit = isExplicitBadgePresent(row),
                                sourceLabel = headerTitle.ifBlank { cleanedFallback },
                                isVideo = isVideosShelf,
                            )
                            if (isVideosShelf) {
                                if (seenVideoIds.add(track.id)) itVideos.add(track)
                            } else if (isSongsShelf || (!isAlbumsShelf && !isSinglesShelf && !isPlaylistsShelf)) {
                                if (seenSongIds.add(track.id)) itSongs.add(track)
                            }
                            continue
                        }

                        val twoRow = entry.optJSONObject("musicTwoRowItemRenderer") ?: continue
                        val card = parseTwoRowHomeCard(twoRow, shelves.indexOf(shelf), j) ?: continue
                        when {
                            isVideosShelf && card.type == CardType.TRACK -> {
                                if (seenVideoIds.add(card.id)) {
                                    itVideos.add(
                                        Track(
                                            id = card.id,
                                            title = card.title,
                                            artist = card.subtitle.split("•").firstOrNull()?.trim()
                                                ?.takeIf { it.isNotBlank() }
                                                ?: headerTitle.ifBlank { cleanedFallback },
                                            artistId = resolvedChannelId,
                                            thumbnailUrl = card.thumbnailUrl,
                                            isExplicit = card.isExplicit,
                                            sourceLabel = headerTitle.ifBlank { cleanedFallback },
                                            isVideo = true,
                                        ),
                                    )
                                }
                            }
                            isSinglesShelf || (card.type == CardType.ALBUM && card.subtitle.contains("single", ignoreCase = true)) -> {
                                if (seenSingleIds.add(card.id)) itSingles.add(card)
                            }
                            isAlbumsShelf || card.type == CardType.ALBUM -> {
                                if (seenAlbumIds.add(card.id)) itAlbums.add(card)
                            }
                            isPlaylistsShelf || card.type == CardType.PLAYLIST -> {
                                if (seenPlIds.add(card.id)) itPlaylists.add(card)
                            }
                        }
                    }
                }
            }

            // Merge NewPipeExtractor snapshot + InnerTube data
            val finalName = headerTitle
                .ifBlank { newPipeSnap?.name.orEmpty() }
                .ifBlank { cleanedFallback.ifBlank { "Artist" } }
            val avatarFallback = newPipeSnap?.avatarUrl.orEmpty()
            val finalHeroImage = when {
                headerThumb.isNotBlank() && (!isUltraWideBannerUrl(headerThumb) || avatarFallback.isBlank()) -> headerThumb
                avatarFallback.isNotBlank() -> avatarFallback
                headerThumb.isNotBlank() -> headerThumb
                else -> newPipeSnap?.bannerUrl.orEmpty().ifBlank { fallbackSearchThumb }
            }
            val finalDescription = newPipeSnap?.description?.takeIf { it.isNotBlank() }
                ?: itAboutDesc
            val finalSubscribersCount = newPipeSnap?.subscriberCount ?: -1L
            val finalSubscribersLabel = when {
                finalSubscribersCount > 0L -> formatCompactMetric(finalSubscribersCount)
                subButtonText.isNotBlank() -> extractCompactCountToken(subButtonText)
                else -> ""
            }
            val finalMonthlyLabel = extractCompactCountToken(monthlyAudienceRaw)

            val finalSongs = if (itSongs.isNotEmpty()) {
                itSongs
            } else {
                newPipeSnap?.topTracks.orEmpty()
            }.distinctBy { it.id }

            val finalAlbums = if (itAlbums.isNotEmpty()) {
                itAlbums
            } else {
                newPipeSnap?.albums.orEmpty()
            }.distinctBy { it.id }

            val finalSingles = itSingles.distinctBy { it.id }

            val finalVideos = (itVideos + newPipeSnap?.videos.orEmpty())
                .distinctBy { it.id }
                .take(16)

            val finalPlaylists = if (itPlaylists.isNotEmpty()) {
                itPlaylists
            } else {
                newPipeSnap?.playlists.orEmpty()
            }.distinctBy { it.id }

            val newRelease = (finalAlbums + finalSingles).firstOrNull()
            val totalReleases = finalAlbums.size + finalSingles.size
            val songsCountLabel = if (finalSongs.isNotEmpty()) "${finalSongs.size}+" else ""
            val albumsCountLabel = if (totalReleases > 0) "$totalReleases+" else ""

            ArtistPageData(
                id = resolvedChannelId,
                name = finalName,
                heroImageUrl = finalHeroImage,
                description = finalDescription,
                subscriberCount = finalSubscribersCount,
                subscribersLabel = finalSubscribersLabel,
                monthlyListenersLabel = finalMonthlyLabel,
                songsCountLabel = songsCountLabel,
                albumsCountLabel = albumsCountLabel,
                isVerified = newPipeSnap?.isVerified ?: false,
                newRelease = newRelease,
                topSongs = finalSongs,
                albums = finalAlbums,
                singlesAndEps = finalSingles,
                videos = finalVideos,
                playlists = finalPlaylists,
                fetchedViaNewPipe = newPipeSnap != null,
            )
        }
    }

    private fun formatCompactMetric(value: Long): String {
        return when {
            value >= 1_000_000_000L -> String.format(Locale.US, "%.1fB", value / 1_000_000_000.0).removeSuffix(".0B") + if (value % 1_000_000_000L < 50_000_000L) "B" else ""
            value >= 1_000_000L -> {
                val m = value / 1_000_000.0
                if (m >= 100) "${m.toInt()}M" else String.format(Locale.US, "%.1fM", m).replace(".0M", "M")
            }
            value >= 1_000L -> {
                val k = value / 1_000.0
                if (k >= 100) "${k.toInt()}K" else String.format(Locale.US, "%.1fK", k).replace(".0K", "K")
            }
            else -> value.toString()
        }
    }

    private fun extractCompactCountToken(raw: String): String {
        if (raw.isBlank()) return ""
        return Regex("""\b(\d+(?:\.\d+)?[KMBkmb]?)\b""").find(raw)?.groupValues?.getOrNull(1)?.uppercase(Locale.ROOT).orEmpty()
    }

    suspend fun fetchArtistProfile(artistId: String?, fallbackName: String): Result<ArtistProfileInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanedName = fallbackName.removeSuffix(" - Topic").trim()
            val realId = artistId?.trim()?.takeIf { it.startsWith("UC") && it.length >= 16 }
            var resolvedName = cleanedName
            var resolvedId = realId
            var resolvedThumb = ""

            if (realId != null) {
                runCatching {
                    val body = JSONObject().put("context", webRemixContext()).put("browseId", realId)
                    val json = postInnerTube("browse", body)
                    val header = findHeaderRenderer(json)
                    val headerName = extractHeaderTitle(header).removeSuffix(" - Topic").trim()
                    val nameMatchesTarget = cleanedName.isBlank() ||
                        headerName.isBlank() ||
                        doesArtistNameMatch(headerName, cleanedName)
                    if (nameMatchesTarget) {
                        if (headerName.isNotBlank()) resolvedName = headerName
                        val rawHeaderThumb = upgradeArtworkUrl(extractHeaderThumbnail(header), highRes = true)
                        if (rawHeaderThumb.isNotBlank() && !isUltraWideBannerUrl(rawHeaderThumb)) {
                            resolvedThumb = rawHeaderThumb
                        }
                    } else {
                        // Channel ID belonged to an uploader/label/other creator, not the requested artist
                        resolvedId = null
                    }
                }
            }

            val searchName = resolvedName.ifBlank { cleanedName }
            if (resolvedThumb.isBlank() && searchName.isNotBlank()) {
                val artistCards = search(searchName, SearchFilter.ARTISTS)
                    .getOrNull()
                    ?.artists
                    .orEmpty()
                val match = findBestMatchingArtistCard(artistCards, searchName, requireThumbnail = true)
                if (match != null) {
                    if (resolvedId.isNullOrBlank()) {
                        resolvedId = match.artistId?.takeIf { it.isNotBlank() } ?: match.id.takeIf { it.startsWith("UC") }
                    }
                    if (resolvedName.isBlank()) {
                        resolvedName = match.title
                    }
                    resolvedThumb = upgradeArtworkUrl(match.thumbnailUrl, highRes = true)
                }
            }

            if (resolvedThumb.isBlank() && !resolvedId.isNullOrBlank()) {
                val npSnap = newPipeResolver.fetchArtistChannel(resolvedId)
                if (npSnap != null && npSnap.avatarUrl.isNotBlank()) {
                    val snapMatches = searchName.isBlank() ||
                        npSnap.name.isBlank() ||
                        doesArtistNameMatch(npSnap.name, searchName)
                    if (snapMatches) {
                        if (resolvedName.isBlank() && npSnap.name.isNotBlank()) {
                            resolvedName = npSnap.name
                        }
                        resolvedThumb = upgradeArtworkUrl(npSnap.avatarUrl, highRes = true)
                    }
                }
            }

            ArtistProfileInfo(
                name = resolvedName.ifBlank { fallbackName },
                artistId = resolvedId,
                imageUrl = resolvedThumb,
            )
        }
    }

    suspend fun fetchTrackArtistProfiles(
        videoId: String,
        artistId: String?,
        artistString: String,
    ): Result<List<ArtistProfileInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val bodyNext = JSONObject()
                .put("context", webRemixContext())
                .put("videoId", videoId)
                .put("enablePersistentPlaylistPanel", true)
            val jsonNext = postInnerTube("next", bodyNext)

            val discovered = mutableListOf<Pair<String, String?>>()
            val contents = findArrayByKey(jsonNext, "contents")
            contents.forEach { arr ->
                for (i in 0 until arr.length()) {
                    val renderer = arr.optJSONObject(i)?.optJSONObject("playlistPanelVideoRenderer") ?: continue
                    if (renderer.optString("videoId") == videoId) {
                        val byline = renderer.optJSONObject("shortBylineText") ?: renderer.optJSONObject("longBylineText")
                        discovered.addAll(extractArtistsFromRuns(byline))
                    }
                }
            }

            val cleanedFull = artistString.split("•").firstOrNull()?.trim().orEmpty()
            val expectedNames = parseArtistNamesFallback(cleanedFull)
            val usableDiscovered = discovered
                .distinctBy { (name, id) -> id ?: name.lowercase(Locale.ROOT) }
                .filter { (dName, _) ->
                    val normD = normalizeArtistMatchKey(dName)
                    normD != "various artists" && (
                        expectedNames.isEmpty() ||
                            expectedNames.any { expected -> doesArtistNameMatch(dName, expected) }
                        )
                }
                .take(4)

            val candidatePairs: List<Pair<String, String?>> = if (usableDiscovered.isNotEmpty()) {
                usableDiscovered
            } else {
                val splitNames = expectedNames.take(4)
                if (splitNames.size <= 1) {
                    val singleName = splitNames.firstOrNull() ?: cleanedFull
                    if (singleName.isBlank()) emptyList() else listOf(singleName to artistId)
                } else {
                    val primaryProfile = artistId?.let { fetchArtistProfile(it, cleanedFull).getOrNull() }
                    if (primaryProfile != null && doesArtistNameMatch(primaryProfile.name, cleanedFull)) {
                        return@runCatching listOf(primaryProfile)
                    }
                    splitNames.mapIndexed { idx, name ->
                        val matchedId = if (idx == 0 && (primaryProfile == null || doesArtistNameMatch(primaryProfile.name, name))) {
                            artistId
                        } else {
                            null
                        }
                        name to matchedId
                    }
                }
            }

            if (candidatePairs.isEmpty()) return@runCatching emptyList()

            coroutineScope {
                candidatePairs.map { (name, id) ->
                    async {
                        fetchArtistProfile(id, name).getOrElse {
                            ArtistProfileInfo(name = name, artistId = id, imageUrl = "")
                        }.let { info ->
                            if (info.name.isBlank()) info.copy(name = name) else info
                        }
                    }
                }.awaitAll()
            }
        }
    }

    private fun extractArtistsFromRuns(textObj: JSONObject?): List<Pair<String, String?>> {
        val runs = textObj?.optJSONArray("runs") ?: return emptyList()
        val artists = mutableListOf<Pair<String, String?>>()
        for (i in 0 until runs.length()) {
            val run = runs.optJSONObject(i) ?: continue
            val text = run.optString("text")
            if (text.contains("•")) break
            val browse = run.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint") ?: continue
            val browseId = browse.optString("browseId").takeIf { it.isNotBlank() } ?: continue
            val pageType = browse.optJSONObject("browseEndpointContextSupportedConfigs")
                ?.optJSONObject("browseEndpointContextMusicConfig")
                ?.optString("pageType").orEmpty()
            if (pageType == "MUSIC_PAGE_TYPE_ARTIST" || (pageType.isBlank() && browseId.startsWith("UC"))) {
                val cleanName = text.trim()
                if (cleanName.isNotBlank()) {
                    artists.add(cleanName to browseId)
                }
            }
        }
        return artists
    }

    suspend fun fetchUpNext(videoId: String): Result<List<Track>> = withContext(Dispatchers.IO) {
        runCatching {
            val radioBody = JSONObject()
                .put("context", webRemixContext())
                .put("videoId", videoId)
                .put("playlistId", "RDAMVM$videoId")
                .put("enablePersistentPlaylistPanel", true)
                .put("isAudioOnly", true)
            val radioTracks = runCatching {
                parseUpNextTracks(postInnerTube("next", radioBody), videoId)
            }.getOrDefault(emptyList())
            if (radioTracks.isNotEmpty()) {
                return@runCatching radioTracks
            }

            val fallbackBody = JSONObject()
                .put("context", webRemixContext())
                .put("videoId", videoId)
                .put("enablePersistentPlaylistPanel", true)
                .put("isAudioOnly", true)
            parseUpNextTracks(postInnerTube("next", fallbackBody), videoId)
        }
    }

    private fun parseUpNextTracks(json: JSONObject, excludeVideoId: String): List<Track> {
        val tracks = mutableListOf<Track>()
        val seen = mutableSetOf<String>()
        val queueContents = findArrayByKey(json, "contents")
        queueContents.forEach { arr ->
            for (i in 0 until arr.length()) {
                val renderer = arr.optJSONObject(i)?.optJSONObject("playlistPanelVideoRenderer") ?: continue
                val id = renderer.optString("videoId")
                if (id.isBlank() || id == excludeVideoId || !seen.add(id)) continue
                val title = extractRunsText(renderer.optJSONObject("title"))
                val shortByline = renderer.optJSONObject("shortBylineText")
                    ?: renderer.optJSONObject("longBylineText")
                val artist = extractRunsText(shortByline).split("•").firstOrNull()?.trim().orEmpty()
                val artistId = extractBrowseIdFromRuns(shortByline, "MUSIC_PAGE_TYPE_ARTIST")
                val durationStr = extractRunsText(renderer.optJSONObject("lengthText"))
                val thumb = upgradeArtworkUrl(extractBestThumbnail(renderer.optJSONObject("thumbnail")))
                val navEndpoint = renderer.optJSONObject("navigationEndpoint")
                val videoType = extractMusicVideoType(navEndpoint)
                val isVideo = videoType == "MUSIC_VIDEO_TYPE_OMV" ||
                    videoType == "MUSIC_VIDEO_TYPE_UGC" ||
                    videoType == "MUSIC_VIDEO_TYPE_LIVE"
                if (title.isNotBlank()) {
                    tracks.add(
                        Track(
                            id = id,
                            title = title,
                            artist = artist.ifBlank { "Unknown artist" },
                            artistId = artistId,
                            thumbnailUrl = thumb,
                            durationMs = parseDurationToMs(durationStr),
                            sourceLabel = if (isVideo) "Video" else "Audio",
                            isVideo = isVideo,
                        ),
                    )
                }
            }
        }
        val audioOnlyTracks = tracks.filter { !it.isVideo }
        return if (audioOnlyTracks.isNotEmpty()) audioOnlyTracks else tracks
    }

    suspend fun resolveAudioStreamUrl(
        videoId: String,
        excludedSources: Set<String> = emptySet(),
        allowHls: Boolean = true,
        audioOnly: Boolean = true,
        m4aOnly: Boolean = false,
    ): Result<ResolvedStream> = withContext(Dispatchers.IO) {
        runCatching {
            val diagnostics = mutableListOf<String>()
            // Audio-version tracks strictly stream audio-only formats (never video HLS or muxed video)
            val effectiveAllowHls = if (audioOnly || m4aOnly) false else allowHls
            val effectiveAllowMuxed = !audioOnly && !m4aOnly

            // 1. Primary: NewPipeExtractor (descrambles YouTube signatures & n-params)
            val npStream = newPipeResolver.resolveAudioStream(
                videoId = videoId,
                excludedSources = excludedSources,
                allowHls = effectiveAllowHls,
                allowMuxed = effectiveAllowMuxed,
                m4aOnly = m4aOnly,
                probeStreamFn = { url, ua, headers -> probeByteRange(url, ua, headers) },
                probeHlsFn = { url, ua, headers -> probeHlsManifest(url, ua, headers) },
                diagnostics = diagnostics,
            )
            if (npStream != null) {
                return@runCatching npStream
            }

            // 2. Fallback: Direct InnerTube /player clients (ANDROID_VR & IOS avoid PO-token 403s)
            val innerTubeStream = resolveFromInnerTubeClients(
                videoId = videoId,
                excludedSources = excludedSources,
                allowHls = effectiveAllowHls,
                m4aOnly = m4aOnly,
                diagnostics = diagnostics,
            )
            if (innerTubeStream != null) {
                return@runCatching innerTubeStream
            }

            // 3. Fallback: Piped API instances
            val customPiped = customPipedInstanceProvider()?.trim()?.trimEnd('/')
            val pipedList = buildList {
                if (!customPiped.isNullOrBlank()) add(customPiped)
                addAll(defaultPipedInstances)
            }.distinct()

            for (instance in pipedList) {
                val sourceKey = "Piped:${instance.substringAfter("://")}"
                if (sourceKey in excludedSources) continue
                val stream = resolveFromPiped(instance, videoId, sourceKey, effectiveAllowHls, m4aOnly, diagnostics)
                if (stream != null) return@runCatching stream
            }

            // 4. Fallback: Invidious API instances
            for (instance in defaultInvidiousInstances) {
                val sourceKey = "Invidious:${instance.substringAfter("://")}"
                if (sourceKey in excludedSources) continue
                val stream = resolveFromInvidious(instance, videoId, sourceKey, m4aOnly, diagnostics)
                if (stream != null) return@runCatching stream
            }

            val detail = diagnostics.take(5).joinToString("; ")
            throw IllegalStateException(
                if (detail.isNotBlank()) "No playable stream ($detail)" else "No playable stream found for this track",
            )
        }
    }

    suspend fun resolveVideoStreamUrl(
        videoId: String,
        maxHeight: Int = 720,
        allowHls: Boolean = true,
    ): Result<ResolvedStream> = withContext(Dispatchers.IO) {
        runCatching {
            val diagnostics = mutableListOf<String>()

            // 1. Primary: NewPipeExtractor video-only MP4 / muxed / HLS
            val npVideo = newPipeResolver.resolveVideoStream(
                videoId = videoId,
                maxHeight = maxHeight,
                allowHls = allowHls,
                probeStreamFn = { url, ua, headers -> probeByteRange(url, ua, headers) },
                probeHlsFn = { url, ua, headers -> probeHlsManifest(url, ua, headers) },
                diagnostics = diagnostics,
            )
            if (npVideo != null) {
                return@runCatching npVideo
            }

            // 2. Fallback: Direct InnerTube /player clients (ANDROID_VR & IOS)
            val innerTubeVideo = resolveVideoFromInnerTubeClients(
                videoId = videoId,
                maxHeight = maxHeight,
                allowHls = allowHls,
                diagnostics = diagnostics,
            )
            if (innerTubeVideo != null) {
                return@runCatching innerTubeVideo
            }

            // 3. Fallback: Piped API instances
            val customPiped = customPipedInstanceProvider()?.trim()?.trimEnd('/')
            val pipedList = buildList {
                if (!customPiped.isNullOrBlank()) add(customPiped)
                addAll(defaultPipedInstances)
            }.distinct()

            for (instance in pipedList) {
                val sourceKey = "PipedVideo:${instance.substringAfter("://")}"
                val stream = resolveVideoFromPiped(instance, videoId, sourceKey, maxHeight, allowHls, diagnostics)
                if (stream != null) return@runCatching stream
            }

            val detail = diagnostics.take(4).joinToString("; ")
            throw IllegalStateException(
                if (detail.isNotBlank()) "No playable video ($detail)" else "No playable music video found",
            )
        }
    }

    suspend fun searchMusicVideoIdViaNewPipe(
        title: String,
        artist: String,
        durationMs: Long = 0L,
    ): String? = withContext(Dispatchers.IO) {
        newPipeResolver.searchMusicVideoId(title, artist, durationMs)
    }

    private suspend fun resolveVideoFromInnerTubeClients(
        videoId: String,
        maxHeight: Int,
        allowHls: Boolean,
        diagnostics: MutableList<String>,
    ): ResolvedStream? {
        val vd = getVisitorData()
        val country = Locale.getDefault().country.ifBlank { "US" }
        data class ClientSpec(
            val sourceKey: String,
            val clientName: String,
            val clientNameHeader: String,
            val clientVersion: String,
            val userAgent: String,
            val extraFields: JSONObject,
        )
        val clients = listOf(
            ClientSpec(
                sourceKey = "InnerTubeVideo_ANDROID_VR",
                clientName = "ANDROID_VR",
                clientNameHeader = "28",
                clientVersion = "1.71.26",
                userAgent = "com.google.android.apps.youtube.vr.oculus/1.71.26 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
                extraFields = JSONObject()
                    .put("deviceMake", "Oculus")
                    .put("deviceModel", "Quest 3")
                    .put("osName", "Android")
                    .put("osVersion", "12L")
                    .put("androidSdkVersion", 32),
            ),
            ClientSpec(
                sourceKey = "InnerTubeVideo_IOS",
                clientName = "IOS",
                clientNameHeader = "5",
                clientVersion = "20.10.4",
                userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
                extraFields = JSONObject()
                    .put("deviceMake", "Apple")
                    .put("deviceModel", "iPhone16,2")
                    .put("osName", "iPhone")
                    .put("osVersion", "18.3.2.22D82"),
            ),
        )

        fun heightScore(h: Int): Int = if (h <= 0) -10_000 else if (h <= maxHeight) (h + 10_000) * 10 else (maxHeight - (h - maxHeight)) * 10

        for (spec in clients) {
            val res = runCatching {
                val clientObj = JSONObject()
                    .put("clientName", spec.clientName)
                    .put("clientVersion", spec.clientVersion)
                    .put("hl", resolveClientLanguage())
                    .put("gl", country)
                    .put("visitorData", vd)
                spec.extraFields.keys().forEach { k -> clientObj.put(k, spec.extraFields.get(k)) }

                val body = JSONObject()
                    .put("context", JSONObject().put("client", clientObj))
                    .put("videoId", videoId)
                    .put("contentCheckOk", true)
                    .put("racyCheckOk", true)

                val req = Request.Builder()
                    .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                    .header("User-Agent", spec.userAgent)
                    .header("Content-Type", "application/json")
                    .header("X-YouTube-Client-Name", spec.clientNameHeader)
                    .header("X-YouTube-Client-Version", spec.clientVersion)
                    .header("X-Goog-Visitor-Id", vd)
                    .header("Accept", "application/json")
                    .post(body.toString().toRequestBody(jsonMediaType))
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        diagnostics.add("${spec.sourceKey}: HTTP ${resp.code}")
                        return@runCatching null
                    }
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val streaming = json.optJSONObject("streamingData") ?: return@runCatching null

                    val candidates = mutableListOf<Triple<Int, String, String>>()
                    val adaptive = streaming.optJSONArray("adaptiveFormats")
                    if (adaptive != null) {
                        for (i in 0 until adaptive.length()) {
                            val f = adaptive.optJSONObject(i) ?: continue
                            val mime = f.optString("mimeType")
                            if (!mime.startsWith("video/")) continue
                            val url = f.optString("url")
                            if (url.isBlank()) continue
                            val h = f.optInt("height", 0)
                            val lowerMime = mime.lowercase(Locale.ROOT)
                            val codecBonus = when {
                                lowerMime.contains("av01") || lowerMime.contains("av1") -> -4_000
                                lowerMime.contains("avc") -> 3_000
                                lowerMime.contains("mp4") -> 2_000
                                lowerMime.contains("vp9") -> 1_500
                                else -> 0
                            }
                            val ext = if (lowerMime.contains("webm")) "webm" else "mp4"
                            candidates.add(Triple(heightScore(h) + codecBonus + 1_000, url, ext))
                        }
                    }
                    val muxed = streaming.optJSONArray("formats")
                    if (muxed != null) {
                        for (i in 0 until muxed.length()) {
                            val f = muxed.optJSONObject(i) ?: continue
                            val mime = f.optString("mimeType")
                            if (!mime.startsWith("video/")) continue
                            val url = f.optString("url")
                            if (url.isBlank()) continue
                            val h = f.optInt("height", 0)
                            val lowerMime = mime.lowercase(Locale.ROOT)
                            val codecBonus = when {
                                lowerMime.contains("av01") || lowerMime.contains("av1") -> -4_000
                                lowerMime.contains("avc") -> 3_000
                                lowerMime.contains("mp4") -> 2_000
                                else -> 0
                            }
                            val ext = if (lowerMime.contains("webm")) "webm" else "mp4"
                            candidates.add(Triple(heightScore(h) + codecBonus, url, ext))
                        }
                    }

                    for ((_, url, ext) in candidates.sortedByDescending { it.first }.take(3)) {
                        val code = probeByteRange(url, spec.userAgent, emptyMap())
                        if (code == 200 || code == 206) {
                            return@runCatching ResolvedStream(
                                url = url,
                                userAgent = spec.userAgent,
                                isLocal = false,
                                source = spec.sourceKey,
                                requestHeaders = emptyMap(),
                                extension = ext,
                            )
                        }
                    }

                    if (allowHls) {
                        val hls = streaming.optString("hlsManifestUrl")
                        if (hls.isNotBlank() && probeHlsManifest(hls, spec.userAgent, emptyMap()) in 200..299) {
                            return@runCatching ResolvedStream(
                                url = hls,
                                userAgent = spec.userAgent,
                                isLocal = false,
                                source = spec.sourceKey,
                                requestHeaders = emptyMap(),
                                isHls = true,
                            )
                        }
                    }
                    null
                }
            }.onFailure { err ->
                diagnostics.add("${spec.sourceKey}: ${err.message?.take(40) ?: "err"}")
            }.getOrNull()
            if (res != null) return res
        }
        return null
    }

    private fun resolveVideoFromPiped(
        base: String,
        videoId: String,
        sourceKey: String,
        maxHeight: Int,
        allowHls: Boolean,
        diagnostics: MutableList<String>,
    ): ResolvedStream? {
        return runCatching {
            val req = Request.Builder()
                .url("$base/streams/$videoId")
                .header("User-Agent", webUserAgent)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    diagnostics.add("$sourceKey: HTTP ${resp.code}")
                    return null
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val videoStreams = json.optJSONArray("videoStreams")
                if (videoStreams != null) {
                    val candidates = mutableListOf<Triple<Int, String, String>>()
                    for (i in 0 until videoStreams.length()) {
                        val s = videoStreams.optJSONObject(i) ?: continue
                        val url = s.optString("url")
                        if (url.isBlank()) continue
                        val mime = s.optString("mimeType")
                        val h = s.optInt("height", 0)
                        val mp4Bonus = if (mime.contains("mp4", ignoreCase = true)) 20000 else 0
                        val scoreH = if (h <= 0) -1 else if (h <= maxHeight) h + 10000 else maxHeight - (h - maxHeight)
                        val ext = if (mime.contains("webm", ignoreCase = true)) "webm" else "mp4"
                        candidates.add(Triple(mp4Bonus + scoreH, url, ext))
                    }
                    for ((_, url, ext) in candidates.sortedByDescending { it.first }.take(4)) {
                        val code = probeByteRange(url, webUserAgent, emptyMap())
                        if (code == 200 || code == 206) {
                            return ResolvedStream(
                                url = url,
                                userAgent = webUserAgent,
                                isLocal = false,
                                source = sourceKey,
                                extension = ext,
                            )
                        }
                    }
                }
                if (allowHls) {
                    val hls = json.optString("hls")
                    if (hls.isNotBlank() && probeHlsManifest(hls, webUserAgent, emptyMap()) in 200..299) {
                        return ResolvedStream(
                            url = hls,
                            userAgent = webUserAgent,
                            isLocal = false,
                            source = sourceKey,
                            isHls = true,
                        )
                    }
                }
                null
            }
        }.onFailure { err ->
            diagnostics.add("$sourceKey: ${err.message?.take(40) ?: "err"}")
        }.getOrNull()
    }

    /**
     * Returns an ordered list of direct progressive M4A download candidates starting with
     * NewPipeExtractor (single fetchPage call), followed by InnerTube ANDROID_VR / IOS / ANDROID,
     * and optional Piped / Invidious fallback mirrors.
     */
    suspend fun resolveDownloadCandidates(
        videoId: String,
        audioOnly: Boolean = true,
        includeMirrors: Boolean = false,
        m4aOnly: Boolean = true,
    ): Result<List<ResolvedStream>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val diagnostics = mutableListOf<String>()
                val candidates = mutableListOf<ResolvedStream>()
                val seenUrls = mutableSetOf<String>()

                fun addUnique(stream: ResolvedStream) {
                    if (stream.url.isNotBlank() && seenUrls.add(stream.url)) {
                        candidates.add(stream)
                    }
                }

                if (!includeMirrors) {
                    // 1. Primary: NewPipeExtractor progressive M4A audio streams
                    newPipeResolver.resolveDownloadCandidates(
                        videoId = videoId,
                        diagnostics = diagnostics,
                        allowMuxed = !audioOnly && !m4aOnly,
                        m4aOnly = m4aOnly,
                    ).forEach(::addUnique)

                    // 2. Direct InnerTube /player clients (ANDROID_VR & IOS avoid PO-token 403s)
                    collectInnerTubeDownloadCandidates(videoId, m4aOnly, diagnostics).forEach(::addUnique)
                }

                // 3. Piped API instances (fallback mirrors or when direct extraction returned nothing)
                if (includeMirrors || candidates.isEmpty()) {
                    val customPiped = customPipedInstanceProvider()?.trim()?.trimEnd('/')
                    val pipedList = buildList {
                        if (!customPiped.isNullOrBlank()) add(customPiped)
                        addAll(defaultPipedInstances)
                    }.distinct()
                    for (instance in pipedList.take(3)) {
                        val sourceKey = "Piped:${instance.substringAfter("://")}"
                        collectPipedDownloadCandidates(instance, videoId, sourceKey, m4aOnly, diagnostics).forEach(::addUnique)
                        if (candidates.size >= 8) break
                    }
                }

                // 4. Invidious API instances (last resort mirrors)
                if ((includeMirrors && candidates.size < 4) || candidates.isEmpty()) {
                    for (instance in defaultInvidiousInstances.take(2)) {
                        val sourceKey = "Invidious:${instance.substringAfter("://")}"
                        collectInvidiousDownloadCandidates(instance, videoId, sourceKey, m4aOnly, diagnostics).forEach(::addUnique)
                    }
                }

                if (candidates.isEmpty()) {
                    val detail = diagnostics.take(5).joinToString("; ")
                    throw IllegalStateException(
                        if (detail.isNotBlank()) "No download stream ($detail)" else "No download stream found",
                    )
                }
                candidates
            }
        }

    private fun isM4aMime(mime: String): Boolean {
        val lower = mime.lowercase(Locale.ROOT)
        return (lower.contains("mp4") || lower.contains("m4a") || lower.contains("aac")) &&
            !lower.contains("webm") &&
            !lower.contains("opus") &&
            !lower.contains("ogg")
    }

    private suspend fun collectInnerTubeDownloadCandidates(
        videoId: String,
        m4aOnly: Boolean,
        diagnostics: MutableList<String>,
    ): List<ResolvedStream> {
        val out = mutableListOf<ResolvedStream>()
        val vd = getVisitorData()
        val lang = Locale.getDefault().language.ifBlank { "en" }
        val country = Locale.getDefault().country.ifBlank { "US" }

        data class ClientSpec(
            val sourceKey: String,
            val clientName: String,
            val header: String,
            val version: String,
            val ua: String,
            val extra: JSONObject,
        )

        val clients = listOf(
            ClientSpec(
                sourceKey = "InnerTube_ANDROID_VR",
                clientName = "ANDROID_VR",
                header = "28",
                version = "1.71.26",
                ua = "com.google.android.apps.youtube.vr.oculus/1.71.26 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
                extra = JSONObject()
                    .put("deviceMake", "Oculus")
                    .put("deviceModel", "Quest 3")
                    .put("osName", "Android")
                    .put("osVersion", "12L")
                    .put("androidSdkVersion", 32),
            ),
            ClientSpec(
                sourceKey = "InnerTube_IOS",
                clientName = "IOS",
                header = "5",
                version = "20.10.4",
                ua = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
                extra = JSONObject()
                    .put("deviceMake", "Apple")
                    .put("deviceModel", "iPhone16,2")
                    .put("osName", "iPhone")
                    .put("osVersion", "18.3.2.22D82"),
            ),
            ClientSpec(
                sourceKey = "InnerTube_ANDROID",
                clientName = "ANDROID",
                header = "3",
                version = "20.10.38",
                ua = "com.google.android.youtube/20.10.38 (Linux; U; Android 15; en_US) gzip",
                extra = JSONObject()
                    .put("androidSdkVersion", 35),
            ),
        )

        for (spec in clients) {
            runCatching {
                val clientObj = JSONObject()
                    .put("clientName", spec.clientName)
                    .put("clientVersion", spec.version)
                    .put("hl", resolveClientLanguage())
                    .put("gl", country)
                    .put("visitorData", vd)
                spec.extra.keys().forEach { k -> clientObj.put(k, spec.extra.get(k)) }

                val body = JSONObject()
                    .put("context", JSONObject().put("client", clientObj))
                    .put("videoId", videoId)
                    .put("contentCheckOk", true)
                    .put("racyCheckOk", true)

                val req = Request.Builder()
                    .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                    .header("User-Agent", spec.ua)
                    .header("Content-Type", "application/json")
                    .header("X-YouTube-Client-Name", spec.header)
                    .header("X-YouTube-Client-Version", spec.version)
                    .header("X-Goog-Visitor-Id", vd)
                    .header("Accept", "application/json")
                    .post(body.toString().toRequestBody(jsonMediaType))
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        diagnostics.add("${spec.sourceKey}: HTTP ${resp.code}")
                        return@use
                    }
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val adaptive = json.optJSONObject("streamingData")?.optJSONArray("adaptiveFormats") ?: return@use
                    val parsed = mutableListOf<Triple<Int, String, String>>()
                    for (i in 0 until adaptive.length()) {
                        val f = adaptive.optJSONObject(i) ?: continue
                        val mime = f.optString("mimeType")
                        if (!mime.startsWith("audio/")) continue
                        if (m4aOnly && !isM4aMime(mime)) continue
                        val url = f.optString("url")
                        if (url.isBlank()) continue
                        val ext = if (mime.contains("webm", ignoreCase = true) || mime.contains("opus", ignoreCase = true)) "webm" else "m4a"
                        val bonus = if (ext == "m4a") 100000 else 0
                        parsed.add(Triple(f.optInt("bitrate", 0) + bonus, url, ext))
                    }
                    parsed.sortedByDescending { it.first }.take(4).forEach { (_, url, ext) ->
                        out.add(
                            ResolvedStream(
                                url = url,
                                userAgent = spec.ua,
                                isLocal = false,
                                source = spec.sourceKey,
                                extension = ext,
                            ),
                        )
                    }
                }
            }.onFailure { err ->
                diagnostics.add("${spec.sourceKey}: ${err.message?.take(40) ?: "err"}")
            }
        }
        return out
    }

    private fun collectPipedDownloadCandidates(
        base: String,
        videoId: String,
        sourceKey: String,
        m4aOnly: Boolean,
        diagnostics: MutableList<String>,
    ): List<ResolvedStream> {
        return runCatching {
            val req = Request.Builder()
                .url("$base/streams/$videoId")
                .header("User-Agent", webUserAgent)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    diagnostics.add("$sourceKey: HTTP ${resp.code}")
                    return@use emptyList()
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val arr = json.optJSONArray("audioStreams") ?: return@use emptyList()
                val parsed = mutableListOf<Triple<Int, String, String>>()
                for (i in 0 until arr.length()) {
                    val s = arr.optJSONObject(i) ?: continue
                    if (s.optBoolean("videoOnly", false)) continue
                    val url = s.optString("url")
                    if (url.isBlank()) continue
                    val mime = s.optString("mimeType")
                    if (m4aOnly && !isM4aMime(mime)) continue
                    val ext = if (mime.contains("webm", ignoreCase = true) || mime.contains("opus", ignoreCase = true)) "webm" else "m4a"
                    val bonus = if (ext == "m4a") 100000 else 0
                    parsed.add(Triple(s.optInt("bitrate", 0) + bonus, url, ext))
                }
                parsed.sortedByDescending { it.first }.take(4).map { (_, url, ext) ->
                    ResolvedStream(url = url, userAgent = webUserAgent, source = sourceKey, extension = ext)
                }
            }
        }.onFailure { err ->
            diagnostics.add("$sourceKey: ${err.message?.take(40) ?: "err"}")
        }.getOrDefault(emptyList())
    }

    private fun collectInvidiousDownloadCandidates(
        base: String,
        videoId: String,
        sourceKey: String,
        m4aOnly: Boolean,
        diagnostics: MutableList<String>,
    ): List<ResolvedStream> {
        return runCatching {
            val req = Request.Builder()
                .url("$base/api/v1/videos/$videoId")
                .header("User-Agent", webUserAgent)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    diagnostics.add("$sourceKey: HTTP ${resp.code}")
                    return@use emptyList()
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val arr = json.optJSONArray("adaptiveFormats") ?: return@use emptyList()
                val parsed = mutableListOf<Triple<Int, String, String>>()
                for (i in 0 until arr.length()) {
                    val f = arr.optJSONObject(i) ?: continue
                    val type = f.optString("type")
                    if (!type.startsWith("audio/")) continue
                    if (m4aOnly && !isM4aMime(type)) continue
                    val url = f.optString("url")
                    if (url.isBlank()) continue
                    val ext = if (type.contains("webm", ignoreCase = true) || type.contains("opus", ignoreCase = true)) "webm" else "m4a"
                    val bonus = if (ext == "m4a") 100000 else 0
                    parsed.add(Triple((f.optString("bitrate").toIntOrNull() ?: 0) + bonus, url, ext))
                }
                parsed.sortedByDescending { it.first }.take(4).map { (_, url, ext) ->
                    ResolvedStream(url = url, userAgent = webUserAgent, source = sourceKey, extension = ext)
                }
            }
        }.onFailure { err ->
            diagnostics.add("$sourceKey: ${err.message?.take(40) ?: "err"}")
        }.getOrDefault(emptyList())
    }

    private fun resolveFromPiped(
        base: String,
        videoId: String,
        sourceKey: String,
        allowHls: Boolean,
        m4aOnly: Boolean,
        diagnostics: MutableList<String>,
    ): ResolvedStream? {
        return runCatching {
            val req = Request.Builder()
                .url("$base/streams/$videoId")
                .header("User-Agent", webUserAgent)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    diagnostics.add("$sourceKey: HTTP ${resp.code}")
                    return null
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val audioStreams = json.optJSONArray("audioStreams")
                if (audioStreams != null) {
                    val candidates = mutableListOf<Triple<Int, String, String>>()
                    for (i in 0 until audioStreams.length()) {
                        val s = audioStreams.optJSONObject(i) ?: continue
                        if (s.optBoolean("videoOnly", false)) continue
                        val url = s.optString("url")
                        if (url.isBlank()) continue
                        val mime = s.optString("mimeType")
                        if (m4aOnly && !isM4aMime(mime)) continue
                        val bitrate = s.optInt("bitrate", 0)
                        val ext = if (mime.contains("webm", ignoreCase = true) || mime.contains("opus", ignoreCase = true)) "webm" else "m4a"
                        val bonus = if (ext == "m4a") 100000 else 0
                        candidates.add(Triple(bitrate + bonus, url, ext))
                    }
                    for ((_, url, ext) in candidates.sortedByDescending { it.first }.take(4)) {
                        val code = probeByteRange(url, webUserAgent, emptyMap())
                        if (code == 200 || code == 206) {
                            return ResolvedStream(
                                url = url,
                                userAgent = webUserAgent,
                                isLocal = false,
                                source = sourceKey,
                                extension = ext,
                            )
                        }
                    }
                }
                if (allowHls && !m4aOnly) {
                    val hls = json.optString("hls")
                    if (hls.isNotBlank() && probeHlsManifest(hls, webUserAgent, emptyMap()) in 200..299) {
                        return ResolvedStream(
                            url = hls,
                            userAgent = webUserAgent,
                            isLocal = false,
                            source = sourceKey,
                            isHls = true,
                        )
                    }
                }
                null
            }
        }.onFailure { err ->
            diagnostics.add("$sourceKey: ${err.message?.take(40) ?: "err"}")
        }.getOrNull()
    }

    private fun resolveFromInvidious(
        base: String,
        videoId: String,
        sourceKey: String,
        m4aOnly: Boolean,
        diagnostics: MutableList<String>,
    ): ResolvedStream? {
        return runCatching {
            val req = Request.Builder()
                .url("$base/api/v1/videos/$videoId")
                .header("User-Agent", webUserAgent)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    diagnostics.add("$sourceKey: HTTP ${resp.code}")
                    return null
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val adaptive = json.optJSONArray("adaptiveFormats") ?: return null
                val candidates = mutableListOf<Triple<Int, String, String>>()
                for (i in 0 until adaptive.length()) {
                    val f = adaptive.optJSONObject(i) ?: continue
                    val type = f.optString("type")
                    if (!type.startsWith("audio/")) continue
                    if (m4aOnly && !isM4aMime(type)) continue
                    val url = f.optString("url")
                    if (url.isBlank()) continue
                    val bitrate = f.optString("bitrate").toIntOrNull() ?: 0
                    val ext = if (type.contains("webm", ignoreCase = true) || type.contains("opus", ignoreCase = true)) "webm" else "m4a"
                    val bonus = if (ext == "m4a") 100000 else 0
                    candidates.add(Triple(bitrate + bonus, url, ext))
                }
                for ((_, url, ext) in candidates.sortedByDescending { it.first }.take(4)) {
                    val code = probeByteRange(url, webUserAgent, emptyMap())
                    if (code == 200 || code == 206) {
                        return ResolvedStream(
                            url = url,
                            userAgent = webUserAgent,
                            isLocal = false,
                            source = sourceKey,
                            extension = ext,
                        )
                    }
                }
                null
            }
        }.onFailure { err ->
            diagnostics.add("$sourceKey: ${err.message?.take(40) ?: "err"}")
        }.getOrNull()
    }

    private suspend fun resolveFromInnerTubeClients(
        videoId: String,
        excludedSources: Set<String>,
        allowHls: Boolean,
        m4aOnly: Boolean,
        diagnostics: MutableList<String>,
    ): ResolvedStream? {
        val vd = getVisitorData()
        val lang = Locale.getDefault().language.ifBlank { "en" }
        val country = Locale.getDefault().country.ifBlank { "US" }

        data class PlayerClientSpec(
            val sourceKey: String,
            val clientName: String,
            val clientNameHeader: String,
            val clientVersion: String,
            val userAgent: String,
            val extraFields: JSONObject,
        )

        val clients = listOf(
            PlayerClientSpec(
                sourceKey = "InnerTube_ANDROID_VR",
                clientName = "ANDROID_VR",
                clientNameHeader = "28",
                clientVersion = "1.71.26",
                userAgent = "com.google.android.apps.youtube.vr.oculus/1.71.26 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
                extraFields = JSONObject()
                    .put("deviceMake", "Oculus")
                    .put("deviceModel", "Quest 3")
                    .put("osName", "Android")
                    .put("osVersion", "12L")
                    .put("androidSdkVersion", 32),
            ),
            PlayerClientSpec(
                sourceKey = "InnerTube_IOS",
                clientName = "IOS",
                clientNameHeader = "5",
                clientVersion = "20.10.4",
                userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
                extraFields = JSONObject()
                    .put("deviceMake", "Apple")
                    .put("deviceModel", "iPhone16,2")
                    .put("osName", "iPhone")
                    .put("osVersion", "18.3.2.22D82"),
            ),
        )

        for (spec in clients) {
            if (spec.sourceKey in excludedSources) continue
            val result = runCatching {
                val clientObj = JSONObject()
                    .put("clientName", spec.clientName)
                    .put("clientVersion", spec.clientVersion)
                    .put("hl", resolveClientLanguage())
                    .put("gl", country)
                    .put("visitorData", vd)
                spec.extraFields.keys().forEach { k -> clientObj.put(k, spec.extraFields.get(k)) }

                val body = JSONObject()
                    .put("context", JSONObject().put("client", clientObj))
                    .put("videoId", videoId)
                    .put("contentCheckOk", true)
                    .put("racyCheckOk", true)

                val req = Request.Builder()
                    .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                    .header("User-Agent", spec.userAgent)
                    .header("Content-Type", "application/json")
                    .header("X-YouTube-Client-Name", spec.clientNameHeader)
                    .header("X-YouTube-Client-Version", spec.clientVersion)
                    .header("X-Goog-Visitor-Id", vd)
                    .header("Accept", "application/json")
                    .post(body.toString().toRequestBody(jsonMediaType))
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        diagnostics.add("${spec.sourceKey}: HTTP ${resp.code}")
                        return@runCatching null
                    }
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val streaming = json.optJSONObject("streamingData") ?: return@runCatching null
                    val adaptive = streaming.optJSONArray("adaptiveFormats")
                    if (adaptive != null) {
                        val candidates = mutableListOf<Triple<Int, String, String>>()
                        for (i in 0 until adaptive.length()) {
                            val f = adaptive.optJSONObject(i) ?: continue
                            val mime = f.optString("mimeType")
                            if (!mime.startsWith("audio/")) continue
                            if (m4aOnly && !isM4aMime(mime)) continue
                            val url = f.optString("url")
                            if (url.isBlank()) continue
                            val bitrate = f.optInt("bitrate", 0)
                            val ext = if (mime.contains("webm", ignoreCase = true) || mime.contains("opus", ignoreCase = true)) "webm" else "m4a"
                            val bonus = if (ext == "m4a") 100000 else 0
                            candidates.add(Triple(bitrate + bonus, url, ext))
                        }
                        for ((_, url, ext) in candidates.sortedByDescending { it.first }.take(5)) {
                            val code = probeByteRange(url, spec.userAgent, emptyMap())
                            if (code == 200 || code == 206) {
                                return@runCatching ResolvedStream(
                                    url = url,
                                    userAgent = spec.userAgent,
                                    isLocal = false,
                                    source = spec.sourceKey,
                                    requestHeaders = emptyMap(),
                                    extension = ext,
                                )
                            }
                            diagnostics.add("${spec.sourceKey}: HTTP $code")
                        }
                    }
                    if (allowHls) {
                        val hls = streaming.optString("hlsManifestUrl")
                        if (hls.isNotBlank() && probeHlsManifest(hls, spec.userAgent, emptyMap()) in 200..299) {
                            return@runCatching ResolvedStream(
                                url = hls,
                                userAgent = spec.userAgent,
                                isLocal = false,
                                source = spec.sourceKey,
                                requestHeaders = emptyMap(),
                                isHls = true,
                            )
                        }
                    }
                    null
                }
            }.onFailure { err ->
                diagnostics.add("${spec.sourceKey}: ${err.message?.take(40) ?: "err"}")
            }.getOrNull()
            if (result != null) return result
        }
        return null
    }

    private fun probeByteRange(url: String, userAgent: String, headers: Map<String, String>): Int {
        return runCatching {
            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Range", "bytes=0-1023")
                .header("Accept", "*/*")
                .header("Accept-Encoding", "identity")
            headers.forEach { (k, v) -> reqBuilder.header(k, v) }
            httpClient.newCall(reqBuilder.build()).execute().use { it.code }
        }.getOrDefault(0)
    }

    private fun probeHlsManifest(url: String, userAgent: String, headers: Map<String, String>): Int {
        return runCatching {
            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Accept", "*/*")
            headers.forEach { (k, v) -> reqBuilder.header(k, v) }
            httpClient.newCall(reqBuilder.build()).execute().use { it.code }
        }.getOrDefault(0)
    }

    private data class ParsedTrackMeta(
        val artist: String = "",
        val artistId: String? = null,
        val album: String? = null,
        val albumId: String? = null,
        val durationMs: Long = 0L,
    )

    private fun extractArtistAndAlbum(textObj: JSONObject?): ParsedTrackMeta {
        val runs = textObj?.optJSONArray("runs") ?: return ParsedTrackMeta()
        val artistNames = mutableListOf<String>()
        var artistId: String? = null
        var album: String? = null
        var albumId: String? = null
        var durationMs = 0L
        var section = 0
        var artistSection: Int? = null

        for (i in 0 until runs.length()) {
            val run = runs.optJSONObject(i) ?: continue
            val text = run.optString("text").trim()
            if (text.isBlank()) continue
            if (text == "•") {
                section++
                continue
            }
            if (text.lowercase(Locale.ROOT) in SEPARATOR_TOKENS) continue
            val browse = run.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
            val browseId = browse?.optString("browseId")?.takeIf { it.isNotBlank() }
            val pageType = browse?.optJSONObject("browseEndpointContextSupportedConfigs")
                ?.optJSONObject("browseEndpointContextMusicConfig")
                ?.optString("pageType").orEmpty()

            val maybeDur = parseDurationToMs(text)
            if (maybeDur > 0L) {
                durationMs = maybeDur
                continue
            }
            if (pageType == "MUSIC_PAGE_TYPE_ARTIST" || (browseId != null && browseId.startsWith("UC"))) {
                artistNames.add(text)
                if (artistId == null) artistId = browseId
                if (artistSection == null) artistSection = section
                continue
            }
            if (pageType == "MUSIC_PAGE_TYPE_ALBUM" || (browseId != null && browseId.startsWith("MPRE"))) {
                album = text
                albumId = browseId
                continue
            }
            val lower = text.lowercase(Locale.ROOT)
            if (lower in SKIP_SUBTITLE_TOKENS ||
                lower.endsWith("views") ||
                lower.endsWith("plays") ||
                lower.endsWith("subscribers") ||
                lower.endsWith("listeners")
            ) {
                continue
            }
            if (artistSection == null && (section == 0 || section == 1)) {
                artistSection = section
            }
            if (artistSection == section) {
                artistNames.add(text)
            }
        }
        return ParsedTrackMeta(
            artist = artistNames
                .map { it.trim().trim(',', '&') }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase(Locale.ROOT) }
                .joinToString(", "),
            artistId = artistId,
            album = album,
            albumId = albumId,
            durationMs = durationMs,
        )
    }

    private fun extractMusicVideoType(endpoint: JSONObject?): String? {
        return endpoint?.optJSONObject("watchEndpoint")
            ?.optJSONObject("watchEndpointMusicSupportedConfigs")
            ?.optJSONObject("watchEndpointMusicConfig")
            ?.optString("musicVideoType")
            ?.takeIf { it.isNotBlank() }
    }

    private fun isExplicitBadgePresent(obj: JSONObject?): Boolean {
        val badges = obj?.optJSONArray("badges") ?: obj?.optJSONArray("subtitleBadges") ?: return false
        for (i in 0 until badges.length()) {
            val iconType = badges.optJSONObject(i)
                ?.optJSONObject("musicInlineBadgeRenderer")
                ?.optJSONObject("icon")
                ?.optString("iconType").orEmpty()
            if (iconType == "MUSIC_EXPLICIT_BADGE") return true
        }
        return false
    }

    private fun findObjectsByKey(root: Any?, key: String): List<JSONObject> {
        val result = mutableListOf<JSONObject>()
        when (root) {
            is JSONObject -> {
                val keys = root.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = root.opt(k)
                    if (k == key && v is JSONObject) {
                        result.add(v)
                    }
                    result.addAll(findObjectsByKey(v, key))
                }
            }
            is JSONArray -> {
                for (i in 0 until root.length()) {
                    result.addAll(findObjectsByKey(root.opt(i), key))
                }
            }
        }
        return result
    }

    private fun findArrayByKey(json: JSONObject, key: String): List<JSONArray> {
        val result = mutableListOf<JSONArray>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = json.opt(k)
            if (k == key && v is JSONArray) {
                result.add(v)
            }
            if (v is JSONObject) {
                result.addAll(findArrayByKey(v, key))
            } else if (v is JSONArray) {
                for (i in 0 until v.length()) {
                    val elem = v.opt(i)
                    if (elem is JSONObject) {
                        result.addAll(findArrayByKey(elem, key))
                    }
                }
            }
        }
        return result
    }

    private fun extractRunsText(obj: JSONObject?): String {
        if (obj == null) return ""
        val runs = obj.optJSONArray("runs")
        if (runs != null) {
            val sb = StringBuilder()
            for (i in 0 until runs.length()) {
                sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
            }
            return sb.toString().trim()
        }
        return obj.optString("simpleText", "")
    }

    private fun extractVideoIdFromEndpoint(endpoint: JSONObject?): String? {
        if (endpoint == null) return null
        val watch = endpoint.optJSONObject("watchEndpoint")
        val videoId = watch?.optString("videoId")?.takeIf { it.isNotBlank() }
        if (videoId != null) return videoId
        val navigation = endpoint.optJSONObject("command")?.optJSONObject("watchEndpoint")
        return navigation?.optString("videoId")?.takeIf { it.isNotBlank() }
    }

    private fun extractBrowseIdFromRuns(obj: JSONObject?, targetPageType: String): String? {
        val runs = obj?.optJSONArray("runs") ?: return null
        for (i in 0 until runs.length()) {
            val run = runs.optJSONObject(i) ?: continue
            val browse = run.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint") ?: continue
            val browseId = browse.optString("browseId").takeIf { it.isNotBlank() } ?: continue
            val pageType = browse.optJSONObject("browseEndpointContextSupportedConfigs")
                ?.optJSONObject("browseEndpointContextMusicConfig")
                ?.optString("pageType").orEmpty()
            if (pageType == targetPageType || pageType.isBlank()) {
                return browseId
            }
        }
        return null
    }

    private fun extractBestThumbnail(renderer: JSONObject?): String {
        if (renderer == null) return ""
        val thumbs = renderer.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
            ?: renderer.optJSONObject("thumbnails")?.optJSONArray("thumbnails")
            ?: renderer.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            ?: renderer.optJSONArray("thumbnails")
            ?: return ""
        var bestUrl = ""
        var maxPixels = -1
        for (i in 0 until thumbs.length()) {
            val t = thumbs.optJSONObject(i) ?: continue
            val url = t.optString("url")
            val w = t.optInt("width", 0)
            val h = t.optInt("height", 0)
            val pixels = w * h
            if (pixels >= maxPixels && url.isNotBlank()) {
                maxPixels = pixels
                bestUrl = url
            }
        }
        if (bestUrl.isBlank() && thumbs.length() > 0) {
            bestUrl = thumbs.optJSONObject(0)?.optString("url").orEmpty()
        }
        return bestUrl
    }

    private fun findHeaderRenderer(json: JSONObject): JSONObject? {
        val headerObj = json.optJSONObject("header")
        if (headerObj != null) {
            return headerObj.optJSONObject("musicImmersiveHeaderRenderer")
                ?: headerObj.optJSONObject("musicDetailHeaderRenderer")
                ?: headerObj.optJSONObject("musicEditablePlaylistDetailHeaderRenderer")
                ?: headerObj.optJSONObject("musicVisualHeaderRenderer")
                ?: headerObj.optJSONObject("musicResponsiveHeaderRenderer")
                ?: headerObj
        }
        return findObjectsByKey(json, "musicResponsiveHeaderRenderer").firstOrNull()
            ?: findObjectsByKey(json, "musicEditablePlaylistDetailHeaderRenderer").firstOrNull()
            ?: findObjectsByKey(json, "musicDetailHeaderRenderer").firstOrNull()
            ?: findObjectsByKey(json, "musicImmersiveHeaderRenderer").firstOrNull()
            ?: findObjectsByKey(json, "musicVisualHeaderRenderer").firstOrNull()
    }

    private fun extractHeaderTitle(header: JSONObject?): String {
        if (header == null) return ""
        return extractRunsText(
            header.optJSONObject("title")
                ?: header.optJSONObject("header")
                    ?.optJSONObject("musicDetailHeaderRenderer")
                    ?.optJSONObject("title"),
        )
    }

    private fun extractHeaderSubtitle(header: JSONObject?): String {
        if (header == null) return ""
        return extractRunsText(
            header.optJSONObject("subtitle")
                ?: header.optJSONObject("description")
                ?: header.optJSONObject("header")
                    ?.optJSONObject("musicDetailHeaderRenderer")
                    ?.optJSONObject("subtitle"),
        )
    }

    private fun extractHeaderThumbnail(header: JSONObject?): String {
        if (header == null) return ""
        return extractBestThumbnail(header.optJSONObject("foregroundThumbnail"))
            .ifBlank { extractBestThumbnail(header.optJSONObject("thumbnail")) }
            .ifBlank {
                extractBestThumbnail(
                    header.optJSONObject("header")
                        ?.optJSONObject("musicDetailHeaderRenderer")
                        ?.optJSONObject("thumbnail"),
                )
            }
    }

    private fun parseDurationToMs(text: String): Long {
        if (!DURATION_REGEX.matches(text.trim())) return 0L
        val parts = text.trim().split(":")
        return when (parts.size) {
            2 -> (parts[0].toLongOrNull() ?: 0L) * 60000L + (parts[1].toLongOrNull() ?: 0L) * 1000L
            3 -> (parts[0].toLongOrNull() ?: 0L) * 3600000L + (parts[1].toLongOrNull() ?: 0L) * 60000L + (parts[2].toLongOrNull() ?: 0L) * 1000L
            else -> 0L
        }
    }

    companion object {
        private const val CLIENT_VERSION_WEB_REMIX = "1.20250101.01.00"
        private const val DEFAULT_VISITOR_DATA = "CgtzY3MyV3hldGZ1ayj3t-e2BjIKCgJVUxIEGgAgEg%3D%3D"
        private val VISITOR_DATA_REGEX = Regex(""""VISITOR_DATA":"([^"]+)"""")
        private val SAPISID_REGEX = Regex("""(?:^|;\s*)(?:__Secure-3PAPISID|SAPISID)=([^;]+)""")
        private val EMBEDDED_LIST_ID_REGEX = Regex("""[?&]list=((?:OLAK|PL|RDCLAK|RDTMAK|RDAMPL|UU|FL)[A-Za-z0-9_-]+)""")
        private val DURATION_REGEX = Regex("""^\d{1,2}:\d{2}(?::\d{2})?$""")
        private val VIDEO_VIEWS_REGEX = Regex("""\d[\d.,]*[KMB]?\s+views\b""", RegexOption.IGNORE_CASE)
        private val SKIP_SUBTITLE_TOKENS = setOf("song", "video", "single", "ep", "album", "playlist", "podcast")
        private val SEPARATOR_TOKENS = setOf(",", "&", "and", "feat.", "ft.", "featuring", "•", "|", "-")

        fun encodeQuery(value: String): String = URLEncoder.encode(value, "UTF-8")

        private val artistSplitRegex = Regex(
            """\s*(?:,|&|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\bwith\b|×|\s+x\s+|/)\s*""",
            RegexOption.IGNORE_CASE,
        )

        fun canonicalHomeSectionKey(title: String): String {
            val normalized = title.lowercase(Locale.ROOT)
                .replace(Regex("\\s+"), " ")
                .trim()
            return when (normalized) {
                "new music videos", "music videos" -> "music videos"
                else -> normalized
            }
        }

        fun isBannedHomeSection(title: String): Boolean {
            val lower = title.lowercase(Locale.ROOT)
                .replace(Regex("\\s+"), " ")
                .trim()
            return lower.contains("community") ||
                lower.contains("user playlist") ||
                lower.contains("fan playlist") ||
                lower.contains("listener playlist") ||
                lower.contains("top artist") ||
                lower.contains("top hits") ||
                lower.contains("tip hits") ||
                lower.contains("video chart") ||
                lower.contains("keep listening") ||
                lower.contains("listen again") ||
                lower.contains("recently played") ||
                lower.contains("recent plays")
        }

        fun isBannedHomeItem(item: CardItem): Boolean {
            val lowerTitle = item.title.lowercase(Locale.ROOT)
            val lowerSub = item.subtitle.lowercase(Locale.ROOT)
            if (lowerTitle.contains("community") ||
                lowerSub.contains("community") ||
                lowerTitle.contains("top hits") ||
                lowerTitle.contains("tip hits") ||
                lowerSub.contains("top hits") ||
                lowerTitle.contains("top artist") ||
                lowerSub.contains("top artist")
            ) {
                return true
            }
            if (item.type != CardType.PLAYLIST) return false

            val isOfficialOwned = lowerSub.contains("youtube music") ||
                item.id.startsWith("VLRDCLAK") ||
                item.id.startsWith("RDCLAK") ||
                item.id.startsWith("VLRDTMAK") ||
                item.id.startsWith("RDTMAK") ||
                item.id.startsWith("VLOLAK") ||
                item.id.startsWith("OLAK") ||
                item.id.startsWith("VLRD") ||
                item.id.startsWith("RD")

            if (isOfficialOwned) return false

            val isUserPlaylistId = item.id.startsWith("VLPL") || item.id.startsWith("PL")
            val looksLikeCommunitySub = lowerSub.contains("user playlist") ||
                lowerSub.startsWith("playlist •") ||
                lowerSub.startsWith("by ") ||
                VIDEO_VIEWS_REGEX.containsMatchIn(lowerSub)

            return isUserPlaylistId || looksLikeCommunitySub
        }

        private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
        private val NON_ALNUM_SPACE_REGEX = Regex("[^\\p{L}\\p{N} ]")
        private val ARTIST_SUFFIX_REGEX = Regex("""(?:\s*-\s*topic|\s+vevo|\s+official)$""", RegexOption.IGNORE_CASE)

        fun normalizeArtistMatchKey(raw: String): String {
            if (raw.isBlank()) return ""
            val cleaned = ARTIST_SUFFIX_REGEX.replace(raw.trim(), "").trim()
            val decomposed = java.text.Normalizer.normalize(cleaned, java.text.Normalizer.Form.NFD)
            val ascii = DIACRITICS_REGEX.replace(decomposed, "")
            return NON_ALNUM_SPACE_REGEX.replace(ascii.lowercase(Locale.ROOT), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        fun doesArtistNameMatch(candidateName: String, targetName: String): Boolean {
            val c = normalizeArtistMatchKey(candidateName)
            val t = normalizeArtistMatchKey(targetName)
            if (c.isBlank() || t.isBlank()) return false
            if (c == t) return true
            val cCompact = c.replace(" ", "")
            val tCompact = t.replace(" ", "")
            if (cCompact == tCompact && cCompact.length >= 2) return true
            if (t.length >= 4 && (c.startsWith("$t ") || c.endsWith(" $t"))) return true
            if (c.length >= 4 && (t.startsWith("$c ") || t.endsWith(" $c"))) return true
            val cTokens = c.split(" ").filter { it.length >= 2 }.toSet()
            val tTokens = t.split(" ").filter { it.length >= 2 }.toSet()
            if (cTokens.isEmpty() || tTokens.isEmpty()) return false
            val overlap = cTokens.intersect(tTokens).size
            return overlap > 0 && overlap * 2 >= maxOf(cTokens.size, tTokens.size)
        }

        fun findBestMatchingArtistCard(
            cards: List<CardItem>,
            targetName: String,
            requireThumbnail: Boolean = true,
        ): CardItem? {
            val targetKey = normalizeArtistMatchKey(targetName)
            if (targetKey.isBlank()) return null
            val targetCompact = targetKey.replace(" ", "")
            val pool = cards.filter { card ->
                card.title.isNotBlank() && (!requireThumbnail || card.thumbnailUrl.isNotBlank())
            }
            if (pool.isEmpty()) return null

            return pool.firstOrNull {
                normalizeArtistMatchKey(it.title) == targetKey && !isUltraWideBannerUrl(it.thumbnailUrl)
            } ?: pool.firstOrNull {
                normalizeArtistMatchKey(it.title) == targetKey
            } ?: pool.firstOrNull {
                normalizeArtistMatchKey(it.title).replace(" ", "") == targetCompact && !isUltraWideBannerUrl(it.thumbnailUrl)
            } ?: pool.firstOrNull {
                normalizeArtistMatchKey(it.title).replace(" ", "") == targetCompact
            } ?: pool.firstOrNull {
                doesArtistNameMatch(it.title, targetName) && !isUltraWideBannerUrl(it.thumbnailUrl)
            } ?: pool.firstOrNull {
                doesArtistNameMatch(it.title, targetName)
            }
        }

        fun parseArtistNamesFallback(artistString: String): List<String> {
            val primarySegment = artistString.split("•").firstOrNull()?.trim().orEmpty()
            if (primarySegment.isBlank()) return emptyList()
            return primarySegment.split(artistSplitRegex)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase(Locale.ROOT) }
        }

        private val GOOGLE_WH_REGEX = Regex("""=w(\d+)-h(\d+)([^&?]*)""")
        private val GOOGLE_S_REGEX = Regex("""=s(\d+)([^&?]*)""")
        private val GOOGLE_QUALITY_REGEX = Regex("""-l\d{1,3}(?=-|$)""")

        fun isUltraWideBannerUrl(url: String): Boolean {
            val match = GOOGLE_WH_REGEX.find(url) ?: return false
            val w = match.groupValues[1].toFloatOrNull() ?: return false
            val h = match.groupValues[2].toFloatOrNull() ?: return false
            return h > 0f && (w / h) >= 1.65f
        }

        fun upgradeArtworkUrl(url: String, highRes: Boolean = false): String {
            if (url.isBlank()) return url
            val normalized = if (url.startsWith("//")) "https:$url" else url
            if (normalized.contains("googleusercontent.com") || normalized.contains("ggpht.com")) {
                val targetDim = if (highRes) 1080 else 544
                var updated = GOOGLE_WH_REGEX.replace(normalized) { match ->
                    val w = match.groupValues[1].toIntOrNull() ?: 0
                    val h = match.groupValues[2].toIntOrNull() ?: 0
                    val suffix = match.groupValues[3]
                    val (newW, newH) = when {
                        w <= 0 || h <= 0 -> targetDim to targetDim
                        w >= targetDim || h >= targetDim -> w to h
                        w == h -> targetDim to targetDim
                        w > h -> targetDim to (targetDim * (h.toFloat() / w.toFloat())).toInt().coerceAtLeast(1)
                        else -> (targetDim * (w.toFloat() / h.toFloat())).toInt().coerceAtLeast(1) to targetDim
                    }
                    "=w$newW-h$newH$suffix"
                }
                updated = GOOGLE_S_REGEX.replace(updated) { match ->
                    val s = match.groupValues[1].toIntOrNull() ?: 0
                    val suffix = match.groupValues[2]
                    val newS = maxOf(s, targetDim)
                    "=s$newS$suffix"
                }
                return updated
            }
            if (normalized.contains("i.ytimg.com") || normalized.contains("img.youtube.com")) {
                return normalized
                    .replace("/default.jpg", "/hqdefault.jpg")
                    .replace("/mqdefault.jpg", "/hqdefault.jpg")
            }
            return normalized
        }

        private val YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{8,16}$")

        fun resolveRemoteArtworkUrl(
            trackId: String?,
            rawUrl: String?,
            highRes: Boolean = false,
        ): String {
            val trimmed = rawUrl.orEmpty().trim()
            val isLocalPath = trimmed.startsWith("file://", ignoreCase = true) ||
                trimmed.startsWith("/")
            if (trimmed.isNotBlank() && !isLocalPath) {
                return upgradeArtworkUrl(trimmed, highRes = highRes)
            }
            val cleanId = trackId.orEmpty().trim()
            return if (cleanId.isNotBlank() &&
                !cleanId.startsWith("card_") &&
                !cleanId.startsWith("row_") &&
                YOUTUBE_ID_REGEX.matches(cleanId)
            ) {
                "https://i.ytimg.com/vi/$cleanId/hqdefault.jpg"
            } else {
                ""
            }
        }
    }
}
