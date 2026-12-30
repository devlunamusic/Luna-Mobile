package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.CardItem
import com.example.data.model.CardType
import com.example.data.model.HomeFeed
import com.example.data.model.HomeSection
import com.example.data.model.LyricsProvider
import com.example.data.model.SectionStyle
import com.example.data.model.Track
import com.example.data.network.InnerTubeClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private val Context.lunaDataStore: DataStore<Preferences> by preferencesDataStore(name = "luna_prefs")

data class SavedPlaybackState(
    val track: Track,
    val positionMs: Long,
    val durationMs: Long,
)

data class StorageSettings(
    val smartTrimmerEnabled: Boolean = true,
    val maxSongCacheMb: Int = 1024,
    val songCacheQuality: String = "Same as streaming",
    val maxImageCacheMb: Int = 512,
    val maxCanvasCacheMb: Int = 256,
)

data class LyricsSettings(
    val changeLyricsOnClick: Boolean = true,
    val autoScrollLyrics: Boolean = true,
    val blurLyricsLines: Boolean = true,
    val lyricsTextSizeSp: Int = 26,
    val lyricsLineSpacing: Float = 1.3f,
    val enableBetterLyrics: Boolean = true,
    val enableYouLyPlus: Boolean = true,
    val enableLrcLib: Boolean = true,
    val preferredProvider: LyricsProvider = LyricsProvider.BETTER_LYRICS,
    val romanizeJapanese: Boolean = false,
    val romanizeKorean: Boolean = false,
    val romanizeChinese: Boolean = false,
    val romanizeHindi: Boolean = false,
    val romanizeTamil: Boolean = false,
)

data class ContentSettings(
    val appLanguage: String = "system",
    val hideExplicitContent: Boolean = false,
    val hideMusicVideos: Boolean = false,
    val hideAiContent: Boolean = false,
)

data class MarkedAiTrack(
    val id: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String = "",
    val markedAtMs: Long = System.currentTimeMillis(),
)

enum class AudioQualityOption(val label: String) {
    HIGH("High"),
    MEDIUM("Medium"),
    LOW("Low"),
}

enum class VideoQualityOption(val label: String) {
    AUTO("Auto (720p Wi-Fi / 480p mobile)"),
    HD_1080("1080p"),
    HD_720("720p"),
    SD_480("480p"),
    LOW_360("360p"),
}

data class PlayerAudioSettings(
    val audioSourceLabel: String = "YT Music",
    val audioQuality: AudioQualityOption = AudioQualityOption.HIGH,
    val skipSilence: Boolean = false,
    val audioNormalization: Boolean = false,
    val youtubeVideoPlayer: Boolean = true,
    val videoQuality: VideoQualityOption = VideoQualityOption.AUTO,
    val startTracksInVideoMode: Boolean = false,
    val keepScreenOnDuringVideo: Boolean = true,
    val transitionSeconds: Int = 0,
    val useSponsorBlock: Boolean = false,
    val autoStartOnBluetooth: Boolean = false,
    val pauseWhenVolumeZero: Boolean = false,
    val autoSkipOnError: Boolean = true,
    val keepCpuAwake: Boolean = false,
    val lowDataMode: Boolean = false,
    val stopOnTaskClear: Boolean = false,
)

data class BehaviorPrivacySettings(
    val pauseListenHistory: Boolean = false,
    val pauseSearchHistory: Boolean = false,
    val vibrationEnabled: Boolean = true,
    val disableScreenshots: Boolean = false,
)

class UserPreferences(private val context: Context) {
    private val displayNameKey = stringPreferencesKey("display_name")
    private val customPipedInstanceKey = stringPreferencesKey("custom_piped_instance")
    private val youtubeCookieKey = stringPreferencesKey("youtube_cookie")
    private val appleMusicTokenKey = stringPreferencesKey("apple_music_token")
    private val lastPlaybackKey = stringPreferencesKey("last_playback_state")
    private val githubRepoKey = stringPreferencesKey("github_repo")
    private val skippedReleaseTagKey = stringPreferencesKey("skipped_release_tag")
    private val savedPlaylistIdsKey = stringPreferencesKey("saved_playlist_ids")
    private val pinnedPlaylistIdsKey = stringPreferencesKey("pinned_playlist_ids")

