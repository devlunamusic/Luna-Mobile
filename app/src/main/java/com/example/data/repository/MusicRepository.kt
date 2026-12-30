package com.example.data.repository

import com.example.data.local.ClearedListeningTimeEntity
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.HistoryEntryEntity
import com.example.data.local.LikedSongEntity
import com.example.data.local.LocalPlaylistEntity
import com.example.data.local.LunaDao
import com.example.data.local.OfflineMediaStore
import com.example.data.local.PlaylistTrackEntity
import com.example.data.local.RecentSearchEntity
import com.example.data.local.SubscribedArtistEntity
import com.example.data.local.UserPreferences
import com.example.data.model.AppReleaseInfo
import com.example.data.model.ArtistPageData
import com.example.data.model.ArtistProfileInfo
import com.example.data.model.CardType
import com.example.data.model.CollectionDetail
import com.example.data.model.ExploreData
import com.example.data.model.HomeFeed
import com.example.data.model.LyricsData
import com.example.data.model.LyricsProvider
import com.example.data.model.MoodGenreItem
import com.example.data.model.ResolvedStream
import com.example.data.model.SearchFilter
import com.example.data.model.SearchResults
import com.example.data.model.Track
import com.example.data.network.BetterLyricsClient
import com.example.data.network.GitHubUpdateClient
import com.example.data.network.InnerTubeClient
import com.example.data.network.LrclibClient
import com.example.data.network.YouLyPlusClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class MusicRepository(
    private val dao: LunaDao,
    private val userPreferences: UserPreferences,
    private val innerTubeClient: InnerTubeClient,
    private val lrclibClient: LrclibClient,
    private val betterLyricsClient: BetterLyricsClient,
    private val youLyPlusClient: YouLyPlusClient,
    private val gitHubUpdateClient: GitHubUpdateClient,
    val offlineMediaStore: OfflineMediaStore? = null,
) {
    private data class CachedStream(
        val stream: ResolvedStream,
        val cachedAtMs: Long = System.currentTimeMillis(),
    )

    private val streamScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val historyMutex = Mutex()
    private val streamCache = ConcurrentHashMap<String, CachedStream>()
    private val inFlightStreams = ConcurrentHashMap<String, Deferred<Result<ResolvedStream>>>()
    private val musicVideoIdCache = android.util.LruCache<String, String>(40)
    private val musicVideoStreamCache = android.util.LruCache<String, CachedStream>(20)
    // Preferences
    val displayName: Flow<String?> = userPreferences.displayName
    val customPipedInstance: Flow<String?> = userPreferences.customPipedInstance
    val youtubeCookie: Flow<String?> = userPreferences.youtubeCookie
    val appleMusicToken: Flow<String?> = userPreferences.appleMusicToken
    val githubRepo: Flow<String?> = userPreferences.githubRepo
    val skippedReleaseTag: Flow<String?> = userPreferences.skippedReleaseTag
    val savedPlaylistIds: Flow<Set<String>> = userPreferences.savedPlaylistIds
    val pinnedPlaylistIds: Flow<Set<String>> = userPreferences.pinnedPlaylistIds
    val playerCustomization: Flow<com.example.data.model.PlayerCustomization> = userPreferences.playerCustomization
    val appearanceSettings: Flow<com.example.data.model.AppearanceSettings> = userPreferences.appearanceSettings
    val storageSettings: Flow<com.example.data.local.StorageSettings> = userPreferences.storageSettings
    val lyricsSettings: Flow<com.example.data.local.LyricsSettings> = userPreferences.lyricsSettings
    val contentSettings: Flow<com.example.data.local.ContentSettings> = userPreferences.contentSettings
    val playerAudioSettings: Flow<com.example.data.local.PlayerAudioSettings> = userPreferences.playerAudioSettings
    val behaviorPrivacySettings: Flow<com.example.data.local.BehaviorPrivacySettings> = userPreferences.behaviorPrivacySettings
    val markedAiTracks: Flow<List<com.example.data.local.MarkedAiTrack>> = userPreferences.markedAiTracks

    suspend fun saveDisplayName(name: String) = userPreferences.saveDisplayName(name)
    suspend fun saveCustomPipedInstance(url: String) = userPreferences.saveCustomPipedInstance(url)
    suspend fun saveYoutubeCookie(cookie: String) = userPreferences.saveYoutubeCookie(cookie)
    suspend fun saveAppleMusicToken(token: String) = userPreferences.saveAppleMusicToken(token)
    suspend fun saveGithubRepo(repo: String) = userPreferences.saveGithubRepo(repo)
    suspend fun saveSkippedReleaseTag(tag: String) = userPreferences.saveSkippedReleaseTag(tag)
    suspend fun toggleSavedPlaylist(playlistId: String) = userPreferences.toggleSavedPlaylist(playlistId)
    suspend fun togglePinnedPlaylist(playlistId: String) = userPreferences.togglePinnedPlaylist(playlistId)
    suspend fun savePlayerCustomization(customization: com.example.data.model.PlayerCustomization) =
        userPreferences.savePlayerCustomization(customization)
    suspend fun saveAppearanceSettings(settings: com.example.data.model.AppearanceSettings) =
        userPreferences.saveAppearanceSettings(settings)
    suspend fun saveStorageSettings(settings: com.example.data.local.StorageSettings) =
        userPreferences.saveStorageSettings(settings)
    suspend fun saveLyricsSettings(settings: com.example.data.local.LyricsSettings) =
        userPreferences.saveLyricsSettings(settings)
    suspend fun saveContentSettings(settings: com.example.data.local.ContentSettings) =
        userPreferences.saveContentSettings(settings)
    suspend fun savePlayerAudioSettings(settings: com.example.data.local.PlayerAudioSettings) =
        userPreferences.savePlayerAudioSettings(settings)
    suspend fun saveBehaviorPrivacySettings(settings: com.example.data.local.BehaviorPrivacySettings) =
        userPreferences.saveBehaviorPrivacySettings(settings)
    suspend fun markTrackAsAi(track: Track) = userPreferences.markTrackAsAi(track)
    suspend fun unmarkAiTrack(trackId: String) = userPreferences.unmarkAiTrack(trackId)
    suspend fun clearMarkedAiTracks() = userPreferences.clearMarkedAiTracks()
    fun clearStreamCache() {
        streamCache.clear()
        musicVideoIdCache.evictAll()
        musicVideoStreamCache.evictAll()
    }
    suspend fun saveLastPlaybackState(track: Track, positionMs: Long, durationMs: Long) =
        userPreferences.saveLastPlaybackState(track, positionMs, durationMs)
    suspend fun getLastPlaybackState() = userPreferences.getLastPlaybackState()

    // Reactive local Room state
    val likedSongs: Flow<List<LikedSongEntity>> = dao.observeLikedSongs()
    val likedSongIds: Flow<Set<String>> = dao.observeLikedSongIds().map { it.toSet() }
    val history: Flow<List<HistoryEntryEntity>> = dao.observeHistory()
    val clearedListeningTime: Flow<List<ClearedListeningTimeEntity>> = dao.observeClearedListeningTime()
    val playlists: Flow<List<LocalPlaylistEntity>> = dao.observePlaylists()
    val allPlaylistTracks: Flow<List<PlaylistTrackEntity>> = dao.observeAllPlaylistTracks()
    val subscribedArtists: Flow<List<SubscribedArtistEntity>> = dao.observeSubscribedArtists()
    val downloads: Flow<List<DownloadedTrackEntity>> = dao.observeDownloads()
    val recentSearches: Flow<List<RecentSearchEntity>> = dao.observeRecentSearches()

    // Remote API + Home feed cache
    suspend fun fetchHomeFeed(): Result<HomeFeed> =
        innerTubeClient.fetchHomeFeed().onSuccess { feed ->
            userPreferences.saveCachedHomeFeed(feed)
        }

    suspend fun getCachedHomeFeed(): HomeFeed? = userPreferences.getCachedHomeFeed()

    suspend fun fetchExploreData(): Result<ExploreData> = innerTubeClient.fetchExploreData()

    suspend fun fetchMoodCategoryDetail(mood: MoodGenreItem): Result<CollectionDetail> =
        innerTubeClient.fetchMoodCategoryDetail(mood)

    suspend fun search(query: String, filter: SearchFilter): Result<SearchResults> =
        innerTubeClient.search(query, filter)

    suspend fun fetchCollectionDetail(
        id: String,
        type: CardType,
        fallbackTitle: String = "",
        fallbackThumbnailUrl: String = "",
    ): Result<CollectionDetail> =
        innerTubeClient.fetchCollectionDetail(id, type, fallbackTitle, fallbackThumbnailUrl)

    suspend fun fetchArtistDetail(artistId: String, fallbackTitle: String = ""): Result<ArtistPageData> =
        innerTubeClient.fetchArtistDetail(artistId, fallbackTitle)

    suspend fun fetchArtistProfile(artistId: String?, artistName: String): Result<ArtistProfileInfo> =
        innerTubeClient.fetchArtistProfile(artistId, artistName)

    suspend fun fetchTrackArtistProfiles(
        videoId: String,
        artistId: String?,
        artistString: String,
    ): Result<List<ArtistProfileInfo>> =
        innerTubeClient.fetchTrackArtistProfiles(videoId, artistId, artistString)

    suspend fun fetchUpNext(videoId: String): Result<List<Track>> = innerTubeClient.fetchUpNext(videoId)

    suspend fun resolveAudioStreamUrl(
        videoId: String,
        excludedSources: Set<String> = emptySet(),
        audioOnly: Boolean = true,
    ): Result<ResolvedStream> {
        val local = dao.getDownloadById(videoId)
        if (local != null) {
            val file = File(local.localFilePath)
            if (file.exists() && file.length() > 0L) {
                return Result.success(
                    ResolvedStream(
                        url = "file://${file.absolutePath}",
                        userAgent = "LunaMusic/1.0",
                        isLocal = true,
                        source = "Local",
                    ),
                )
            }
        }

        val cacheKey = "${videoId}_${if (audioOnly) "audio" else "any"}"
        if (excludedSources.isEmpty()) {
            val cached = streamCache[cacheKey]
            if (cached != null && (System.currentTimeMillis() - cached.cachedAtMs) < STREAM_CACHE_TTL_MS) {
                return Result.success(cached.stream)
            }
            val deferred = inFlightStreams[cacheKey] ?: run {
                val created = streamScope.async {
                    innerTubeClient.resolveAudioStreamUrl(
                        videoId = videoId,
                        excludedSources = emptySet(),
                        allowHls = !audioOnly,
                        audioOnly = audioOnly,
                    ).also { res ->
                        res.onSuccess { resolved ->
                            streamCache[cacheKey] = CachedStream(resolved)
                        }
                    }
                }
                val existing = inFlightStreams.putIfAbsent(cacheKey, created)
                if (existing != null) {
                    created.cancel()
                    existing
                } else {
                    created.invokeOnCompletion { inFlightStreams.remove(cacheKey, created) }
                    created
                }
            }
            return deferred.await()
        }

        // On retry with excluded sources, discard any cached stream from a failed source
        streamCache.remove(cacheKey)
        return innerTubeClient.resolveAudioStreamUrl(
            videoId = videoId,
            excludedSources = excludedSources,
            allowHls = !audioOnly,
            audioOnly = audioOnly,
        ).also { res ->
            res.onSuccess { resolved ->
                streamCache[cacheKey] = CachedStream(resolved)
            }
        }
    }

    suspend fun prefetchAudioStreamUrl(videoId: String, audioOnly: Boolean = true) {
        if (videoId.isBlank()) return
        val cacheKey = "${videoId}_${if (audioOnly) "audio" else "any"}"
        val cached = streamCache[cacheKey]
        if (cached != null && (System.currentTimeMillis() - cached.cachedAtMs) < STREAM_CACHE_TTL_MS) {
            return
        }
        runCatching { resolveAudioStreamUrl(videoId, emptySet(), audioOnly = audioOnly) }
    }

    suspend fun resolveMusicVideoStream(
        track: Track,
        videoQuality: com.example.data.local.VideoQualityOption,
        isWifi: Boolean = true,
    ): Result<ResolvedStream> = runCatching {
        val maxHeight = when (videoQuality) {
            com.example.data.local.VideoQualityOption.AUTO -> if (isWifi) 720 else 480
            com.example.data.local.VideoQualityOption.HD_1080 -> 1080
            com.example.data.local.VideoQualityOption.HD_720 -> 720
            com.example.data.local.VideoQualityOption.SD_480 -> 480
            com.example.data.local.VideoQualityOption.LOW_360 -> 360
        }

        val trackKey = track.id.ifBlank { "${track.title}_${track.artist}" }
        val resolvedVideoId = if (track.isVideo && track.id.isNotBlank()) {
            track.id
        } else {
            musicVideoIdCache.get(trackKey) ?: run {
                val npMatch = innerTubeClient.searchMusicVideoIdViaNewPipe(
                    title = track.title,
                    artist = track.artist,
                    durationMs = track.durationMs,
                )
                val match = npMatch ?: run {
                    val query = "${track.title} ${track.artist} official video".trim()
                    val videos = innerTubeClient.search(query, SearchFilter.VIDEOS).getOrNull()?.videos.orEmpty()
                    val normTitle = track.title.lowercase().replace(Regex("[^a-z0-9 ]"), " ").trim()
                    videos
                        .sortedByDescending { candidate ->
                            val cTitle = candidate.title.lowercase()
                            var score = 0
                            if (normTitle.isNotBlank() && cTitle.contains(normTitle)) score += 50
                            if (cTitle.contains("official video") || cTitle.contains("official music video")) score += 30
                            if (cTitle.contains("lyric")) score -= 25
                            if (cTitle.contains("audio only")) score -= 35
                            if (cTitle.contains("1 hour") || cTitle.contains("loop")) score -= 40
                            if (track.durationMs > 0L && candidate.durationMs > 0L) {
                                val diff = kotlin.math.abs(candidate.durationMs - track.durationMs)
                                if (diff <= 45_000L) score += 20 else if (diff > 180_000L) score -= 25
                            }
                            score
                        }
                        .firstOrNull()
                        ?.id
                        ?.takeIf { it.isNotBlank() }
                }
                (match ?: track.id).also { if (it.isNotBlank()) musicVideoIdCache.put(trackKey, it) }
            }
        }

        val cacheKey = "${resolvedVideoId}_$maxHeight"
        musicVideoStreamCache.get(cacheKey)?.let { cached ->
            if ((System.currentTimeMillis() - cached.cachedAtMs) < STREAM_CACHE_TTL_MS) {
                return@runCatching cached.stream
            }
        }

        val primary = innerTubeClient.resolveVideoStreamUrl(resolvedVideoId, maxHeight = maxHeight)
        val stream = primary.getOrElse {
            if (resolvedVideoId != track.id && track.id.isNotBlank()) {
                innerTubeClient.resolveVideoStreamUrl(track.id, maxHeight = maxHeight).getOrThrow()
            } else {
                throw it
            }
        }
        musicVideoStreamCache.put(cacheKey, CachedStream(stream))
        stream
    }

    companion object {
        private const val STREAM_CACHE_TTL_MS = 20L * 60L * 1000L
    }

    suspend fun fetchRemoteAudioStreamUrl(
        videoId: String,
        excludedSources: Set<String> = emptySet(),
        audioOnly: Boolean = true,
        m4aOnly: Boolean = true,
    ): Result<ResolvedStream> {
        val cacheKey = "${videoId}_${if (audioOnly) "audio" else "any"}"
        if (excludedSources.isEmpty()) {
            val cached = streamCache[cacheKey]
            if (cached != null &&
                !cached.stream.isHls &&
                (!m4aOnly || isM4aStream(cached.stream)) &&
                (System.currentTimeMillis() - cached.cachedAtMs) < STREAM_CACHE_TTL_MS
            ) {
                return Result.success(cached.stream)
            }
        }
        return innerTubeClient.resolveAudioStreamUrl(
            videoId = videoId,
            excludedSources = excludedSources,
            allowHls = false,
            audioOnly = audioOnly,
            m4aOnly = m4aOnly,
        ).also { res ->
            res.onSuccess { resolved ->
                if (!resolved.isHls && (!m4aOnly || isM4aStream(resolved))) {
                    streamCache[cacheKey] = CachedStream(resolved)
                }
            }
        }
    }

    private fun isM4aStream(stream: ResolvedStream): Boolean {
        if (!stream.extension.equals("m4a", ignoreCase = true)) return false
        val lowerUrl = stream.url.lowercase(java.util.Locale.ROOT)
        return !lowerUrl.contains("webm") && !lowerUrl.contains("opus") && !lowerUrl.contains("ogg")
    }

    suspend fun fetchDownloadCandidates(
        videoId: String,
        audioOnly: Boolean = true,
        includeMirrors: Boolean = false,
        m4aOnly: Boolean = true,
    ): Result<List<ResolvedStream>> =
        innerTubeClient.resolveDownloadCandidates(
            videoId = videoId,
            audioOnly = audioOnly,
            includeMirrors = includeMirrors,
            m4aOnly = m4aOnly,
        )

    suspend fun fetchRemoteLyricsOnly(
        track: Track,
        provider: LyricsProvider? = null,
        settings: com.example.data.local.LyricsSettings = com.example.data.local.LyricsSettings(),
    ): Result<LyricsData> = fetchLyricsRemote(track, provider, settings)

    suspend fun fetchLyrics(
        track: Track,
        provider: LyricsProvider? = null,
        isOffline: Boolean = false,
        settings: com.example.data.local.LyricsSettings = com.example.data.local.LyricsSettings(),
    ): Result<LyricsData> {
        val displayLabel = (provider ?: settings.preferredProvider).label
        if (isOffline) {
            val offlineLyrics = offlineMediaStore?.loadLyrics(track.id)
            if (offlineLyrics != null) {
                return Result.success(offlineLyrics)
            }
            return Result.success(LyricsData(trackId = track.id, providerName = displayLabel))
        }
        // Online mode must never use locally cached offline lyrics; always query online providers.
        val remote = fetchLyricsRemote(track, provider, settings).getOrNull()
        return Result.success(remote ?: LyricsData(trackId = track.id, providerName = displayLabel))
    }

    private suspend fun fetchLyricsRemote(
        track: Track,
        provider: LyricsProvider?,
        settings: com.example.data.local.LyricsSettings,
    ): Result<LyricsData> {
        suspend fun queryProvider(target: LyricsProvider): LyricsData? = when (target) {
            LyricsProvider.BETTER_LYRICS -> betterLyricsClient.fetchLyrics(track).getOrNull()
            LyricsProvider.YOULY_PLUS -> youLyPlusClient.fetchLyrics(track).getOrNull()
            LyricsProvider.LRCLIB -> lrclibClient.fetchLyrics(track).getOrNull()
        }

        if (provider != null) {
            val direct = queryProvider(provider)
            return Result.success(direct ?: LyricsData(trackId = track.id, providerName = provider.label))
        }

        val enabledOrder = buildList {
            if (settings.isProviderEnabled(settings.preferredProvider)) {
                add(settings.preferredProvider)
            }
            if (settings.enableBetterLyrics && LyricsProvider.BETTER_LYRICS !in this) {
                add(LyricsProvider.BETTER_LYRICS)
            }
            if (settings.enableYouLyPlus && LyricsProvider.YOULY_PLUS !in this) {
                add(LyricsProvider.YOULY_PLUS)
            }
            if (settings.enableLrcLib && LyricsProvider.LRCLIB !in this) {
                add(LyricsProvider.LRCLIB)
            }
        }
        if (enabledOrder.isEmpty()) {
            return Result.success(LyricsData(trackId = track.id, providerName = "Disabled"))
        }

        var bestSynced: LyricsData? = null
        var bestPlain: LyricsData? = null
        for (candidate in enabledOrder) {
            val result = queryProvider(candidate) ?: continue
            if (result.syncedLines.any { it.words.isNotEmpty() }) {
                return Result.success(result)
            }
            if (result.isSynced && bestSynced == null) {
                bestSynced = result
                // If this was the user's preferred provider (BetterLyrics by default), return immediately.
                if (candidate == settings.preferredProvider) {
                    return Result.success(result)
                }
            } else if (!result.plainText.isNullOrBlank() && bestPlain == null) {
                bestPlain = result
            }
        }
        return Result.success(bestSynced ?: bestPlain ?: LyricsData(trackId = track.id, providerName = settings.preferredProvider.label))
    }

    private fun com.example.data.local.LyricsSettings.isProviderEnabled(provider: LyricsProvider): Boolean =
        when (provider) {
            LyricsProvider.BETTER_LYRICS -> enableBetterLyrics
            LyricsProvider.YOULY_PLUS -> enableYouLyPlus
            LyricsProvider.LRCLIB -> enableLrcLib
        }

    suspend fun fetchLatestGitHubRelease(repoSlug: String): Result<AppReleaseInfo> =
        gitHubUpdateClient.fetchLatestRelease(repoSlug)

    // Local mutations
    suspend fun toggleLike(track: Track, currentlyLiked: Boolean) {
        if (currentlyLiked) {
            dao.deleteLikedSong(track.id)
        } else {
            val remoteThumb = InnerTubeClient.resolveRemoteArtworkUrl(track.id, track.thumbnailUrl)
            dao.insertLikedSong(
                LikedSongEntity(
                    id = track.id,
                    title = track.title,
                    artist = track.artist,
                    artistId = track.artistId,
                    album = track.album,
                    albumId = track.albumId,
                    thumbnailUrl = remoteThumb,
                    durationMs = track.durationMs,
                    isExplicit = track.isExplicit,
                ),
            )
        }
    }

    suspend fun recordPlayback(track: Track, knownDurationMs: Long = 0L) {
        historyMutex.withLock {
            if (userPreferences.isListenHistoryPaused()) return
            val existingHistory = dao.getHistoryEntry(track.id)
            val incomingThumb = track.thumbnailUrl.trim()
            val isIncomingRemote = incomingThumb.isNotBlank() &&
                !incomingThumb.startsWith("file://", ignoreCase = true) &&
                !incomingThumb.startsWith("/")
            val existingThumb = existingHistory?.thumbnailUrl?.trim().orEmpty()
            val isExistingRemote = existingThumb.isNotBlank() &&
                !existingThumb.startsWith("file://", ignoreCase = true) &&
                !existingThumb.startsWith("/")
            val bestThumb = when {
                isIncomingRemote && (!incomingThumb.contains("i.ytimg.com/") || !isExistingRemote) ->
                    InnerTubeClient.upgradeArtworkUrl(incomingThumb)
                isExistingRemote -> InnerTubeClient.upgradeArtworkUrl(existingThumb)
                else -> InnerTubeClient.resolveRemoteArtworkUrl(track.id, incomingThumb)
            }
            val resolvedDurationMs = when {
                knownDurationMs > 0L -> knownDurationMs
                track.durationMs > 0L -> track.durationMs
                else -> existingHistory?.durationMs ?: 0L
            }
            dao.upsertHistoryEntry(
                HistoryEntryEntity(
                    id = track.id,
                    title = track.title,
                    artist = track.artist,
                    artistId = track.artistId,
                    album = track.album,
                    albumId = track.albumId,
                    thumbnailUrl = bestThumb,
                    durationMs = resolvedDurationMs,
                    listenedDurationMs = existingHistory?.listenedDurationMs ?: 0L,
                    isExplicit = track.isExplicit,
                    playCount = (existingHistory?.playCount ?: 0) + 1,
                    lastPlayedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun addListenedDuration(
        track: Track,
        deltaMs: Long,
        knownDurationMs: Long = 0L,
    ) {
        if (deltaMs <= 0L && knownDurationMs <= 0L) return
        historyMutex.withLock {
            if (userPreferences.isListenHistoryPaused()) return
            val safeDelta = deltaMs.coerceAtLeast(0L)
            val nowMs = System.currentTimeMillis()
            val existingHistory = dao.getHistoryEntry(track.id)
            if (existingHistory != null) {
                val updatedTrackDuration = when {
                    knownDurationMs > 0L -> knownDurationMs
                    existingHistory.durationMs > 0L -> existingHistory.durationMs
                    else -> track.durationMs.coerceAtLeast(0L)
                }
                val updatedListened = existingHistory.listenedDurationMs.coerceAtLeast(0L) + safeDelta
                val updatedLastPlayedAt = if (safeDelta > 0L) {
                    maxOf(existingHistory.lastPlayedAt, nowMs)
                } else {
                    existingHistory.lastPlayedAt
                }
                if (updatedTrackDuration != existingHistory.durationMs ||
                    updatedListened != existingHistory.listenedDurationMs ||
                    updatedLastPlayedAt != existingHistory.lastPlayedAt
                ) {
                    dao.upsertHistoryEntry(
                        existingHistory.copy(
                            durationMs = updatedTrackDuration,
                            listenedDurationMs = updatedListened,
                            lastPlayedAt = updatedLastPlayedAt,
                        ),
                    )
                }
            } else if (safeDelta > 0L) {
                // Track was cleared/deleted from history mid-playback: preserve only the listened duration
                dao.insertClearedListeningTime(
                    ClearedListeningTimeEntity(
                        durationMs = safeDelta,
                        recordedAt = nowMs,
                    ),
                )
            }
        }
    }

    suspend fun createPlaylist(name: String, description: String = ""): LocalPlaylistEntity {
        val entity = LocalPlaylistEntity(
            id = "local_${UUID.randomUUID().toString().take(8)}",
            name = name.trim(),
            description = description.trim(),
        )
        dao.upsertPlaylist(entity)
        return entity
    }

    suspend fun addTrackToPlaylist(playlistId: String, track: Track) {
        val remoteThumb = InnerTubeClient.resolveRemoteArtworkUrl(track.id, track.thumbnailUrl)
        dao.insertPlaylistTrack(
            PlaylistTrackEntity(
                playlistId = playlistId,
                trackId = track.id,
                title = track.title,
                artist = track.artist,
                artistId = track.artistId,
                album = track.album,
                albumId = track.albumId,
                thumbnailUrl = remoteThumb,
                durationMs = track.durationMs,
                isExplicit = track.isExplicit,
            ),
        )
    }

    suspend fun importPlaylistToLibrary(detail: CollectionDetail): LocalPlaylistEntity {
        val cover = detail.thumbnailUrl.ifBlank { detail.tracks.firstOrNull()?.thumbnailUrl.orEmpty() }
        val entity = LocalPlaylistEntity(
            id = "local_${UUID.randomUUID().toString().take(8)}",
            name = detail.title.trim().ifBlank { "Imported Playlist" },
            description = detail.subtitle.trim(),
            coverUrl = cover,
        )
        dao.upsertPlaylist(entity)
        val baseTime = System.currentTimeMillis()
        detail.tracks.forEachIndexed { index, track ->
            val remoteThumb = InnerTubeClient.resolveRemoteArtworkUrl(track.id, track.thumbnailUrl)
            dao.insertPlaylistTrack(
                PlaylistTrackEntity(
                    playlistId = entity.id,
                    trackId = track.id,
                    title = track.title,
                    artist = track.artist,
                    artistId = track.artistId,
                    album = track.album,
                    albumId = track.albumId,
                    thumbnailUrl = remoteThumb,
                    durationMs = track.durationMs,
                    isExplicit = track.isExplicit,
                    addedAt = baseTime - index,
                ),
            )
        }
        return entity
    }

    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String) =
        dao.removePlaylistTrack(playlistId, trackId)

    suspend fun deletePlaylist(playlistId: String) {
        dao.deleteTracksForPlaylist(playlistId)
        dao.deletePlaylist(playlistId)
    }

    suspend fun toggleArtistSubscription(id: String, name: String, thumbnailUrl: String, currentlySubscribed: Boolean) {
        if (currentlySubscribed) {
            dao.deleteSubscribedArtist(id)
        } else {
            dao.upsertSubscribedArtist(
                SubscribedArtistEntity(
                    id = id,
                    name = name,
                    thumbnailUrl = thumbnailUrl,
                ),
            )
        }
    }

    suspend fun saveDownload(entity: DownloadedTrackEntity) = dao.upsertDownload(entity)

    /**
     * Deletes ONLY audio track files and cached stream URLs (used by Settings -> Storage -> Clear song cache).
     * Leaves downloaded artwork sidecars, lyrics JSON files, and all other app data intact.
     */
    suspend fun clearAudioTracksOnly() {
        streamCache.clear()
        offlineMediaStore?.deleteAudioOnlyForAll()
        dao.deleteAllDownloads()
    }

    suspend fun removeDownload(trackId: String) {
        val existing = dao.getDownloadById(trackId)
        if (existing != null) {
            runCatching { File(existing.localFilePath).delete() }
        }
        // Delete audio, artwork, lyrics, temp files, and any other downloaded data for this track.
        offlineMediaStore?.deleteAllForTrack(trackId, existing?.thumbnailUrl)
        streamCache.remove("${trackId}_audio")
        streamCache.remove("${trackId}_any")
        dao.deleteDownload(trackId)
    }

    suspend fun saveRecentSearch(query: String) {
        if (userPreferences.isSearchHistoryPaused()) return
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) {
            dao.insertRecentSearch(RecentSearchEntity(query = trimmed))
        }
    }

    suspend fun deleteRecentSearch(query: String) = dao.deleteRecentSearch(query)

    suspend fun clearRecentSearches() = dao.clearRecentSearches()

    suspend fun deleteHistoryEntry(trackId: String) = historyMutex.withLock {
        val existing = dao.getHistoryEntry(trackId)
        if (existing != null && existing.listenedDurationMs > 0L) {
            dao.insertClearedListeningTime(
                ClearedListeningTimeEntity(
                    durationMs = existing.listenedDurationMs,
                    recordedAt = existing.lastPlayedAt,
                ),
            )
        }
        dao.deleteHistoryEntry(trackId)
    }

    suspend fun clearHistory() = historyMutex.withLock {
        val entries = dao.getAllHistoryEntries()
        val preserved = entries.mapNotNull { entry ->
            if (entry.listenedDurationMs > 0L) {
                ClearedListeningTimeEntity(
                    durationMs = entry.listenedDurationMs,
                    recordedAt = entry.lastPlayedAt,
                )
            } else {
                null
            }
        }
        if (preserved.isNotEmpty()) {
            dao.insertClearedListeningTimes(preserved)
        }
        dao.clearHistory()
    }
}
