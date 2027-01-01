package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.local.ClearedListeningTimeEntity
import com.example.data.local.ContentSettings
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.HistoryEntryEntity
import com.example.data.local.LikedSongEntity
import com.example.data.local.LocalPlaylistEntity
import com.example.data.local.MarkedAiTrack
import com.example.data.local.PlaylistTrackEntity
import com.example.data.local.RecentSearchEntity
import com.example.data.local.SubscribedArtistEntity
import com.example.data.model.AppReleaseInfo
import com.example.data.model.ArtistPageData
import com.example.data.model.ArtistProfileInfo
import com.example.data.model.CardItem
import com.example.data.model.CardType
import com.example.data.model.CollectionDetail
import com.example.data.model.DownloadProgress
import com.example.data.model.DownloadState
import com.example.data.model.ExploreData
import com.example.data.model.HeroSpotlight
import com.example.data.model.HomeSection
import com.example.data.model.LyricsData
import com.example.data.model.LyricsProvider
import com.example.data.model.MoodGenreItem
import com.example.data.model.AppearanceSettings
import com.example.data.model.PlayerCustomization
import com.example.data.model.SearchFilter
import com.example.data.model.SearchResults
import com.example.data.model.SuggestedArtist
import com.example.data.model.Track
import com.example.data.model.UpdateCheckState
import com.example.data.model.UpdateInstallState
import com.example.data.network.AppUpdateInstaller
import com.example.data.network.GitHubUpdateClient
import com.example.data.network.InnerTubeClient
import com.example.data.network.NetworkMonitor
import com.example.data.repository.MusicRepository
import com.example.playback.OfflineDownloadManager
import com.example.playback.PlaybackController
import com.example.playback.PlaybackUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface HomeFeedState {
    data object Loading : HomeFeedState
    data class Success(
        val sections: List<HomeSection>,
        val featured: List<CardItem>,
        val isFromCache: Boolean = false,
    ) : HomeFeedState
    data class Error(val message: String) : HomeFeedState
}

sealed interface SearchUiState {
    data object Idle : SearchUiState
    data object Loading : SearchUiState
    data class Success(val results: SearchResults) : SearchUiState
    data class Error(val message: String) : SearchUiState
}

sealed interface LyricsUiState {
    data object Idle : LyricsUiState
    data object Loading : LyricsUiState
    data class Loaded(val data: LyricsData) : LyricsUiState
}

sealed interface ExploreUiState {
    data object Loading : ExploreUiState
    data class Success(val data: ExploreData) : ExploreUiState
    data class Error(val message: String) : ExploreUiState
}

data class SuggestionsUiState(
    val isLoading: Boolean = false,
    val suggestedSongs: List<Track> = emptyList(),
    val uniqueArtists: List<SuggestedArtist> = emptyList(),
    val hasHistory: Boolean = false,
)

private data class SuggestionsFetchCache(
    val historySongs: List<Track> = emptyList(),
    val isLoading: Boolean = false,
)

data class DetailSheetState(
    val isLoading: Boolean = false,
    val detail: CollectionDetail? = null,
    val error: String? = null,
)

sealed interface ArtistPageUiState {
    data class Loading(
        val artistId: String,
        val fallbackTitle: String,
    ) : ArtistPageUiState
    data class Loaded(val data: ArtistPageData) : ArtistPageUiState
    data class Error(
        val artistId: String,
        val fallbackTitle: String,
        val message: String,
    ) : ArtistPageUiState
}

sealed interface PlaylistPageUiState {
    data class Loading(
        val playlistId: String,
        val fallbackTitle: String,
        val isLocal: Boolean = false,
        val type: CardType = CardType.PLAYLIST,
        val fallbackThumbnailUrl: String = "",
    ) : PlaylistPageUiState
    data class Loaded(
        val detail: CollectionDetail,
        val isLocal: Boolean = false,
        val fallbackThumbnailUrl: String = "",
    ) : PlaylistPageUiState
    data class Error(
        val playlistId: String,
        val fallbackTitle: String,
        val message: String,
        val isLocal: Boolean = false,
        val type: CardType = CardType.PLAYLIST,
        val fallbackThumbnailUrl: String = "",
    ) : PlaylistPageUiState
}