    val displayName: Flow<String?> = context.lunaDataStore.data.map { prefs ->
        prefs[displayNameKey]?.takeIf { it.isNotBlank() }
    }

    val customPipedInstance: Flow<String?> = context.lunaDataStore.data.map { prefs ->
        prefs[customPipedInstanceKey]?.takeIf { it.isNotBlank() }
    }

    val youtubeCookie: Flow<String?> = context.lunaDataStore.data.map { prefs ->
        prefs[youtubeCookieKey]?.takeIf { it.isNotBlank() }
    }

    val appleMusicToken: Flow<String?> = context.lunaDataStore.data.map { prefs ->
        prefs[appleMusicTokenKey]?.takeIf { it.isNotBlank() }
    }

    val githubRepo: Flow<String?> = context.lunaDataStore.data.map { prefs ->
        prefs[githubRepoKey]?.takeIf { it.isNotBlank() }
    }

    val skippedReleaseTag: Flow<String?> = context.lunaDataStore.data.map { prefs ->
        prefs[skippedReleaseTagKey]?.takeIf { it.isNotBlank() }
    }

    val savedPlaylistIds: Flow<Set<String>> = context.lunaDataStore.data.map { prefs ->
        parseStringSet(prefs[savedPlaylistIdsKey])
    }

    val pinnedPlaylistIds: Flow<Set<String>> = context.lunaDataStore.data.map { prefs ->
        parseStringSet(prefs[pinnedPlaylistIdsKey])
    }

