package com.example.data.model

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val artistId: String? = null,
    val album: String? = null,
    val albumId: String? = null,
    val thumbnailUrl: String,
    val durationMs: Long = 0L,
    val isExplicit: Boolean = false,
    val sourceLabel: String = "Luna Mix",
    val isVideo: Boolean = false,
)

data class CardItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String,
    val type: CardType,
    val isExplicit: Boolean = false,
    val durationMs: Long = 0L,
    val artistId: String? = null,
    val albumId: String? = null,
    val isVideo: Boolean = false,
)

enum class CardType {
    TRACK,
    ALBUM,
    PLAYLIST,
    ARTIST,
}

data class HomeSection(
    val id: String,
    val title: String,
    val items: List<CardItem>,
    val style: SectionStyle = SectionStyle.STANDARD_SQUARE,
)

enum class SectionStyle {
    STANDARD_SQUARE,
    MIX_BADGE,
    ARTIST_CIRCLE,
}

data class HeroSpotlight(
    val id: String,
    val eyebrow: String,
    val title: String,
    val subtitle: String,
    val imageUrl: String,
    val type: CardType,
    val track: Track? = null,
    val targetId: String? = null,
)

data class ArtistProfileInfo(
    val name: String = "",
    val artistId: String? = null,
    val imageUrl: String = "",
)

data class ArtistPageData(
    val id: String,
    val name: String,
    val heroImageUrl: String = "",
    val description: String = "",
    val subscriberCount: Long = -1L,
    val subscribersLabel: String = "",
    val monthlyListenersLabel: String = "",
    val songsCountLabel: String = "",
    val albumsCountLabel: String = "",
    val isVerified: Boolean = false,
    val newRelease: CardItem? = null,
    val topSongs: List<Track> = emptyList(),
    val albums: List<CardItem> = emptyList(),
    val singlesAndEps: List<CardItem> = emptyList(),
    val videos: List<Track> = emptyList(),
    val playlists: List<CardItem> = emptyList(),
    val fetchedViaNewPipe: Boolean = false,
)

data class HomeFeed(
    val featuredItems: List<CardItem> = emptyList(),
    val sections: List<HomeSection> = emptyList(),
)

data class MoodGenreItem(
    val id: String,
    val title: String,
    val browseId: String? = null,
    val params: String? = null,
)

data class ExploreData(
    val moodsAndGenres: List<MoodGenreItem> = emptyList(),
)

data class SuggestedArtist(
    val name: String,
    val artistId: String? = null,
    val imageUrl: String = "",
    val playCount: Int = 1,
)

enum class SearchFilter(val label: String, val innerTubeParams: String?) {
    SONGS("Songs", "EgWKAQIIAWoKEAkQBRAKEAMQBA=="),
    VIDEOS("Videos", "EgWKAQIQAWoKEAkQBRAKEAMQBA=="),
    ARTISTS("Artists", "EgWKAQIgAWoKEAkQBRAKEAMQBA=="),
    ALBUMS("Albums", "EgWKAQIYAWoKEAkQBRAKEAMQBA=="),
    PLAYLISTS("Playlists", "EgeKAQQoAEABagoQAxAEEAkQBRAK"),
}

data class SearchResults(
    val songs: List<Track> = emptyList(),
    val videos: List<Track> = emptyList(),
    val artists: List<CardItem> = emptyList(),
    val albums: List<CardItem> = emptyList(),
    val playlists: List<CardItem> = emptyList(),
) {
    val isEmpty: Boolean
        get() = songs.isEmpty() && videos.isEmpty() && artists.isEmpty() && albums.isEmpty() && playlists.isEmpty()
}

enum class LyricsProvider(val label: String) {
    BETTER_LYRICS("BetterLyrics"),
    YOULY_PLUS("YouLyPlus"),
    LRCLIB("LRCLIB"),
}

data class LyricWord(
    val timestampMs: Long,
    val endMs: Long,
    val text: String,
)

data class LyricLine(
    val timestampMs: Long,
    val text: String,
    val endMs: Long? = null,
    val words: List<LyricWord> = emptyList(),
)

data class LyricsData(
    val trackId: String,
    val syncedLines: List<LyricLine> = emptyList(),
    val plainText: String? = null,
    val isSynced: Boolean = false,
    val providerName: String = "Auto",
)

data class PlayerCustomization(
    val themeGradient: Boolean = true,
    val liveBackground: Boolean = true,
    val artworkCanvas: Boolean = true,
    val immersiveMode: Boolean = false,
    val codecInfo: Boolean = false,
    val ambientGlow: Boolean = true,
    val inlineLyrics: Boolean = true,
)

enum class DarkThemeMode(val label: String) {
    FOLLOW_SYSTEM("Follow system"),
    LIGHT("Light"),
    DARK("Dark"),
}

data class AppearanceSettings(
    val dynamicThemeEnabled: Boolean = false,
    val darkThemeMode: DarkThemeMode = DarkThemeMode.DARK,
    val pureBlack: Boolean = false,
)

data class CollectionDetail(
    val id: String,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String,
    val type: CardType,
    val tracks: List<Track> = emptyList(),
)

enum class DownloadState {
    NOT_DOWNLOADED,
    DOWNLOADING,
    DOWNLOADED,
    FAILED,
}

data class DownloadProgress(
    val trackId: String,
    val state: DownloadState,
    val progress: Float = 0f,
    val localPath: String? = null,
    val errorMessage: String? = null,
    val track: Track? = null,
)

enum class RepeatMode {
    OFF,
    ALL,
    ONE,
}

data class ResolvedStream(
    val url: String,
    val userAgent: String,
    val isLocal: Boolean = false,
    val source: String = "InnerTube",
    val requestHeaders: Map<String, String> = emptyMap(),
    val isHls: Boolean = false,
    val extension: String = "m4a",
)

data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseName: String,
    val changelog: String,
    val releaseUrl: String,
    val apkDownloadUrl: String?,
    val publishedAt: String,
)

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class UpToDate(val currentVersion: String) : UpdateCheckState
    data class UpdateAvailable(val release: AppReleaseInfo) : UpdateCheckState
    data class Error(val message: String) : UpdateCheckState
}

sealed interface UpdateInstallState {
    data object Idle : UpdateInstallState
    data class NeedsInstallPermission(val release: AppReleaseInfo) : UpdateInstallState
    data class Downloading(
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : UpdateInstallState
    data object Installing : UpdateInstallState
    data class Failed(val message: String) : UpdateInstallState
}