class LunaViewModel(
    private val repository: MusicRepository,
    val playbackController: PlaybackController,
    private val downloadManager: OfflineDownloadManager,
    private val updateInstaller: AppUpdateInstaller,
    networkMonitor: NetworkMonitor? = null,
) : ViewModel() {

    val isOffline: StateFlow<Boolean> = networkMonitor?.isOffline ?: MutableStateFlow(false)

    val displayName: StateFlow<String?> = repository.displayName
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val displayNameLoaded = MutableStateFlow(false)

    val customPipedInstance: StateFlow<String?> = repository.customPipedInstance
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val youtubeCookie: StateFlow<String?> = repository.youtubeCookie
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val appleMusicToken: StateFlow<String?> = repository.appleMusicToken
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val githubRepo: StateFlow<String?> = repository.githubRepo
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            BuildConfig.GITHUB_REPO.takeIf { it.isNotBlank() },
        )

    val playerCustomization: StateFlow<PlayerCustomization> = repository.playerCustomization
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PlayerCustomization())

    val appearanceSettings: StateFlow<AppearanceSettings> = repository.appearanceSettings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppearanceSettings())

    val contentSettings: StateFlow<ContentSettings> = repository.contentSettings
        .stateIn(viewModelScope, SharingStarted.Eagerly, ContentSettings())

    val playerAudioSettings: StateFlow<com.example.data.local.PlayerAudioSettings> = repository.playerAudioSettings
        .stateIn(viewModelScope, SharingStarted.Eagerly, com.example.data.local.PlayerAudioSettings())

    val behaviorPrivacySettings: StateFlow<com.example.data.local.BehaviorPrivacySettings> = repository.behaviorPrivacySettings
        .stateIn(viewModelScope, SharingStarted.Eagerly, com.example.data.local.BehaviorPrivacySettings())

    val markedAiTracks: StateFlow<List<MarkedAiTrack>> = repository.markedAiTracks
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val markedAiTrackIds: StateFlow<Set<String>> = markedAiTracks
        .map { list -> list.mapTo(HashSet()) { it.id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private data class ContentFilterRule(
        val hideExplicit: Boolean = false,
        val hideVideos: Boolean = false,
        val hideAi: Boolean = false,
        val blockedIds: Set<String> = emptySet(),
    )

    private val contentFilterRule: StateFlow<ContentFilterRule> = combine(
        contentSettings,
        markedAiTrackIds,
    ) { settings, blocked ->
        ContentFilterRule(
            hideExplicit = settings.hideExplicitContent,
            hideVideos = settings.hideMusicVideos,
            hideAi = settings.hideAiContent,
            blockedIds = blocked,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ContentFilterRule())

    private fun isLikelyVideoCard(card: CardItem): Boolean {
        if (card.isVideo) return true
        if (card.type != CardType.TRACK) return false
        val sub = card.subtitle.lowercase()
        return sub.contains("views") || sub.contains("music video")
    }

    private fun isTrackHidden(track: Track, rule: ContentFilterRule): Boolean {
        if (rule.hideExplicit && track.isExplicit) return true
        if (rule.hideVideos && track.isVideo) return true
        if (rule.hideAi && track.id in rule.blockedIds) return true
        return false
    }

    private fun isCardHidden(card: CardItem, rule: ContentFilterRule): Boolean {
        if (rule.hideExplicit && card.isExplicit) return true
        if (rule.hideVideos && isLikelyVideoCard(card)) return true
        if (rule.hideAi && card.id in rule.blockedIds) return true
        return false
    }

    private fun isEntityHidden(id: String, isExplicit: Boolean, rule: ContentFilterRule): Boolean {
        if (rule.hideExplicit && isExplicit) return true
        if (rule.hideAi && id in rule.blockedIds) return true
        return false
    }

    private val _updateCheckState = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val updateCheckState: StateFlow<UpdateCheckState> = _updateCheckState.asStateFlow()

    private val _updateDialogRelease = MutableStateFlow<AppReleaseInfo?>(null)
    val updateDialogRelease: StateFlow<AppReleaseInfo?> = _updateDialogRelease.asStateFlow()

    private val _updateInstallState = MutableStateFlow<UpdateInstallState>(UpdateInstallState.Idle)
    val updateInstallState: StateFlow<UpdateInstallState> = _updateInstallState.asStateFlow()

    private var updateJob: Job? = null

    val likedSongs: StateFlow<List<LikedSongEntity>> = combine(
        repository.likedSongs,
        contentFilterRule,
    ) { list, rule ->
        list.filterNot { isEntityHidden(it.id, it.isExplicit, rule) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val likedSongIds: StateFlow<Set<String>> = repository.likedSongIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val history: StateFlow<List<HistoryEntryEntity>> = combine(
        repository.history,
        contentFilterRule,
    ) { list, rule ->
        list.filterNot { isEntityHidden(it.id, it.isExplicit, rule) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val clearedListeningTime: StateFlow<List<ClearedListeningTimeEntity>> = repository.clearedListeningTime
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<LocalPlaylistEntity>> = repository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allPlaylistTracks: StateFlow<List<PlaylistTrackEntity>> = combine(
        repository.allPlaylistTracks,
        contentFilterRule,
    ) { list, rule ->
        list.filterNot { isEntityHidden(it.trackId, it.isExplicit, rule) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val subscribedArtists: StateFlow<List<SubscribedArtistEntity>> = repository.subscribedArtists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allDownloads: StateFlow<List<DownloadedTrackEntity>> = repository.downloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloads: StateFlow<List<DownloadedTrackEntity>> = combine(
        allDownloads,
        contentFilterRule,
    ) { list, rule ->
        list.filterNot { isEntityHidden(it.id, it.isExplicit, rule) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentSearches: StateFlow<List<RecentSearchEntity>> = repository.recentSearches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadProgress: StateFlow<Map<String, DownloadProgress>> = downloadManager.progressMap
    val downloadEvents: SharedFlow<String> = downloadManager.events
    private val _uiMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val uiMessages: SharedFlow<String> = _uiMessages.asSharedFlow()

    val playbackState: StateFlow<PlaybackUiState> = playbackController.state

    private val _rawHomeFeedState = MutableStateFlow<HomeFeedState>(HomeFeedState.Loading)
    val homeFeedState: StateFlow<HomeFeedState> = combine(
        _rawHomeFeedState,
        contentFilterRule,
    ) { state, rule ->
        if (state is HomeFeedState.Success && (rule.hideExplicit || rule.hideVideos || rule.hideAi)) {
            val filteredSections = state.sections.mapNotNull { sec ->
                val items = sec.items.filterNot { isCardHidden(it, rule) }
                if (items.isEmpty()) null else sec.copy(items = items)
            }
            val filteredFeatured = state.featured.filterNot { isCardHidden(it, rule) }
            state.copy(sections = filteredSections, featured = filteredFeatured)
        } else {
            state
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeFeedState.Loading)

    private val trackArtistProfilesCache = MutableStateFlow<Map<String, List<ArtistProfileInfo>>>(emptyMap())
    private val inFlightTrackArtistKeys = mutableSetOf<String>()
    private val suggestedArtistProfiles = MutableStateFlow<Map<String, ArtistProfileInfo>>(emptyMap())

    val resolvedArtistImages: StateFlow<Map<String, String>> = combine(
        suggestedArtistProfiles,
        trackArtistProfilesCache,
        subscribedArtists,
    ) { suggested, trackProfiles, subscribed ->
        val out = LinkedHashMap<String, String>()
        fun putArtist(name: String, rawUrl: String) {
            val cleaned = InnerTubeClient.upgradeArtworkUrl(rawUrl.trim())
            if (cleaned.isBlank() || InnerTubeClient.isUltraWideBannerUrl(cleaned)) return
            val lower = name.trim().lowercase()
            val norm = InnerTubeClient.normalizeArtistMatchKey(name)
            if (lower.isNotBlank()) out.putIfAbsent(lower, cleaned)
            if (norm.isNotBlank()) out.putIfAbsent(norm, cleaned)
        }
        suggested.forEach { (key, info) ->
            if (info.imageUrl.isNotBlank()) {
                putArtist(info.name.ifBlank { key }, info.imageUrl)
            }
        }
        trackProfiles.values.flatten().forEach { info ->
            if (info.imageUrl.isNotBlank() && info.name.isNotBlank()) {
                putArtist(info.name, info.imageUrl)
            }
        }
        subscribed.forEach { sub ->
            if (sub.thumbnailUrl.isNotBlank() && sub.name.isNotBlank()) {
                putArtist(sub.name, sub.thumbnailUrl)
            }
        }
        out
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val currentPlayingTrackFlow = playbackState
        .map { it.currentTrack }
        .distinctUntilChanged()

    val currentTrackArtists: StateFlow<List<ArtistProfileInfo>> = combine(
        currentPlayingTrackFlow,
        trackArtistProfilesCache,
    ) { track, cacheMap ->
        if (track == null) return@combine emptyList()
        val cached = cacheMap[track.id]
        if (!cached.isNullOrEmpty()) {
            cached
        } else {
            val parsedNames = InnerTubeClient.parseArtistNamesFallback(track.artist)
                .ifEmpty { listOf(track.artist) }
                .filter { it.isNotBlank() }
            parsedNames.mapIndexed { idx, name ->
                ArtistProfileInfo(
                    name = name,
                    artistId = if (idx == 0 && parsedNames.size == 1) track.artistId else null,
                    imageUrl = "",
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val heroSpotlights: StateFlow<List<HeroSpotlight>> = combine(
        currentPlayingTrackFlow,
        history,
        subscribedArtists,
        trackArtistProfilesCache,
        suggestedArtistProfiles,
        contentFilterRule,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val currentTrack = values[0] as Track?
        @Suppress("UNCHECKED_CAST")
        val historyList = values[1] as List<HistoryEntryEntity>
        @Suppress("UNCHECKED_CAST")
        val subscribedList = values[2] as List<SubscribedArtistEntity>
        @Suppress("UNCHECKED_CAST")
        val trackProfileMap = values[3] as Map<String, List<ArtistProfileInfo>>
        @Suppress("UNCHECKED_CAST")
        val suggestedProfileMap = values[4] as Map<String, ArtistProfileInfo>
        val rule = values[5] as ContentFilterRule

        val nowPlaying = (currentTrack ?: historyList.firstOrNull()?.toTrack())
            ?.takeUnless { isTrackHidden(it, rule) }
            ?: return@combine emptyList()

        val slides = mutableListOf<HeroSpotlight>()

        // 1. Unlocked from the 1st song and never disappears: "Now playing"
        val nowArt = InnerTubeClient.upgradeArtworkUrl(nowPlaying.thumbnailUrl)
        val nowTrack = nowPlaying.copy(thumbnailUrl = nowArt)
        slides.add(
            HeroSpotlight(
                id = "now_playing_${nowTrack.id}",
                eyebrow = "Now playing",
                title = nowTrack.title,
                subtitle = nowTrack.artist,
                imageUrl = nowArt,
                type = CardType.TRACK,
                track = nowTrack,
            ),
        )

        val previousTracks = historyList.filter { it.id != nowTrack.id }
        if (previousTracks.isEmpty()) {
            return@combine slides
        }

        // 2+ tracks listened: Last listened artist(s) separately, then Last listened track
        val lastEntry = previousTracks.first()
        val lastTrackArt = InnerTubeClient.upgradeArtworkUrl(lastEntry.thumbnailUrl)
        val lastTrack = lastEntry.toTrack().copy(thumbnailUrl = lastTrackArt)

        val cachedArtists = trackProfileMap[lastEntry.id]
        val resolvedArtists: List<ArtistProfileInfo> = if (!cachedArtists.isNullOrEmpty()) {
            cachedArtists.map { info ->
                val cleanName = info.name.removeSuffix(" - Topic").trim()
                val nameKey = cleanName.lowercase()
                val suggestedInfo = suggestedProfileMap[nameKey]
                val subscribedThumb = subscribedList.firstOrNull {
                    (!info.artistId.isNullOrBlank() && it.id == info.artistId) ||
                        (!suggestedInfo?.artistId.isNullOrBlank() && it.id == suggestedInfo?.artistId) ||
                        it.name.equals(cleanName, ignoreCase = true)
                }?.thumbnailUrl?.takeIf { it.isNotBlank() }
                    ?.let { InnerTubeClient.upgradeArtworkUrl(it) }
                val chosenArt = info.imageUrl.takeIf { it.isNotBlank() }
                    ?.let { InnerTubeClient.upgradeArtworkUrl(it) }
                    ?: suggestedInfo?.imageUrl?.takeIf { it.isNotBlank() }
                        ?.let { InnerTubeClient.upgradeArtworkUrl(it) }
                    ?: subscribedThumb
                    ?: ""
                val resolvedId = info.artistId?.takeIf { it.isNotBlank() }
                    ?: suggestedInfo?.artistId?.takeIf { it.isNotBlank() }
                    ?: subscribedList.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }?.id
                info.copy(name = cleanName.ifBlank { info.name }, artistId = resolvedId, imageUrl = chosenArt)
            }
        } else {
            val fallbackNames = InnerTubeClient.parseArtistNamesFallback(lastEntry.artist)
                .ifEmpty { listOf(lastEntry.artist) }
            fallbackNames.mapIndexed { idx, artistName ->
                val cleanName = artistName.removeSuffix(" - Topic").trim()
                val nameKey = cleanName.lowercase()
                val suggestedInfo = suggestedProfileMap[nameKey]
                val subMatch = subscribedList.firstOrNull {
                    (idx == 0 && !lastEntry.artistId.isNullOrBlank() && it.id == lastEntry.artistId) ||
                        (!suggestedInfo?.artistId.isNullOrBlank() && it.id == suggestedInfo?.artistId) ||
                        it.name.equals(cleanName, ignoreCase = true)
                }
                val artistId = suggestedInfo?.artistId?.takeIf { it.isNotBlank() }
                    ?: subMatch?.id
                    ?: if (idx == 0) lastEntry.artistId else null
                val artistImg = suggestedInfo?.imageUrl?.takeIf { it.isNotBlank() }
                    ?.let { InnerTubeClient.upgradeArtworkUrl(it) }
                    ?: subMatch?.thumbnailUrl?.takeIf { it.isNotBlank() }
                        ?.let { InnerTubeClient.upgradeArtworkUrl(it) }
                    ?: ""
                ArtistProfileInfo(
                    name = cleanName,
                    artistId = artistId,
                    imageUrl = artistImg,
                )
            }
        }

        resolvedArtists
            .filter { it.imageUrl.isNotBlank() }
            .forEachIndexed { idx, artistInfo ->
                slides.add(
                    HeroSpotlight(
                        id = "last_artist_${lastEntry.id}_$idx",
                        eyebrow = "Last listened",
                        title = artistInfo.name.ifBlank { lastEntry.artist },
                        subtitle = lastEntry.title,
                        imageUrl = artistInfo.imageUrl,
                        type = if (!artistInfo.artistId.isNullOrBlank()) CardType.ARTIST else CardType.TRACK,
                        track = lastTrack,
                        targetId = artistInfo.artistId,
                    ),
                )
            }

        slides.add(
            HeroSpotlight(
                id = "last_track_${lastEntry.id}",
                eyebrow = "Last listened",
                title = lastEntry.title,
                subtitle = lastEntry.artist,
                imageUrl = lastTrackArt,
                type = CardType.TRACK,
                track = lastTrack,
            ),
        )

        // 5+ tracks listened (nowPlaying + at least 4 previous tracks): show remaining 3 last listened tracks as "For you"
        if (previousTracks.size >= 4) {
            previousTracks.drop(1).take(3).forEach { entry ->
                val upgradedArt = InnerTubeClient.upgradeArtworkUrl(entry.thumbnailUrl)
                slides.add(
                    HeroSpotlight(
                        id = "for_you_${entry.id}",
                        eyebrow = "For you",
                        title = entry.title,
                        subtitle = entry.artist,
                        imageUrl = upgradedArt,
                        type = CardType.TRACK,
                        track = entry.toTrack().copy(thumbnailUrl = upgradedArt),
                    ),
                )
            }
        }

        slides
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Search, Explore & History-Based Suggestions
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchFilter = MutableStateFlow(SearchFilter.SONGS)
    val searchFilter: StateFlow<SearchFilter> = _searchFilter.asStateFlow()

    private val _rawSearchState = MutableStateFlow<SearchUiState>(SearchUiState.Idle)
    val searchState: StateFlow<SearchUiState> = combine(
        _rawSearchState,
        contentFilterRule,
    ) { state, rule ->
        if (state is SearchUiState.Success && (rule.hideExplicit || rule.hideVideos || rule.hideAi)) {
            val r = state.results
            SearchUiState.Success(
                r.copy(
                    songs = r.songs.filterNot { isTrackHidden(it, rule) },
                    videos = if (rule.hideVideos) emptyList() else r.videos.filterNot { isTrackHidden(it, rule) },
                    albums = r.albums.filterNot { isCardHidden(it, rule) },
                    playlists = r.playlists.filterNot { isCardHidden(it, rule) },
                ),
            )
        } else {
            state
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SearchUiState.Idle)

    private var searchJob: Job? = null

    private val _exploreState = MutableStateFlow<ExploreUiState>(ExploreUiState.Loading)
    val exploreState: StateFlow<ExploreUiState> = _exploreState.asStateFlow()

    private val _suggestionsCache = MutableStateFlow(SuggestionsFetchCache())
    private val inFlightSuggestedArtistNames = mutableSetOf<String>()
    private var lastSuggestedSeedKey: String? = null

    val suggestionsState: StateFlow<SuggestionsUiState> = combine(
        history,
        subscribedArtists,
        _suggestionsCache,
        suggestedArtistProfiles,
        contentFilterRule,
    ) { historyList, subList, cache, resolvedArtistsMap, rule ->
        if (historyList.isEmpty()) {
            return@combine SuggestionsUiState(hasHistory = false)
        }

        // Build Unique Artists from the user's listening history (only real artist portraits, never track covers)
        val artistAggregates = linkedMapOf<String, SuggestedArtist>()
        historyList.forEach { entry ->
            val names = InnerTubeClient.parseArtistNamesFallback(entry.artist)
                .ifEmpty { listOf(entry.artist) }
            names.forEachIndexed { idx, rawName ->
                val cleanName = rawName.trim()
                if (cleanName.isBlank() || cleanName.equals("Unknown artist", ignoreCase = true)) return@forEachIndexed
                val key = cleanName.lowercase()
                val normKey = InnerTubeClient.normalizeArtistMatchKey(cleanName)
                val existing = artistAggregates[key]
                val resolvedProfile = resolvedArtistsMap[key] ?: resolvedArtistsMap[normKey]
                val subMatch = subList.firstOrNull {
                    it.name.equals(cleanName, ignoreCase = true) ||
                        InnerTubeClient.doesArtistNameMatch(it.name, cleanName) ||
                        (idx == 0 && names.size == 1 && !entry.artistId.isNullOrBlank() && it.id == entry.artistId)
                }
                val bestId = existing?.artistId
                    ?: resolvedProfile?.artistId
                    ?: subMatch?.id
                    ?: if (idx == 0 && names.size == 1) entry.artistId else null
                val bestImage = listOfNotNull(
                    resolvedProfile?.imageUrl?.takeIf { it.isNotBlank() && !InnerTubeClient.isUltraWideBannerUrl(it) },
                    subMatch?.thumbnailUrl?.takeIf { it.isNotBlank() }?.let { InnerTubeClient.upgradeArtworkUrl(it) },
                    existing?.imageUrl?.takeIf { it.isNotBlank() },
                ).firstOrNull().orEmpty()
                val addPlays = entry.playCount.coerceAtLeast(1)
                artistAggregates[key] = SuggestedArtist(
                    name = cleanName,
                    artistId = bestId,
                    imageUrl = bestImage,
                    playCount = (existing?.playCount ?: 0) + addPlays,
                )
            }
        }
        val uniqueArtists = artistAggregates.values
            .sortedByDescending { it.playCount }
            .take(12)

        val historyFallbackSongs = historyList
            .sortedWith(compareByDescending<HistoryEntryEntity> { it.playCount }.thenByDescending { it.lastPlayedAt })
            .map { it.toTrack().copy(thumbnailUrl = InnerTubeClient.upgradeArtworkUrl(it.thumbnailUrl)) }
        val finalSongs = (cache.historySongs + historyFallbackSongs)
            .distinctBy { it.id }
            .filterNot { isTrackHidden(it, rule) }
            .take(8)

        SuggestionsUiState(
            isLoading = cache.isLoading && cache.historySongs.isEmpty(),
            suggestedSongs = finalSongs,
            uniqueArtists = uniqueArtists,
            hasHistory = true,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SuggestionsUiState())

    // Lyrics
    private val _lyricsState = MutableStateFlow<LyricsUiState>(LyricsUiState.Idle)
    val lyricsState: StateFlow<LyricsUiState> = _lyricsState.asStateFlow()
    private val lyricsCache = mutableMapOf<String, LyricsData>()
    private val trackLyricsProviders = MutableStateFlow<Map<String, LyricsProvider>>(emptyMap())

    val lyricsSettings: StateFlow<com.example.data.local.LyricsSettings> = repository.lyricsSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.example.data.local.LyricsSettings())

    val selectedLyricsProvider: StateFlow<LyricsProvider> = combine(
        currentPlayingTrackFlow,
        trackLyricsProviders,
        lyricsSettings,
    ) { track, providerMap, settings ->
        track?.let { providerMap[it.id] } ?: settings.preferredProvider
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LyricsProvider.BETTER_LYRICS)

    // Detail sheet (Playlist / Album / Artist)
    private val _rawDetailSheetState = MutableStateFlow<DetailSheetState?>(null)
    val detailSheetState: StateFlow<DetailSheetState?> = combine(
        _rawDetailSheetState,
        contentFilterRule,
    ) { state, rule ->
        val det = state?.detail
        if (det != null && (rule.hideExplicit || rule.hideVideos || rule.hideAi)) {
            state.copy(detail = det.copy(tracks = det.tracks.filterNot { isTrackHidden(it, rule) }))
        } else {
            state
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _rawArtistPageState = MutableStateFlow<ArtistPageUiState?>(null)
    val artistPageState: StateFlow<ArtistPageUiState?> = combine(
        _rawArtistPageState,
        contentFilterRule,
    ) { state, rule ->
        if (state is ArtistPageUiState.Loaded && (rule.hideExplicit || rule.hideVideos || rule.hideAi)) {
            val d = state.data
            ArtistPageUiState.Loaded(
                d.copy(
                    newRelease = d.newRelease?.takeUnless { isCardHidden(it, rule) },
                    topSongs = d.topSongs.filterNot { isTrackHidden(it, rule) },
                    albums = d.albums.filterNot { isCardHidden(it, rule) },
                    singlesAndEps = d.singlesAndEps.filterNot { isCardHidden(it, rule) },
                    videos = if (rule.hideVideos) emptyList() else d.videos.filterNot { isTrackHidden(it, rule) },
                    playlists = d.playlists.filterNot { isCardHidden(it, rule) },
                ),
            )
        } else {
            state
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    private var artistPageJob: Job? = null

    private val _rawPlaylistPageState = MutableStateFlow<PlaylistPageUiState?>(null)
    val playlistPageState: StateFlow<PlaylistPageUiState?> = combine(
        _rawPlaylistPageState,
        contentFilterRule,
    ) { state, rule ->
        if (state is PlaylistPageUiState.Loaded && (rule.hideExplicit || rule.hideVideos || rule.hideAi)) {
            state.copy(
                detail = state.detail.copy(
                    tracks = state.detail.tracks.filterNot { isTrackHidden(it, rule) },
                ),
            )
        } else {
            state
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    private var playlistPageJob: Job? = null

    val savedPlaylistIds: StateFlow<Set<String>> = repository.savedPlaylistIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val pinnedPlaylistIds: StateFlow<Set<String>> = repository.pinnedPlaylistIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val storageSettings: StateFlow<com.example.data.local.StorageSettings> = repository.storageSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.example.data.local.StorageSettings())

    // Player / Lyrics modal visibility
    private val _isFullPlayerOpen = MutableStateFlow(false)
    val isFullPlayerOpen: StateFlow<Boolean> = _isFullPlayerOpen.asStateFlow()

    private val _isLyricsOpen = MutableStateFlow(false)
    val isLyricsOpen: StateFlow<Boolean> = _isLyricsOpen.asStateFlow()

    init {
        playbackController.connect()
        playbackController.setOnTrackStartedListener { track ->
            loadLyricsForTrack(track)
        }
        playbackController.restoreLastPlayback()
        viewModelScope.launch {
            repository.displayName.collect {
                displayNameLoaded.value = true
            }
        }
        viewModelScope.launch {
            combine(currentPlayingTrackFlow, repository.history) { current, list ->
                val nowPlaying = current ?: list.firstOrNull()?.toTrack()
                val lastListened = nowPlaying?.let { np -> list.firstOrNull { it.id != np.id }?.toTrack() }
                listOfNotNull(nowPlaying, lastListened)
            }.collect { tracksToResolve ->
                tracksToResolve.forEach { track ->
                    if (track.id.isBlank() ||
                        trackArtistProfilesCache.value.containsKey(track.id) ||
                        !inFlightTrackArtistKeys.add(track.id)
                    ) {
                        return@forEach
                    }
                    launch {
                        try {
                            repository.fetchTrackArtistProfiles(track.id, track.artistId, track.artist)
                                .onSuccess { profiles ->
                                    if (profiles.isNotEmpty()) {
                                        trackArtistProfilesCache.value =
                                            trackArtistProfilesCache.value + (track.id to profiles)
                                    }
                                }
                        } finally {
                            inFlightTrackArtistKeys.remove(track.id)
                        }
                    }
                }
            }
        }
        loadHomeFeed()
        loadExploreFeed()
        observeHistoryForSuggestions()
        viewModelScope.launch {
            var wasOffline = isOffline.value
            isOffline.collect { offlineNow ->
                if (wasOffline != offlineNow) {
                    val activeTrack = playbackState.value.currentTrack
                    if (activeTrack != null) {
                        loadLyricsForTrack(activeTrack)
                    }
                    if (!offlineNow) {
                        val currentHome = _rawHomeFeedState.value
                        if (currentHome is HomeFeedState.Error ||
                            (currentHome is HomeFeedState.Success && currentHome.isFromCache)
                        ) {
                            loadHomeFeed()
                        }
                        if (_exploreState.value is ExploreUiState.Error) {
                            loadExploreFeed()
                        }
                    }
                }
                wasOffline = offlineNow
            }
        }
        viewModelScope.launch {
            AppUpdateInstaller.installEvents.collect { event ->
                when (event) {
                    is AppUpdateInstaller.InstallEvent.Launched,
                    is AppUpdateInstaller.InstallEvent.Success -> {
                        _updateInstallState.value = UpdateInstallState.Idle
                        _updateDialogRelease.value = null
                    }
                    is AppUpdateInstaller.InstallEvent.Failed -> {
                        _updateInstallState.value = UpdateInstallState.Failed(event.message)
                    }
                }
            }
        }
        viewModelScope.launch {
            delay(800L)
            checkForAppUpdate(manual = false)
        }
    }

    fun saveDisplayName(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.saveDisplayName(name)
        }
    }

    fun saveCustomPipedInstance(url: String) {
        viewModelScope.launch {
            repository.saveCustomPipedInstance(url)
        }
    }

    fun saveYoutubeCookie(cookie: String) {
        viewModelScope.launch {
            repository.saveYoutubeCookie(cookie)
        }
    }

    fun saveAppleMusicToken(token: String) {
        viewModelScope.launch {
            repository.saveAppleMusicToken(token)
        }
    }

    fun saveGithubRepo(repo: String) {
        viewModelScope.launch {
            val normalized = GitHubUpdateClient.normalizeRepoSlug(repo) ?: repo.trim()
            repository.saveGithubRepo(normalized)
        }
    }

    fun updatePlayerCustomization(customization: PlayerCustomization) {
        viewModelScope.launch {
            repository.savePlayerCustomization(customization)
        }
    }

    fun updateAppearanceSettings(settings: AppearanceSettings) {
        viewModelScope.launch {
            repository.saveAppearanceSettings(settings)
        }
    }

    fun updateContentSettings(settings: ContentSettings) {
        val languageChanged = settings.appLanguage != contentSettings.value.appLanguage
        viewModelScope.launch {
            repository.saveContentSettings(settings)
            if (languageChanged) {
                loadHomeFeed(forceRetry = true)
                loadExploreFeed()
            }
        }
    }

    fun updatePlayerAudioSettings(settings: com.example.data.local.PlayerAudioSettings) {
        viewModelScope.launch {
            repository.savePlayerAudioSettings(settings)
        }
    }

    fun updateBehaviorPrivacySettings(settings: com.example.data.local.BehaviorPrivacySettings) {
        viewModelScope.launch {
            repository.saveBehaviorPrivacySettings(settings)
        }
    }

    suspend fun resolveMusicVideoStream(
        track: Track,
        videoQuality: com.example.data.local.VideoQualityOption,
        isWifi: Boolean = true,
    ): com.example.data.model.ResolvedStream? {
        return repository.resolveMusicVideoStream(track, videoQuality, isWifi).getOrNull()
    }

    fun markTrackAsAi(track: Track) {
        viewModelScope.launch {
            repository.markTrackAsAi(track)
        }
        val remainsActive = playbackController.removeBlacklistedTrackAndAdvance(track.id)
        if (!remainsActive) {
            _isFullPlayerOpen.value = false
            _isLyricsOpen.value = false
        }
        _uiMessages.tryEmit("Marked as AI and blocked from playback")
    }

    fun unmarkAiTrack(trackId: String) {
        viewModelScope.launch {
            repository.unmarkAiTrack(trackId)
        }
    }

    fun clearMarkedAiTracks() {
        viewModelScope.launch {
            repository.clearMarkedAiTracks()
        }
    }

    fun startRadio(track: Track) {
        val blocked = markedAiTrackIds.value
        if (track.id in blocked) {
            _uiMessages.tryEmit("Marked as AI. Unmark it in Content settings to play.")
            return
        }
        viewModelScope.launch {
            repository.fetchUpNext(track.id)
                .onSuccess { upNext ->
                    val queue = listOf(track) + upNext.filter { it.id != track.id && it.id !in blocked }
                    playbackController.playTrack(track, queue)
                }
                .onFailure {
                    playbackController.playTrack(track)
                }
        }
    }

    fun checkForAppUpdate(manual: Boolean, repoOverride: String? = null) {
        viewModelScope.launch {
            val saved = repoOverride?.takeIf { it.isNotBlank() }
                ?: repository.githubRepo.firstOrNull()
                ?: BuildConfig.GITHUB_REPO
            val slug = GitHubUpdateClient.normalizeRepoSlug(saved)
            if (slug == null) {
                if (manual) {
                    _updateCheckState.value = UpdateCheckState.Error(
                        "Enter a GitHub repo (owner/repo) above to check releases.",
                    )
                }
                return@launch
            }

            if (manual) {
                _updateCheckState.value = UpdateCheckState.Checking
            }

            repository.fetchLatestGitHubRelease(slug)
                .onSuccess { release ->
                    val newer = GitHubUpdateClient.isNewerVersion(
                        remoteRaw = release.versionName,
                        currentRaw = BuildConfig.VERSION_NAME,
                    )
                    if (newer) {
                        _updateCheckState.value = UpdateCheckState.UpdateAvailable(release)
                        val skipped = repository.skippedReleaseTag.firstOrNull()
                        if (manual || skipped != release.tagName) {
                            _updateDialogRelease.value = release
                        }
                    } else if (manual) {
                        _updateCheckState.value = UpdateCheckState.UpToDate(BuildConfig.VERSION_NAME)
                    } else {
                        _updateCheckState.value = UpdateCheckState.Idle
                    }
                }
                .onFailure { err ->
                    if (manual) {
                        _updateCheckState.value = UpdateCheckState.Error(
                            err.message ?: "Failed to check GitHub releases.",
                        )
                    }
                }
        }
    }

    fun openUpdateDialog(release: AppReleaseInfo) {
        _updateInstallState.value = UpdateInstallState.Idle
        _updateDialogRelease.value = release
    }

    fun dismissUpdateDialog() {
        updateJob?.cancel()
        updateJob = null
        _updateInstallState.value = UpdateInstallState.Idle
        _updateDialogRelease.value = null
    }

    fun skipReleaseVersion(tagName: String) {
        updateJob?.cancel()
        updateJob = null
        _updateInstallState.value = UpdateInstallState.Idle
        _updateDialogRelease.value = null
        viewModelScope.launch {
            repository.saveSkippedReleaseTag(tagName)
        }
    }

    fun buildInstallPermissionIntent() = updateInstaller.buildInstallPermissionIntent()

    fun onAppResumedForUpdate() {
        val pending = (_updateInstallState.value as? UpdateInstallState.NeedsInstallPermission)?.release
            ?: return
        if (updateInstaller.canRequestPackageInstalls()) {
            startInAppUpdate(pending)
        }
    }

    fun startInAppUpdate(release: AppReleaseInfo) {
        if (_updateInstallState.value is UpdateInstallState.Downloading) return
        if (!updateInstaller.canRequestPackageInstalls()) {
            _updateInstallState.value = UpdateInstallState.NeedsInstallPermission(release)
            return
        }
        updateJob?.cancel()
        updateJob = viewModelScope.launch {
            _updateInstallState.value = UpdateInstallState.Downloading(0f, 0L, -1L)
            updateInstaller.downloadAndVerifyApk(release) { progress, downloaded, total ->
                _updateInstallState.value = UpdateInstallState.Downloading(progress, downloaded, total)
            }.onSuccess { apkFile ->
                _updateInstallState.value = UpdateInstallState.Installing
                runCatching {
                    updateInstaller.launchPackageInstaller(apkFile)
                }.onFailure { err ->
                    _updateInstallState.value = UpdateInstallState.Failed(
                        err.message ?: "Unable to launch Android installer.",
                    )
                }
            }.onFailure { err ->
                _updateInstallState.value = UpdateInstallState.Failed(
                    err.message ?: "Update download failed.",
                )
            }
        }
    }

    fun loadHomeFeed(forceRetry: Boolean = false) {
        viewModelScope.launch {
            if (isOffline.value && !forceRetry) {
                val cached = repository.getCachedHomeFeed()
                if (cached != null && cached.sections.isNotEmpty()) {
                    _rawHomeFeedState.value = HomeFeedState.Success(
                        sections = cached.sections,
                        featured = cached.featuredItems,
                        isFromCache = true,
                    )
                } else {
                    _rawHomeFeedState.value = HomeFeedState.Error(
                        "You're offline. Connect once to cache your Home feed.",
                    )
                }
                return@launch
            }
            _rawHomeFeedState.value = HomeFeedState.Loading
            repository.fetchHomeFeed()
                .onSuccess { feed ->
                    _rawHomeFeedState.value = HomeFeedState.Success(
                        sections = feed.sections,
                        featured = feed.featuredItems,
                        isFromCache = false,
                    )
                }
                .onFailure { err ->
                    val cached = repository.getCachedHomeFeed()
                    if (cached != null && cached.sections.isNotEmpty()) {
                        _rawHomeFeedState.value = HomeFeedState.Success(
                            sections = cached.sections,
                            featured = cached.featuredItems,
                            isFromCache = true,
                        )
                    } else {
                        _rawHomeFeedState.value = HomeFeedState.Error(
                            err.message ?: "Unable to reach YouTube Music right now.",
                        )
                    }
                }
        }
    }

    fun loadExploreFeed() {
        viewModelScope.launch {
            if (isOffline.value) {
                _exploreState.value = ExploreUiState.Error("You're offline. Connect to browse Charts & Moods.")
                return@launch
            }
            _exploreState.value = ExploreUiState.Loading
            repository.fetchExploreData()
                .onSuccess { data ->
                    _exploreState.value = ExploreUiState.Success(data)
                }
                .onFailure { err ->
                    _exploreState.value = ExploreUiState.Error(
                        err.message ?: "Unable to load Explore right now.",
                    )
                }
        }
    }

    fun openMoodOrGenre(mood: MoodGenreItem) {
        _rawDetailSheetState.value = DetailSheetState(isLoading = true)
        viewModelScope.launch {
            repository.fetchMoodCategoryDetail(mood)
                .onSuccess { detail ->
                    _rawDetailSheetState.value = DetailSheetState(isLoading = false, detail = detail)
                }
                .onFailure { err ->
                    _rawDetailSheetState.value = DetailSheetState(
                        isLoading = false,
                        error = err.message ?: "Failed to load ${mood.title}",
                    )
                }
        }
    }

    fun openArtistFromSuggestion(artist: SuggestedArtist) {
        val knownId = artist.artistId?.takeIf { it.isNotBlank() }
        if (knownId != null) {
            openArtistPage(knownId, artist.name)
            return
        }
        artistPageJob?.cancel()
        _rawDetailSheetState.value = null
        _rawPlaylistPageState.value = null
        _isFullPlayerOpen.value = false
        _isLyricsOpen.value = false
        _rawArtistPageState.value = ArtistPageUiState.Loading(
            artistId = "resolving_${artist.name.hashCode()}",
            fallbackTitle = artist.name,
        )
        artistPageJob = viewModelScope.launch {
            val foundList = repository.search(artist.name, SearchFilter.ARTISTS)
                .getOrNull()
                ?.artists
                .orEmpty()
            val found = InnerTubeClient.findBestMatchingArtistCard(foundList, artist.name, requireThumbnail = false)
                ?: foundList.singleOrNull()
            if (found != null) {
                openArtistPage(
                    found.id,
                    found.title.ifBlank { artist.name },
                )
            } else {
                _rawArtistPageState.value = null
                submitSearch(artist.name)
            }
        }
    }

    private fun observeHistoryForSuggestions() {
        viewModelScope.launch {
            combine(history, isOffline) { list, offline -> list to offline }
                .collect { (historyList, offline) ->
                    if (offline) return@collect

                    if (historyList.isEmpty()) {
                        lastSuggestedSeedKey = null
                        _suggestionsCache.value = SuggestionsFetchCache()
                        return@collect
                    }

                    // 1. Refresh song recommendations seeded by top/recent history tracks
                    val seedTracks = (historyList.take(2) + historyList.sortedByDescending { it.playCount }.take(2))
                        .distinctBy { it.id }
                        .take(3)
                    val seedKey = seedTracks.joinToString(",") { it.id }
                    if (seedKey.isNotBlank() && seedKey != lastSuggestedSeedKey) {
                        lastSuggestedSeedKey = seedKey
                        _suggestionsCache.update { it.copy(isLoading = true) }
                        launch {
                            try {
                                val recommended = mutableListOf<Track>()
                                val seenIds = mutableSetOf<String>()
                                seedTracks.forEach { seed ->
                                    val upNext = repository.fetchUpNext(seed.id).getOrDefault(emptyList())
                                    upNext.take(4).forEach { track ->
                                        val upgraded = track.copy(
                                            thumbnailUrl = InnerTubeClient.upgradeArtworkUrl(track.thumbnailUrl),
                                            sourceLabel = "Suggested for you",
                                        )
                                        if (seenIds.add(upgraded.id)) {
                                            recommended.add(upgraded)
                                        }
                                    }
                                }
                                if (recommended.isNotEmpty()) {
                                    _suggestionsCache.update { it.copy(historySongs = recommended.take(8)) }
                                }
                            } finally {
                                _suggestionsCache.update { it.copy(isLoading = false) }
                            }
                        }
                    }

                    // 2. Enrich top & recent artists with validated real artist portraits
                    val bestIdByNormName = HashMap<String, String>()
                    val totalPlaysByNormName = LinkedHashMap<String, Int>()
                    val displayNameByNormName = LinkedHashMap<String, String>()
                    historyList.forEach { entry ->
                        val names = InnerTubeClient.parseArtistNamesFallback(entry.artist)
                            .ifEmpty { listOf(entry.artist) }
                        val plays = entry.playCount.coerceAtLeast(1)
                        names.forEachIndexed { idx, rawName ->
                            val clean = rawName.trim()
                            if (clean.isBlank() || clean.equals("Unknown artist", ignoreCase = true)) return@forEachIndexed
                            val normKey = InnerTubeClient.normalizeArtistMatchKey(clean).ifBlank { clean.lowercase() }
                            displayNameByNormName.putIfAbsent(normKey, clean)
                            totalPlaysByNormName[normKey] = (totalPlaysByNormName[normKey] ?: 0) + plays
                            val candidateId = if (idx == 0 && names.size == 1) entry.artistId?.takeIf { it.startsWith("UC") } else null
                            if (!candidateId.isNullOrBlank() && !bestIdByNormName.containsKey(normKey)) {
                                bestIdByNormName[normKey] = candidateId
                            }
                        }
                    }

                    val artistCandidates = totalPlaysByNormName.entries
                        .sortedByDescending { it.value }
                        .take(24)
                        .map { (normKey, _) ->
                            val name = displayNameByNormName[normKey].orEmpty()
                            name to bestIdByNormName[normKey]
                        }

                    resolveArtistCandidates(artistCandidates)
                }
        }
    }

    fun resolveArtistNames(artistNames: List<String>) {
        if (isOffline.value || artistNames.isEmpty()) return
        val candidates = artistNames
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals("Unknown artist", ignoreCase = true) }
            .distinctBy { InnerTubeClient.normalizeArtistMatchKey(it).ifBlank { it.lowercase() } }
            .map { it to null as String? }
        resolveArtistCandidates(candidates)
    }

    private fun resolveArtistCandidates(candidates: List<Pair<String, String?>>) {
        candidates.forEach { (artistName, maybeId) ->
            val key = artistName.lowercase()
            val normKey = InnerTubeClient.normalizeArtistMatchKey(artistName).ifBlank { key }
            val currentMap = suggestedArtistProfiles.value
            if (currentMap.containsKey(key) ||
                currentMap.containsKey(normKey) ||
                !inFlightSuggestedArtistNames.add(normKey)
            ) {
                return@forEach
            }
            viewModelScope.launch {
                try {
                    val resolved = repository.fetchArtistProfile(maybeId, artistName)
                        .getOrNull()
                        ?.takeIf {
                            it.imageUrl.isNotBlank() &&
                                !InnerTubeClient.isUltraWideBannerUrl(it.imageUrl) &&
                                (it.name.isBlank() || InnerTubeClient.doesArtistNameMatch(it.name, artistName))
                        }
                    if (resolved != null) {
                        val updated = LinkedHashMap(suggestedArtistProfiles.value)
                        updated[key] = resolved
                        updated[normKey] = resolved
                        suggestedArtistProfiles.value = updated
                    }
                } finally {
                    inFlightSuggestedArtistNames.remove(normKey)
                }
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        if (query.isBlank()) {
            _rawSearchState.value = SearchUiState.Idle
            return
        }
        searchJob = viewModelScope.launch {
            delay(420L)
            executeSearch(query, _searchFilter.value, saveToHistory = false)
        }
    }

    fun submitSearch(query: String = _searchQuery.value) {
        _searchQuery.value = query
        searchJob?.cancel()
        if (query.isBlank()) {
            _rawSearchState.value = SearchUiState.Idle
            return
        }
        searchJob = viewModelScope.launch {
            executeSearch(query, _searchFilter.value, saveToHistory = true)
        }
    }

    fun onSearchFilterChange(filter: SearchFilter) {
        _searchFilter.value = filter
        val q = _searchQuery.value
        if (q.isNotBlank()) {
            searchJob?.cancel()
            searchJob = viewModelScope.launch {
                executeSearch(q, filter, saveToHistory = false)
            }
        }
    }

    private suspend fun executeSearch(query: String, filter: SearchFilter, saveToHistory: Boolean) {
        _rawSearchState.value = SearchUiState.Loading
        if (saveToHistory) {
            repository.saveRecentSearch(query)
        }
        repository.search(query, filter)
            .onSuccess { results ->
                _rawSearchState.value = SearchUiState.Success(results)
            }
            .onFailure { err ->
                _rawSearchState.value = SearchUiState.Error(err.message ?: "Search failed. Check your connection.")
            }
    }

    fun deleteRecentSearch(query: String) {
        viewModelScope.launch { repository.deleteRecentSearch(query) }
    }

    fun playTrack(track: Track, queue: List<Track>? = null) {
        val blocked = markedAiTrackIds.value
        if (track.id in blocked) {
            _uiMessages.tryEmit("Marked as AI. Unmark it in Content settings to play.")
            return
        }
        val filteredQueue = queue?.filterNot { it.id in blocked }
        playbackController.playTrack(track, filteredQueue)
    }

    fun playTrackFromSearch(track: Track) {
        if (track.id in markedAiTrackIds.value) {
            _uiMessages.tryEmit("Marked as AI. Unmark it in Content settings to play.")
            return
        }
        playbackController.playWithSongQueue(track)
    }

    fun openCardItem(item: CardItem, siblingQueue: List<CardItem> = emptyList()) {
        when (item.type) {
            CardType.TRACK -> {
                val track = Track(
                    id = item.id,
                    title = item.title,
                    artist = item.subtitle,
                    artistId = item.artistId,
                    albumId = item.albumId,
                    thumbnailUrl = item.thumbnailUrl,
                    durationMs = item.durationMs,
                    isExplicit = item.isExplicit,
                )
                val queue = siblingQueue.filter { it.type == CardType.TRACK }.map {
                    Track(
                        id = it.id,
                        title = it.title,
                        artist = it.subtitle,
                        artistId = it.artistId,
                        albumId = it.albumId,
                        thumbnailUrl = it.thumbnailUrl,
                        durationMs = it.durationMs,
                        isExplicit = it.isExplicit,
                    )
                }
                playTrack(track, queue.ifEmpty { listOf(track) })
            }
            CardType.ALBUM, CardType.PLAYLIST, CardType.ARTIST -> {
                openCollection(
                    id = item.id,
                    type = item.type,
                    fallbackTitle = item.title,
                    fallbackThumbnailUrl = item.thumbnailUrl,
                )
            }
        }
    }

    fun openHeroSpotlight(spotlight: HeroSpotlight) {
        if (spotlight.type == CardType.TRACK && spotlight.track != null) {
            if (spotlight.id.startsWith("now_playing_") &&
                playbackState.value.currentTrack?.id == spotlight.track.id
            ) {
                openFullPlayer()
            } else {
                playTrack(spotlight.track)
            }
        } else if (spotlight.type == CardType.ARTIST) {
            val targetArtistId = spotlight.targetId?.takeIf { it.isNotBlank() }
            if (targetArtistId != null) {
                openCollection(targetArtistId, CardType.ARTIST, spotlight.title)
            } else if (spotlight.track != null) {
                playTrack(spotlight.track)
            }
        } else if (spotlight.type == CardType.ALBUM || spotlight.type == CardType.PLAYLIST) {
            val rawId = spotlight.targetId ?: spotlight.id.substringAfter('_')
            openCollection(
                id = rawId,
                type = spotlight.type,
                fallbackTitle = spotlight.title,
                fallbackThumbnailUrl = spotlight.imageUrl,
            )
        } else if (spotlight.track != null) {
            playTrack(spotlight.track)
        }
    }

    fun openCollection(
        id: String,
        type: CardType,
        fallbackTitle: String,
        fallbackThumbnailUrl: String = "",
        clearArtistOnOpen: Boolean = true,
    ) {
        if (type == CardType.ARTIST) {
            openArtistPage(id, fallbackTitle)
            return
        }
        if (type == CardType.PLAYLIST || type == CardType.ALBUM) {
            openPlaylistPage(
                id = id,
                fallbackTitle = fallbackTitle,
                type = type,
                fallbackThumbnailUrl = fallbackThumbnailUrl,
                clearArtistOnOpen = clearArtistOnOpen,
            )
            return
        }
        _rawDetailSheetState.value = DetailSheetState(isLoading = true)
        viewModelScope.launch {
            repository.fetchCollectionDetail(id, type, fallbackTitle, fallbackThumbnailUrl)
                .onSuccess { detail ->
                    _rawDetailSheetState.value = DetailSheetState(isLoading = false, detail = detail)
                }
                .onFailure { err ->
                    _rawDetailSheetState.value = DetailSheetState(
                        isLoading = false,
                        error = err.message ?: "Failed to load details",
                    )
                }
        }
    }

    fun openPlaylistPage(
        id: String,
        fallbackTitle: String,
        type: CardType = CardType.PLAYLIST,
        fallbackThumbnailUrl: String = "",
        clearArtistOnOpen: Boolean = true,
    ) {
        playlistPageJob?.cancel()
        if (clearArtistOnOpen) {
            artistPageJob?.cancel()
            _rawArtistPageState.value = null
        }
        _rawDetailSheetState.value = null
        _isFullPlayerOpen.value = false
        _isLyricsOpen.value = false
        _rawPlaylistPageState.value = PlaylistPageUiState.Loading(
            playlistId = id,
            fallbackTitle = fallbackTitle,
            isLocal = false,
            type = type,
            fallbackThumbnailUrl = fallbackThumbnailUrl,
        )
        playlistPageJob = viewModelScope.launch {
            repository.fetchCollectionDetail(id, type, fallbackTitle, fallbackThumbnailUrl)
                .onSuccess { detail ->
                    val firstId = detail.tracks.firstOrNull()?.id
                    fun isFirstTrackVideoThumb(url: String): Boolean {
                        if (url.isBlank() || firstId.isNullOrBlank()) return false
                        val lower = url.lowercase()
                        return (lower.contains("i.ytimg.com/vi/") || lower.contains("img.youtube.com/vi/")) &&
                            lower.contains("/vi/${firstId.lowercase()}/")
                    }
                    val detailThumb = detail.thumbnailUrl.trim()
                    val fallbackThumb = fallbackThumbnailUrl.trim()
                    val detailIsGenericYt = detailThumb.contains("i.ytimg.com") ||
                        detailThumb.contains("i9.ytimg.com") ||
                        detailThumb.contains("no_thumbnail")
                    val fallbackIsCollectionArt = fallbackThumb.isNotBlank() &&
                        !isFirstTrackVideoThumb(fallbackThumb) &&
                        !fallbackThumb.contains("no_thumbnail")
                    val resolvedThumb = when {
                        detailThumb.isNotBlank() &&
                            !isFirstTrackVideoThumb(detailThumb) &&
                            !detailThumb.contains("no_thumbnail") &&
                            (!detailIsGenericYt || !fallbackIsCollectionArt) -> detailThumb
                        fallbackIsCollectionArt -> fallbackThumb
                        detailThumb.isNotBlank() && !detailThumb.contains("no_thumbnail") -> detailThumb
                        fallbackThumb.isNotBlank() -> fallbackThumb
                        else -> ""
                    }
                    _rawPlaylistPageState.value = PlaylistPageUiState.Loaded(
                        detail = detail.copy(
                            thumbnailUrl = resolvedThumb,
                            type = type,
                        ),
                        isLocal = false,
                        fallbackThumbnailUrl = fallbackThumb,
                    )
                }
                .onFailure { err ->
                    _rawPlaylistPageState.value = PlaylistPageUiState.Error(
                        playlistId = id,
                        fallbackTitle = fallbackTitle,
                        message = err.message ?: if (type == CardType.ALBUM) "Failed to load album" else "Failed to load playlist",
                        isLocal = false,
                        type = type,
                        fallbackThumbnailUrl = fallbackThumbnailUrl,
                    )
                }
        }
    }

    fun dismissPlaylistPage() {
        playlistPageJob?.cancel()
        _rawPlaylistPageState.value = null
    }

    fun openArtistPage(
        id: String,
        fallbackTitle: String,
    ) {
        artistPageJob?.cancel()
        _rawDetailSheetState.value = null
        _rawPlaylistPageState.value = null
        _isFullPlayerOpen.value = false
        _isLyricsOpen.value = false
        _rawArtistPageState.value = ArtistPageUiState.Loading(
            artistId = id,
            fallbackTitle = fallbackTitle,
        )
        artistPageJob = viewModelScope.launch {
            repository.fetchArtistDetail(id, fallbackTitle)
                .onSuccess { data ->
                    _rawArtistPageState.value = ArtistPageUiState.Loaded(data)
                }
                .onFailure { err ->
                    _rawArtistPageState.value = ArtistPageUiState.Error(
                        artistId = id,
                        fallbackTitle = fallbackTitle,
                        message = err.message ?: "Failed to load artist",
                    )
                }
        }
    }

    fun dismissArtistPage() {
        artistPageJob?.cancel()
        _rawArtistPageState.value = null
    }

    fun openLocalPlaylist(playlist: LocalPlaylistEntity) {
        val tracks = allPlaylistTracks.value
            .filter { it.playlistId == playlist.id }
            .map { it.toTrack(playlist.name) }
        _rawDetailSheetState.value = null
        _rawArtistPageState.value = null
        _isFullPlayerOpen.value = false
        _isLyricsOpen.value = false
        _rawPlaylistPageState.value = PlaylistPageUiState.Loaded(
            detail = CollectionDetail(
                id = playlist.id,
                title = playlist.name,
                subtitle = "${tracks.size} songs • Local playlist",
                thumbnailUrl = playlist.coverUrl.ifBlank { tracks.firstOrNull()?.thumbnailUrl.orEmpty() },
                type = CardType.PLAYLIST,
                tracks = tracks,
            ),
            isLocal = true,
        )
    }

    fun toggleSavePlaylist(playlistId: String) {
        viewModelScope.launch {
            repository.toggleSavedPlaylist(playlistId)
        }
    }

    fun togglePinPlaylist(playlistId: String) {
        viewModelScope.launch {
            repository.togglePinnedPlaylist(playlistId)
        }
    }

    fun importPlaylistToLibrary(detail: CollectionDetail) {
        viewModelScope.launch {
            repository.importPlaylistToLibrary(detail)
        }
    }

    fun playNextTracks(tracks: List<Track>) {
        val blocked = markedAiTrackIds.value
        val allowed = tracks.filterNot { it.id in blocked }
        if (allowed.isEmpty()) {
            if (tracks.isNotEmpty()) {
                _uiMessages.tryEmit("Marked as AI. Unmark it in Content settings to play.")
            }
            return
        }
        playbackController.playNext(allowed)
    }

    fun addTracksToQueue(tracks: List<Track>) {
        val blocked = markedAiTrackIds.value
        val allowed = tracks.filterNot { it.id in blocked }
        if (allowed.isEmpty()) {
            if (tracks.isNotEmpty()) {
                _uiMessages.tryEmit("Marked as AI. Unmark it in Content settings to play.")
            }
            return
        }
        playbackController.appendTracksToQueue(allowed)
    }

    fun downloadTracks(tracks: List<Track>) {
        tracks.forEach { track ->
            downloadTrackOnly(track)
        }
    }

    fun dismissDetailSheet() {
        _rawDetailSheetState.value = null
    }

    fun toggleLike(track: Track) {
        val liked = likedSongIds.value.contains(track.id)
        viewModelScope.launch {
            repository.toggleLike(track, liked)
        }
    }

    fun toggleArtistSubscription(id: String, name: String, thumbnailUrl: String) {
        val subscribed = subscribedArtists.value.any { it.id == id }
        viewModelScope.launch {
            repository.toggleArtistSubscription(id, name, thumbnailUrl, subscribed)
        }
    }

    fun createPlaylist(name: String, description: String = "") {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.createPlaylist(name, description)
        }
    }

    fun addTrackToPlaylist(playlistId: String, track: Track) {
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlistId, track)
        }
    }

    fun createPlaylistAndAdd(name: String, track: Track) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val playlist = repository.createPlaylist(name)
            repository.addTrackToPlaylist(playlist.id, track)
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
        }
    }

    fun downloadTrackOnly(track: Track) {
        val isDownloaded = allDownloads.value.any { it.id == track.id }
        val inProgress = downloadProgress.value[track.id]?.state == DownloadState.DOWNLOADING
        if (!isDownloaded && !inProgress) {
            downloadManager.downloadTrack(track)
        }
    }

    private fun evictTrackLyricsCache(trackId: String) {
        lyricsCache.keys.removeAll { it == trackId || it.startsWith("${trackId}_") }
    }

    fun updateStorageSettings(settings: com.example.data.local.StorageSettings) {
        viewModelScope.launch {
            repository.saveStorageSettings(settings)
        }
    }

    fun clearAllDownloads() {
        val currentIds = allDownloads.value.map { it.id }
        currentIds.forEach { id ->
            evictTrackLyricsCache(id)
            downloadManager.removeDownload(id)
        }
        downloadProgress.value.keys.toList().forEach { id ->
            downloadManager.cancelPendingDownload(id)
        }
        // Also wipe any orphaned files inside filesDir/downloads and legacy canvas_cache
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val dlDir = repository.offlineMediaStore?.downloadsDir
                dlDir?.listFiles()?.forEach { file ->
                    if (file.isFile) runCatching { file.delete() }
                }
                dlDir?.parentFile?.let { filesRoot ->
                    val legacyCanvas = java.io.File(filesRoot, "canvas_cache")
                    if (legacyCanvas.exists()) runCatching { legacyCanvas.deleteRecursively() }
                }
            }
        }
    }

    fun clearSongCache() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            repository.clearAudioTracksOnly()
        }
    }

    fun cancelPendingDownload(trackId: String) {
        downloadManager.cancelPendingDownload(trackId)
    }

    fun removeDownload(track: Track) {
        evictTrackLyricsCache(track.id)
        downloadManager.removeDownload(track.id)
    }

    fun downloadOrRemoveTrack(track: Track) {
        val isDownloaded = allDownloads.value.any { it.id == track.id }
        val inProgress = downloadProgress.value[track.id]?.state == DownloadState.DOWNLOADING
        if (isDownloaded) {
            evictTrackLyricsCache(track.id)
            downloadManager.removeDownload(track.id)
        } else if (!inProgress) {
            downloadManager.downloadTrack(track)
        }
    }

    fun getDownloadState(trackId: String): Pair<DownloadState, Float> {
        val active = downloadProgress.value[trackId]
        if (active != null && active.state == DownloadState.DOWNLOADING) {
            return DownloadState.DOWNLOADING to active.progress
        }
        val persisted = allDownloads.value.any { it.id == trackId }
        if (persisted) return DownloadState.DOWNLOADED to 1f
        return (active?.state ?: DownloadState.NOT_DOWNLOADED) to (active?.progress ?: 0f)
    }

    fun updateLyricsSettings(settings: com.example.data.local.LyricsSettings) {
        val previous = lyricsSettings.value
        val providerConfigChanged = previous.enableBetterLyrics != settings.enableBetterLyrics ||
            previous.enableYouLyPlus != settings.enableYouLyPlus ||
            previous.enableLrcLib != settings.enableLrcLib ||
            previous.preferredProvider != settings.preferredProvider
        viewModelScope.launch {
            repository.saveLyricsSettings(settings)
        }
        if (providerConfigChanged) {
            lyricsCache.clear()
            playbackState.value.currentTrack?.let { track ->
                val activeProvider = trackLyricsProviders.value[track.id]
                loadLyricsForTrack(track, activeProvider, settingsOverride = settings)
            }
        }
    }

    private fun loadLyricsForTrack(
        track: Track,
        provider: LyricsProvider? = trackLyricsProviders.value[track.id],
        settingsOverride: com.example.data.local.LyricsSettings? = null,
    ) {
        val activeSettings = settingsOverride ?: lyricsSettings.value
        val offlineNow = isOffline.value
        val modeTag = if (offlineNow) "offline" else "online"
        val cacheKey = "${track.id}_${provider?.name ?: "DEFAULT"}_${activeSettings.preferredProvider.name}_${activeSettings.enableBetterLyrics}_${activeSettings.enableYouLyPlus}_${activeSettings.enableLrcLib}_$modeTag"
        val cached = lyricsCache[cacheKey]
        if (cached != null) {
            _lyricsState.value = LyricsUiState.Loaded(cached)
            return
        }
        _lyricsState.value = LyricsUiState.Loading
        viewModelScope.launch {
            repository.fetchLyrics(track, provider, isOffline = offlineNow, settings = activeSettings)
                .onSuccess { data ->
                    lyricsCache[cacheKey] = data
                    val activeProvider = trackLyricsProviders.value[track.id]
                    if (playbackState.value.currentTrack?.id == track.id &&
                        activeProvider == provider &&
                        isOffline.value == offlineNow
                    ) {
                        _lyricsState.value = LyricsUiState.Loaded(data)
                    }
                }
                .onFailure {
                    val activeProvider = trackLyricsProviders.value[track.id]
                    if (playbackState.value.currentTrack?.id == track.id &&
                        activeProvider == provider &&
                        isOffline.value == offlineNow
                    ) {
                        _lyricsState.value = LyricsUiState.Loaded(
                            LyricsData(
                                trackId = track.id,
                                providerName = (provider ?: activeSettings.preferredProvider).label,
                            ),
                        )
                    }
                }
        }
    }

    fun switchLyricsProvider(provider: LyricsProvider) {
        val track = playbackState.value.currentTrack ?: return
        trackLyricsProviders.value = trackLyricsProviders.value + (track.id to provider)
        loadLyricsForTrack(track, provider)
    }

    fun openFullPlayer() {
        _isFullPlayerOpen.value = true
    }

    fun closeFullPlayer() {
        _isFullPlayerOpen.value = false
    }

    fun openLyrics() {
        _isLyricsOpen.value = true
        val track = playbackState.value.currentTrack
        if (track != null && _lyricsState.value !is LyricsUiState.Loaded) {
            loadLyricsForTrack(track)
        }
    }

    fun closeLyrics() {
        _isLyricsOpen.value = false
    }

    fun deleteHistoryEntry(trackId: String) {
        viewModelScope.launch { repository.deleteHistoryEntry(trackId) }
    }

    fun clearHistory() {
        viewModelScope.launch { repository.clearHistory() }
    }

    fun clearRecentSearches() {
        viewModelScope.launch { repository.clearRecentSearches() }
    }

    override fun onCleared() {
        super.onCleared()
    }

    class Factory(
        private val repository: MusicRepository,
        private val playbackController: PlaybackController,
        private val downloadManager: OfflineDownloadManager,
        private val updateInstaller: AppUpdateInstaller,
        private val networkMonitor: NetworkMonitor,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LunaViewModel(
                repository = repository,
                playbackController = playbackController,
                downloadManager = downloadManager,
                updateInstaller = updateInstaller,
                networkMonitor = networkMonitor,
            ) as T
        }
    }
}