    private fun parseStringSet(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
        }.getOrDefault(emptySet())
    }

    private val playerCustomizationKey = stringPreferencesKey("player_customization")
    private val appearanceSettingsKey = stringPreferencesKey("appearance_settings")
    private val storageSettingsKey = stringPreferencesKey("storage_settings")
    private val lyricsSettingsKey = stringPreferencesKey("lyrics_settings")
    private val contentSettingsKey = stringPreferencesKey("content_settings")
    private val playerAudioSettingsKey = stringPreferencesKey("player_audio_settings")
    private val videoArtworkMigratedKey = booleanPreferencesKey("video_artwork_default_v1")
    private val behaviorPrivacySettingsKey = stringPreferencesKey("behavior_privacy_settings")
    private val markedAiTracksKey = stringPreferencesKey("marked_ai_tracks")

    val playerCustomization: Flow<com.example.data.model.PlayerCustomization> = context.lunaDataStore.data.map { prefs ->
        val raw = prefs[playerCustomizationKey]
        if (raw.isNullOrBlank()) {
            com.example.data.model.PlayerCustomization()
        } else {
            runCatching {
                val obj = JSONObject(raw)
                com.example.data.model.PlayerCustomization(
                    themeGradient = obj.optBoolean("themeGradient", true),
                    liveBackground = obj.optBoolean("liveBackground", true),
                    artworkCanvas = obj.optBoolean("artworkCanvas", true),
                    immersiveMode = obj.optBoolean("immersiveMode", false),
                    codecInfo = obj.optBoolean("codecInfo", false),
                    ambientGlow = obj.optBoolean("ambientGlow", true),
                    inlineLyrics = obj.optBoolean("inlineLyrics", true),
                )
            }.getOrDefault(com.example.data.model.PlayerCustomization())
        }
    }

    suspend fun savePlayerCustomization(customization: com.example.data.model.PlayerCustomization) {
        val json = JSONObject()
            .put("themeGradient", customization.themeGradient)
            .put("liveBackground", customization.liveBackground)
            .put("artworkCanvas", customization.artworkCanvas)
            .put("immersiveMode", customization.immersiveMode)
            .put("codecInfo", customization.codecInfo)
            .put("ambientGlow", customization.ambientGlow)
            .put("inlineLyrics", customization.inlineLyrics)
            .toString()
        context.lunaDataStore.edit { prefs ->
            prefs[playerCustomizationKey] = json
        }
    }

    val appearanceSettings: Flow<com.example.data.model.AppearanceSettings> = context.lunaDataStore.data.map { prefs ->
        val raw = prefs[appearanceSettingsKey]
        if (raw.isNullOrBlank()) {
            com.example.data.model.AppearanceSettings()
        } else {
            runCatching {
                val obj = JSONObject(raw)
                val modeName = obj.optString("darkThemeMode", com.example.data.model.DarkThemeMode.DARK.name)
                val mode = runCatching {
                    com.example.data.model.DarkThemeMode.valueOf(modeName)
                }.getOrDefault(com.example.data.model.DarkThemeMode.DARK)
                com.example.data.model.AppearanceSettings(
                    dynamicThemeEnabled = obj.optBoolean("dynamicThemeEnabled", false),
                    darkThemeMode = mode,
                    pureBlack = obj.optBoolean("pureBlack", false),
                )
            }.getOrDefault(com.example.data.model.AppearanceSettings())
        }
    }

    suspend fun saveAppearanceSettings(settings: com.example.data.model.AppearanceSettings) {
        val json = JSONObject()
            .put("dynamicThemeEnabled", settings.dynamicThemeEnabled)
            .put("darkThemeMode", settings.darkThemeMode.name)
            .put("pureBlack", settings.pureBlack)
            .toString()
        context.lunaDataStore.edit { prefs ->
            prefs[appearanceSettingsKey] = json
        }
    }

    val storageSettings: Flow<StorageSettings> = context.lunaDataStore.data.map { prefs ->
        val raw = prefs[storageSettingsKey]
        if (raw.isNullOrBlank()) {
            StorageSettings()
        } else {
            runCatching {
                val obj = JSONObject(raw)
                StorageSettings(
                    smartTrimmerEnabled = obj.optBoolean("smartTrimmerEnabled", true),
                    maxSongCacheMb = obj.optInt("maxSongCacheMb", 1024),
                    songCacheQuality = obj.optString("songCacheQuality", "Same as streaming")
                        .ifBlank { "Same as streaming" },
                    maxImageCacheMb = obj.optInt("maxImageCacheMb", 512),
                    maxCanvasCacheMb = obj.optInt("maxCanvasCacheMb", 256),
                )
            }.getOrDefault(StorageSettings())
        }
    }

    suspend fun saveStorageSettings(settings: StorageSettings) {
        val json = JSONObject()
            .put("smartTrimmerEnabled", settings.smartTrimmerEnabled)
            .put("maxSongCacheMb", settings.maxSongCacheMb)
            .put("songCacheQuality", settings.songCacheQuality)
            .put("maxImageCacheMb", settings.maxImageCacheMb)
            .put("maxCanvasCacheMb", settings.maxCanvasCacheMb)
            .toString()
        context.lunaDataStore.edit { prefs ->
            prefs[storageSettingsKey] = json
        }
    }

    val lyricsSettings: Flow<LyricsSettings> = context.lunaDataStore.data.map { prefs ->
        val raw = prefs[lyricsSettingsKey]
        if (raw.isNullOrBlank()) {
            LyricsSettings()
        } else {
            runCatching {
                val obj = JSONObject(raw)
                val preferredName = obj.optString("preferredProvider", LyricsProvider.BETTER_LYRICS.name)
                val preferred = runCatching { LyricsProvider.valueOf(preferredName) }
                    .getOrDefault(LyricsProvider.BETTER_LYRICS)
                LyricsSettings(
                    changeLyricsOnClick = obj.optBoolean("changeLyricsOnClick", true),
                    autoScrollLyrics = obj.optBoolean("autoScrollLyrics", true),
                    blurLyricsLines = obj.optBoolean("blurLyricsLines", true),
                    lyricsTextSizeSp = obj.optInt("lyricsTextSizeSp", 26).coerceIn(16, 40),
                    lyricsLineSpacing = obj.optDouble("lyricsLineSpacing", 1.3).toFloat().coerceIn(1.0f, 2.2f),
                    enableBetterLyrics = obj.optBoolean("enableBetterLyrics", true),
                    enableYouLyPlus = obj.optBoolean("enableYouLyPlus", true),
                    enableLrcLib = obj.optBoolean("enableLrcLib", true),
                    preferredProvider = preferred,
                    romanizeJapanese = obj.optBoolean("romanizeJapanese", false),
                    romanizeKorean = obj.optBoolean("romanizeKorean", false),
                    romanizeChinese = obj.optBoolean("romanizeChinese", false),
                    romanizeHindi = obj.optBoolean("romanizeHindi", false),
                    romanizeTamil = obj.optBoolean("romanizeTamil", false),
                )
            }.getOrDefault(LyricsSettings())
        }
    }

    suspend fun saveLyricsSettings(settings: LyricsSettings) {
        val json = JSONObject()
            .put("changeLyricsOnClick", settings.changeLyricsOnClick)
            .put("autoScrollLyrics", settings.autoScrollLyrics)
            .put("blurLyricsLines", settings.blurLyricsLines)
            .put("lyricsTextSizeSp", settings.lyricsTextSizeSp)
            .put("lyricsLineSpacing", settings.lyricsLineSpacing.toDouble())
            .put("enableBetterLyrics", settings.enableBetterLyrics)
            .put("enableYouLyPlus", settings.enableYouLyPlus)
            .put("enableLrcLib", settings.enableLrcLib)
            .put("preferredProvider", settings.preferredProvider.name)
            .put("romanizeJapanese", settings.romanizeJapanese)
            .put("romanizeKorean", settings.romanizeKorean)
            .put("romanizeChinese", settings.romanizeChinese)
            .put("romanizeHindi", settings.romanizeHindi)
            .put("romanizeTamil", settings.romanizeTamil)
            .toString()
        context.lunaDataStore.edit { prefs ->
            prefs[lyricsSettingsKey] = json
        }
    }

    val contentSettings: Flow<ContentSettings> = context.lunaDataStore.data.map { prefs ->
        val raw = prefs[contentSettingsKey]
        if (raw.isNullOrBlank()) {
            ContentSettings()
        } else {
            runCatching {
                val obj = JSONObject(raw)
                ContentSettings(
                    appLanguage = obj.optString("appLanguage", "system").ifBlank { "system" },
                    hideExplicitContent = obj.optBoolean("hideExplicitContent", false),
                    hideMusicVideos = obj.optBoolean("hideMusicVideos", false),
                    hideAiContent = obj.optBoolean("hideAiContent", false),
                )
            }.getOrDefault(ContentSettings())
        }
    }

    suspend fun saveContentSettings(settings: ContentSettings) {
        val json = JSONObject()
            .put("appLanguage", settings.appLanguage.ifBlank { "system" })
            .put("hideExplicitContent", settings.hideExplicitContent)
            .put("hideMusicVideos", settings.hideMusicVideos)
            .put("hideAiContent", settings.hideAiContent)
            .toString()
        context.lunaDataStore.edit { prefs ->
            prefs[contentSettingsKey] = json
        }
    }

    val playerAudioSettings: Flow<PlayerAudioSettings> = context.lunaDataStore.data.map { prefs ->
        val raw = prefs[playerAudioSettingsKey]
        val migrated = prefs[videoArtworkMigratedKey] == true
        if (raw.isNullOrBlank()) {
            PlayerAudioSettings()
        } else {
            runCatching {
                val obj = JSONObject(raw)
                val aq = runCatching {
                    AudioQualityOption.valueOf(obj.optString("audioQuality", AudioQualityOption.HIGH.name))
                }.getOrDefault(AudioQualityOption.HIGH)
                val vq = runCatching {
                    VideoQualityOption.valueOf(obj.optString("videoQuality", VideoQualityOption.AUTO.name))
                }.getOrDefault(VideoQualityOption.AUTO)
                PlayerAudioSettings(
                    audioSourceLabel = obj.optString("audioSourceLabel", "YT Music").ifBlank { "YT Music" },
                    audioQuality = aq,
                    skipSilence = obj.optBoolean("skipSilence", false),
                    audioNormalization = obj.optBoolean("audioNormalization", false),
                    youtubeVideoPlayer = if (migrated) {
                        obj.optBoolean("youtubeVideoPlayer", true)
                    } else {
                        true
                    },
                    videoQuality = vq,
                    startTracksInVideoMode = obj.optBoolean("startTracksInVideoMode", false),
                    keepScreenOnDuringVideo = obj.optBoolean("keepScreenOnDuringVideo", true),
                    transitionSeconds = obj.optInt("transitionSeconds", 0).coerceIn(0, 12),
                    useSponsorBlock = obj.optBoolean("useSponsorBlock", false),
                    autoStartOnBluetooth = obj.optBoolean("autoStartOnBluetooth", false),
                    pauseWhenVolumeZero = obj.optBoolean("pauseWhenVolumeZero", false),
                    autoSkipOnError = obj.optBoolean("autoSkipOnError", true),
                    keepCpuAwake = obj.optBoolean("keepCpuAwake", false),
                    lowDataMode = obj.optBoolean("lowDataMode", false),
                    stopOnTaskClear = obj.optBoolean("stopOnTaskClear", false),
                )
            }.getOrDefault(PlayerAudioSettings())
        }
    }

    suspend fun savePlayerAudioSettings(settings: PlayerAudioSettings) {
        val json = JSONObject()
            .put("audioSourceLabel", settings.audioSourceLabel.ifBlank { "YT Music" })
            .put("audioQuality", settings.audioQuality.name)
            .put("skipSilence", settings.skipSilence)
            .put("audioNormalization", settings.audioNormalization)
            .put("youtubeVideoPlayer", settings.youtubeVideoPlayer)
            .put("videoQuality", settings.videoQuality.name)
            .put("startTracksInVideoMode", settings.startTracksInVideoMode)
            .put("keepScreenOnDuringVideo", settings.keepScreenOnDuringVideo)
            .put("transitionSeconds", settings.transitionSeconds.coerceIn(0, 12))
            .put("useSponsorBlock", settings.useSponsorBlock)
            .put("autoStartOnBluetooth", settings.autoStartOnBluetooth)
            .put("pauseWhenVolumeZero", settings.pauseWhenVolumeZero)
            .put("autoSkipOnError", settings.autoSkipOnError)
            .put("keepCpuAwake", settings.keepCpuAwake)
            .put("lowDataMode", settings.lowDataMode)
            .put("stopOnTaskClear", settings.stopOnTaskClear)
            .toString()
        context.lunaDataStore.edit { prefs ->
            prefs[playerAudioSettingsKey] = json
            prefs[videoArtworkMigratedKey] = true
        }
    }

    val behaviorPrivacySettings: Flow<BehaviorPrivacySettings> = context.lunaDataStore.data.map { prefs ->
        parseBehaviorPrivacy(prefs[behaviorPrivacySettingsKey])
    }

    private fun parseBehaviorPrivacy(raw: String?): BehaviorPrivacySettings {
        if (raw.isNullOrBlank()) return BehaviorPrivacySettings()
        return runCatching {
            val obj = JSONObject(raw)
            BehaviorPrivacySettings(
                pauseListenHistory = obj.optBoolean("pauseListenHistory", false),
                pauseSearchHistory = obj.optBoolean("pauseSearchHistory", false),
                vibrationEnabled = obj.optBoolean("vibrationEnabled", true),
                disableScreenshots = obj.optBoolean("disableScreenshots", false),
            )
        }.getOrDefault(BehaviorPrivacySettings())
    }

    suspend fun isListenHistoryPaused(): Boolean {
        val raw = context.lunaDataStore.data.firstOrNull()?.get(behaviorPrivacySettingsKey)
        return parseBehaviorPrivacy(raw).pauseListenHistory
    }

    suspend fun isSearchHistoryPaused(): Boolean {
        val raw = context.lunaDataStore.data.firstOrNull()?.get(behaviorPrivacySettingsKey)
        return parseBehaviorPrivacy(raw).pauseSearchHistory
    }

    suspend fun saveBehaviorPrivacySettings(settings: BehaviorPrivacySettings) {
        val json = JSONObject()
            .put("pauseListenHistory", settings.pauseListenHistory)
            .put("pauseSearchHistory", settings.pauseSearchHistory)
            .put("vibrationEnabled", settings.vibrationEnabled)
            .put("disableScreenshots", settings.disableScreenshots)
            .toString()
        context.lunaDataStore.edit { prefs ->
            prefs[behaviorPrivacySettingsKey] = json
        }
    }

    val markedAiTracks: Flow<List<MarkedAiTrack>> = context.lunaDataStore.data.map { prefs ->
        parseMarkedAiTracks(prefs[markedAiTracksKey])
    }

    private fun parseMarkedAiTracks(raw: String?): List<MarkedAiTrack> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val title = obj.optString("title").trim()
                    if (id.isBlank() || title.isBlank()) continue
                    add(
                        MarkedAiTrack(
                            id = id,
                            title = title,
                            artist = obj.optString("artist").ifBlank { "Unknown artist" },
                            thumbnailUrl = obj.optString("thumbnailUrl"),
                            markedAtMs = obj.optLong("markedAtMs", 0L),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun serializeMarkedAiTracks(list: List<MarkedAiTrack>): String {
        val arr = JSONArray()
        list.forEach { entry ->
            arr.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("title", entry.title)
                    .put("artist", entry.artist)
                    .put("thumbnailUrl", entry.thumbnailUrl)
                    .put("markedAtMs", entry.markedAtMs),
            )
        }
        return arr.toString()
    }

    suspend fun markTrackAsAi(track: Track) {
        val cleanId = track.id.trim()
        if (cleanId.isBlank()) return
        val remoteThumb = InnerTubeClient.resolveRemoteArtworkUrl(cleanId, track.thumbnailUrl)
        context.lunaDataStore.edit { prefs ->
            val current = parseMarkedAiTracks(prefs[markedAiTracksKey]).toMutableList()
            current.removeAll { it.id == cleanId }
            current.add(
                0,
                MarkedAiTrack(
                    id = cleanId,
                    title = track.title.ifBlank { "Untitled" },
                    artist = track.artist.ifBlank { "Unknown artist" },
                    thumbnailUrl = remoteThumb,
                    markedAtMs = System.currentTimeMillis(),
                ),
            )
            prefs[markedAiTracksKey] = serializeMarkedAiTracks(current)
        }
    }

    suspend fun unmarkAiTrack(trackId: String) {
        val cleanId = trackId.trim()
        if (cleanId.isBlank()) return
        context.lunaDataStore.edit { prefs ->
            val updated = parseMarkedAiTracks(prefs[markedAiTracksKey]).filterNot { it.id == cleanId }
            prefs[markedAiTracksKey] = serializeMarkedAiTracks(updated)
        }
    }

    suspend fun clearMarkedAiTracks() {
        context.lunaDataStore.edit { prefs ->
            prefs.remove(markedAiTracksKey)
        }
    }

    suspend fun saveDisplayName(name: String) {
        context.lunaDataStore.edit { prefs ->
            prefs[displayNameKey] = name.trim()
        }
    }

    suspend fun saveCustomPipedInstance(url: String) {
        context.lunaDataStore.edit { prefs ->
            if (url.isBlank()) {
                prefs.remove(customPipedInstanceKey)
            } else {
                prefs[customPipedInstanceKey] = url.trim().trimEnd('/')
            }
        }
    }

    suspend fun saveYoutubeCookie(cookie: String) {
        context.lunaDataStore.edit { prefs ->
            if (cookie.isBlank()) {
                prefs.remove(youtubeCookieKey)
            } else {
                prefs[youtubeCookieKey] = cookie.trim()
            }
        }
    }

    suspend fun saveGithubRepo(repo: String) {
        context.lunaDataStore.edit { prefs ->
            if (repo.isBlank()) {
                prefs.remove(githubRepoKey)
            } else {
                prefs[githubRepoKey] = repo.trim()
            }
        }
    }

    suspend fun saveSkippedReleaseTag(tag: String) {
        context.lunaDataStore.edit { prefs ->
            if (tag.isBlank()) {
                prefs.remove(skippedReleaseTagKey)
            } else {
                prefs[skippedReleaseTagKey] = tag.trim()
            }
        }
    }

    suspend fun saveAppleMusicToken(token: String) {
        context.lunaDataStore.edit { prefs ->
            val cleaned = token.trim().removePrefix("Bearer ").trim()
            if (cleaned.isBlank()) {
                prefs.remove(appleMusicTokenKey)
            } else {
                prefs[appleMusicTokenKey] = cleaned
            }
        }
    }

    suspend fun toggleSavedPlaylist(playlistId: String) {
        val clean = playlistId.trim()
        if (clean.isEmpty()) return
        context.lunaDataStore.edit { prefs ->
            val current = parseStringSet(prefs[savedPlaylistIdsKey]).toMutableSet()
            if (!current.add(clean)) current.remove(clean)
            prefs[savedPlaylistIdsKey] = JSONArray(current.toList()).toString()
        }
    }

    suspend fun togglePinnedPlaylist(playlistId: String) {
        val clean = playlistId.trim()
        if (clean.isEmpty()) return
        context.lunaDataStore.edit { prefs ->
            val current = parseStringSet(prefs[pinnedPlaylistIdsKey]).toMutableSet()
            if (!current.add(clean)) current.remove(clean)
            prefs[pinnedPlaylistIdsKey] = JSONArray(current.toList()).toString()
        }
    }

    suspend fun saveLastPlaybackState(track: Track, positionMs: Long, durationMs: Long) {
        val remoteThumb = InnerTubeClient.resolveRemoteArtworkUrl(track.id, track.thumbnailUrl)
        val json = JSONObject()
            .put("id", track.id)
            .put("title", track.title)
            .put("artist", track.artist)
            .put("artistId", track.artistId ?: JSONObject.NULL)
            .put("album", track.album ?: JSONObject.NULL)
            .put("albumId", track.albumId ?: JSONObject.NULL)
            .put("thumbnailUrl", remoteThumb)
            .put("durationMs", durationMs.coerceAtLeast(track.durationMs))
            .put("isExplicit", track.isExplicit)
            .put("sourceLabel", track.sourceLabel)
            .put("positionMs", positionMs.coerceAtLeast(0L))
            .toString()

        context.lunaDataStore.edit { prefs ->
            prefs[lastPlaybackKey] = json
        }
    }

    suspend fun getLastPlaybackState(): SavedPlaybackState? {
        val raw = context.lunaDataStore.data.firstOrNull()?.get(lastPlaybackKey) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val id = obj.optString("id")
            val title = obj.optString("title")
            if (id.isBlank() || title.isBlank()) return@runCatching null
            val cleanThumb = InnerTubeClient.resolveRemoteArtworkUrl(id, obj.optString("thumbnailUrl"))
            val track = Track(
                id = id,
                title = title,
                artist = obj.optString("artist").ifBlank { "Artist" },
                artistId = obj.optString("artistId").takeIf { it.isNotBlank() && it != "null" },
                album = obj.optString("album").takeIf { it.isNotBlank() && it != "null" },
                albumId = obj.optString("albumId").takeIf { it.isNotBlank() && it != "null" },
                thumbnailUrl = cleanThumb,
                durationMs = obj.optLong("durationMs", 0L),
                isExplicit = obj.optBoolean("isExplicit", false),
                sourceLabel = obj.optString("sourceLabel").ifBlank { "Luna Mix" },
            )
            SavedPlaybackState(
                track = track,
                positionMs = obj.optLong("positionMs", 0L).coerceAtLeast(0L),
                durationMs = obj.optLong("durationMs", track.durationMs).coerceAtLeast(0L),
            )
        }.getOrNull()
    }

    private fun homeFeedCacheFile(): File = File(context.filesDir, "cached_home_feed.json")

    suspend fun saveCachedHomeFeed(feed: HomeFeed) = withContext(Dispatchers.IO) {
        if (feed.sections.isEmpty()) return@withContext
        runCatching {
            val sectionsArray = JSONArray()
            feed.sections.forEach { sec ->
                if (InnerTubeClient.isBannedHomeSection(sec.title)) return@forEach
                val itemsArray = JSONArray()
                sec.items.forEach { item ->
                    if (InnerTubeClient.isBannedHomeItem(item)) {
                        return@forEach
                    }
                    itemsArray.put(cardItemToJson(item))
                }
                if (itemsArray.length() > 0) {
                    sectionsArray.put(
                        JSONObject()
                            .put("id", sec.id)
                            .put("title", sec.title)
                            .put("style", sec.style.name)
                            .put("items", itemsArray),
                    )
                }
            }
            val featuredArray = JSONArray()
            feed.featuredItems.forEach { item ->
                featuredArray.put(cardItemToJson(item))
            }
            val root = JSONObject()
                .put("savedAt", System.currentTimeMillis())
                .put("sections", sectionsArray)
                .put("featured", featuredArray)

            val target = homeFeedCacheFile()
            val tmp = File(context.filesDir, "cached_home_feed.tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }
    }

    suspend fun getCachedHomeFeed(): HomeFeed? = withContext(Dispatchers.IO) {
        val file = homeFeedCacheFile()
        if (!file.exists() || file.length() == 0L) return@withContext null
        runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val sectionsArray = root.optJSONArray("sections") ?: return@runCatching null
            val sections = buildList {
                for (i in 0 until sectionsArray.length()) {
                    val obj = sectionsArray.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    if (title.isBlank() || InnerTubeClient.isBannedHomeSection(title)) continue
                    val style = runCatching {
                        SectionStyle.valueOf(obj.optString("style", SectionStyle.STANDARD_SQUARE.name))
                    }.getOrDefault(SectionStyle.STANDARD_SQUARE)
                    val itemsArr = obj.optJSONArray("items") ?: continue
                    val items = buildList {
                        for (j in 0 until itemsArr.length()) {
                            val item = jsonToCardItem(itemsArr.optJSONObject(j) ?: continue) ?: continue
                            if (!InnerTubeClient.isBannedHomeItem(item)) {
                                add(item)
                            }
                        }
                    }
                    if (items.isNotEmpty()) {
                        add(
                            HomeSection(
                                id = obj.optString("id").ifBlank { "cached_sec_$i" },
                                title = title,
                                items = items,
                                style = style,
                            ),
                        )
                    }
                }
            }
            if (sections.isEmpty()) return@runCatching null
            val featuredArr = root.optJSONArray("featured") ?: JSONArray()
            val featured = buildList {
                for (i in 0 until featuredArr.length()) {
                    jsonToCardItem(featuredArr.optJSONObject(i) ?: continue)?.let(::add)
                }
            }
            HomeFeed(featuredItems = featured, sections = sections)
        }.getOrNull()
    }

    private fun cardItemToJson(item: CardItem): JSONObject =
        JSONObject()
            .put("id", item.id)
            .put("title", item.title)
            .put("subtitle", item.subtitle)
            .put("thumbnailUrl", item.thumbnailUrl)
            .put("type", item.type.name)
            .put("isExplicit", item.isExplicit)
            .put("durationMs", item.durationMs)
            .put("artistId", item.artistId ?: JSONObject.NULL)
            .put("albumId", item.albumId ?: JSONObject.NULL)

    private fun jsonToCardItem(obj: JSONObject): CardItem? {
        val id = obj.optString("id").trim()
        val title = obj.optString("title").trim()
        if (id.isBlank() || title.isBlank()) return null
        val type = runCatching {
            CardType.valueOf(obj.optString("type", CardType.PLAYLIST.name))
        }.getOrDefault(CardType.PLAYLIST)
        return CardItem(
            id = id,
            title = title,
            subtitle = obj.optString("subtitle"),
            thumbnailUrl = obj.optString("thumbnailUrl"),
            type = type,
            isExplicit = obj.optBoolean("isExplicit", false),
            durationMs = obj.optLong("durationMs", 0L),
            artistId = obj.optString("artistId").takeIf { it.isNotBlank() && it != "null" },
            albumId = obj.optString("albumId").takeIf { it.isNotBlank() && it != "null" },
        )
    }
}
