package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.local.LunaDatabase
import com.example.data.local.OfflineMediaStore
import com.example.data.local.UserPreferences
import com.example.data.network.AppleMusicCanvasClient
import com.example.data.network.AppUpdateInstaller
import com.example.data.network.BetterLyricsClient
import com.example.data.network.CanvasMetadataRepository
import com.example.data.network.GitHubUpdateClient
import com.example.data.network.InnerTubeClient
import com.example.data.network.LrclibClient
import com.example.data.network.NetworkMonitor
import com.example.data.network.YouLyPlusClient
import com.example.data.repository.MusicRepository
import com.example.playback.OfflineDownloadManager
import com.example.playback.PlaybackController
import com.example.playback.PlayerAudioRuntimeBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class LunaApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(): ImageLoader {
        val imageDispatcher = okhttp3.Dispatcher().apply {
            maxRequests = 48
            maxRequestsPerHost = 16
        }
        val imageHttpClient = OkHttpClient.Builder()
            .dispatcher(imageDispatcher)
            .connectionPool(okhttp3.ConnectionPool(16, 5, TimeUnit.MINUTES))
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        return ImageLoader.Builder(this)
            .okHttpClient(imageHttpClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.30)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(150L * 1024L * 1024L)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(false)
            .allowHardware(true)
            .build()
    }
}

class AppContainer(application: Application) {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cachedCustomPiped: String? = null

    @Volatile
    private var cachedYoutubeCookie: String? = null

    @Volatile
    private var cachedAppleMusicToken: String? = null

    @Volatile
    private var cachedAppLanguage: String? = null

    @Volatile
    private var cachedBlockedTrackIds: Set<String> = emptySet()

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(
            okhttp3.Dispatcher().apply {
                maxRequests = 64
                maxRequestsPerHost = 20
            },
        )
        .connectionPool(okhttp3.ConnectionPool(20, 5, TimeUnit.MINUTES))
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    val database: LunaDatabase = LunaDatabase.getInstance(application)
    val userPreferences: UserPreferences = UserPreferences(application)

    val appleMusicCanvasClient: AppleMusicCanvasClient = AppleMusicCanvasClient(
        baseHttpClient = httpClient,
        tokenOverrideProvider = { cachedAppleMusicToken },
    )

    val canvasRepository: CanvasMetadataRepository = CanvasMetadataRepository(
        appleMusicClient = appleMusicCanvasClient,
        httpClient = httpClient,
        activeCacheDir = File(application.cacheDir, "active_song_canvas"),
    )

    init {
        appScope.launch {
            runCatching { File(application.filesDir, "canvas_cache").deleteRecursively() }
            runCatching { File(application.cacheDir, "canvas_cache").deleteRecursively() }
            runCatching { File(application.cacheDir, "active_song_canvas").deleteRecursively() }
        }
        appScope.launch {
            userPreferences.customPipedInstance.collectLatest {
                cachedCustomPiped = it
            }
        }
        appScope.launch {
            userPreferences.youtubeCookie.collectLatest {
                cachedYoutubeCookie = it
            }
        }
        appScope.launch {
            userPreferences.appleMusicToken.collectLatest {
                cachedAppleMusicToken = it
                canvasRepository.clearAllCaches()
            }
        }
        appScope.launch {
            userPreferences.contentSettings.collectLatest { settings ->
                cachedAppLanguage = settings.appLanguage
            }
        }
        appScope.launch {
            userPreferences.markedAiTracks.collectLatest { list ->
                cachedBlockedTrackIds = list.mapTo(HashSet()) { it.id }
            }
        }
        appScope.launch {
            userPreferences.playerAudioSettings.collectLatest { settings ->
                PlayerAudioRuntimeBridge.update(settings)
            }
        }
    }

    val innerTubeClient: InnerTubeClient = InnerTubeClient(
        httpClient = httpClient,
        customPipedInstanceProvider = { cachedCustomPiped },
        youtubeCookieProvider = { cachedYoutubeCookie },
        appLanguageProvider = { cachedAppLanguage },
    )
    val lrclibClient: LrclibClient = LrclibClient(httpClient = httpClient)
    val betterLyricsClient: BetterLyricsClient = BetterLyricsClient(httpClient = httpClient)
    val youLyPlusClient: YouLyPlusClient = YouLyPlusClient(httpClient = httpClient)
    val gitHubUpdateClient: GitHubUpdateClient = GitHubUpdateClient(httpClient = httpClient)
    val updateInstaller: AppUpdateInstaller = AppUpdateInstaller(
        context = application,
        httpClient = httpClient,
    )

    val offlineMediaStore: OfflineMediaStore = OfflineMediaStore(
        downloadsDir = File(application.filesDir, "downloads"),
    )

    val repository: MusicRepository = MusicRepository(
        dao = database.lunaDao(),
        userPreferences = userPreferences,
        innerTubeClient = innerTubeClient,
        lrclibClient = lrclibClient,
        betterLyricsClient = betterLyricsClient,
        youLyPlusClient = youLyPlusClient,
        gitHubUpdateClient = gitHubUpdateClient,
        offlineMediaStore = offlineMediaStore,
    )

    val networkMonitor: NetworkMonitor = NetworkMonitor(application)

    val playbackController: PlaybackController = PlaybackController(
        context = application,
        repository = repository,
        isOfflineProvider = { networkMonitor.isOffline.value },
        blockedTrackIdsProvider = { cachedBlockedTrackIds },
    )

    val downloadManager: OfflineDownloadManager = OfflineDownloadManager(
        context = application,
        baseHttpClient = httpClient,
        repository = repository,
        offlineMediaStore = offlineMediaStore,
    )
}
