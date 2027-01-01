package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import java.util.Locale
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.OfflineMediaStore
import com.example.data.model.Track
import com.example.data.model.UpdateCheckState
import com.example.data.network.AppUpdateInstaller
import com.example.data.network.CanvasMetadataRepository
import com.example.ui.LunaViewModel
import com.example.ui.components.FloatingBottomChrome
import com.example.ui.components.LocalIsOffline
import com.example.ui.components.LocalOfflineMediaStore
import com.example.ui.components.LunaTab
import com.example.ui.components.rememberArtworkModel
import com.example.ui.components.rememberArtworkPalette
import com.example.ui.screens.AboutLunaDialog
import com.example.ui.screens.AddToPlaylistDialog
import com.example.ui.screens.AppearanceSettingsScreen
import com.example.ui.screens.BehaviorSettingsScreen
import com.example.ui.screens.CollectionDetailBottomSheet
import com.example.ui.screens.ContentSettingsScreen
import com.example.ui.screens.DeveloperNewsScreen
import com.example.ui.screens.DisplayNameOnboardingDialog
import com.example.ui.screens.EditAccountDialog
import com.example.ui.screens.FullPlayerScreen
import com.example.ui.ArtistPageUiState
import com.example.ui.PlaylistPageUiState
import com.example.ui.screens.ArtistProfileScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.InternetSettingsDialog
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ListeningStatsScreen
import com.example.ui.screens.LyricsScreen
import com.example.ui.screens.LyricsSettingsScreen
import com.example.ui.screens.PlayerAudioSettingsScreen
import com.example.ui.screens.PlayerCustomizationBottomSheet
import com.example.ui.screens.PlaylistDetailScreen
import com.example.ui.screens.ProfileQuickMenuOverlay
import com.example.ui.screens.QueueBottomSheet
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsModalDestination
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StorageScreen
import com.example.ui.screens.UpdateAvailableDialog
import com.example.ui.screens.UpdatesSettingsDialog
import com.example.ui.theme.LunaMusicTheme
import com.example.ui.theme.LunaObsidian
import kotlinx.coroutines.flow.merge

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        val lang = newBase.getSharedPreferences(LOCALE_PREFS, android.content.Context.MODE_PRIVATE)
            .getString(KEY_APP_LANGUAGE, "system")
            .orEmpty()
        if (lang.isNotBlank() && lang != "system") {
            val locale = Locale.forLanguageTag(lang)
            Locale.setDefault(locale)
            val config = Configuration(newBase.resources.configuration)
            config.setLocale(locale)
            super.attachBaseContext(newBase.createConfigurationContext(config))
        } else {
            super.attachBaseContext(newBase)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val container = (application as LunaApp).container

        setContent {
            val vm: LunaViewModel = viewModel(
                factory = LunaViewModel.Factory(
                    repository = container.repository,
                    playbackController = container.playbackController,
                    downloadManager = container.downloadManager,
                    updateInstaller = container.updateInstaller,
                    networkMonitor = container.networkMonitor,
                ),
            )
            val appearanceSettings by vm.appearanceSettings.collectAsStateWithLifecycle()
            LunaMusicTheme(appearanceSettings = appearanceSettings) {
                LunaRootApp(
                    viewModel = vm,
                    offlineMediaStore = container.offlineMediaStore,
                    canvasRepository = container.canvasRepository,
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        (application as LunaApp).container.playbackController.persistCurrentState()
    }

    companion object {
        const val LOCALE_PREFS = "luna_locale_prefs"
        const val KEY_APP_LANGUAGE = "app_language"
    }
}

@Composable
private fun LunaRootApp(
    viewModel: LunaViewModel,
    offlineMediaStore: OfflineMediaStore,
    canvasRepository: CanvasMetadataRepository,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val displayName by viewModel.displayName.collectAsStateWithLifecycle()
    val displayNameLoaded by viewModel.displayNameLoaded.collectAsStateWithLifecycle()
    val customPiped by viewModel.customPipedInstance.collectAsStateWithLifecycle()
    val youtubeCookie by viewModel.youtubeCookie.collectAsStateWithLifecycle()
    val appleMusicToken by viewModel.appleMusicToken.collectAsStateWithLifecycle()
    val githubRepo by viewModel.githubRepo.collectAsStateWithLifecycle()
    val updateCheckState by viewModel.updateCheckState.collectAsStateWithLifecycle()
    val updateDialogRelease by viewModel.updateDialogRelease.collectAsStateWithLifecycle()
    val updateInstallState by viewModel.updateInstallState.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, activity) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    activity?.let { AppUpdateInstaller.attachActivity(it) }
                    viewModel.onAppResumedForUpdate()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    activity?.let { AppUpdateInstaller.detachActivity(it) }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            activity?.let { AppUpdateInstaller.detachActivity(it) }
        }
    }

    val heroSpotlights by viewModel.heroSpotlights.collectAsStateWithLifecycle()
    val homeFeedState by viewModel.homeFeedState.collectAsStateWithLifecycle()
    val isOffline by viewModel.isOffline.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val clearedListeningTime by viewModel.clearedListeningTime.collectAsStateWithLifecycle()
    val likedSongs by viewModel.likedSongs.collectAsStateWithLifecycle()
    val likedSongIds by viewModel.likedSongIds.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val allPlaylistTracks by viewModel.allPlaylistTracks.collectAsStateWithLifecycle()
    val subscribedArtists by viewModel.subscribedArtists.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val allDownloads by viewModel.allDownloads.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()

    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val currentTrackArtists by viewModel.currentTrackArtists.collectAsStateWithLifecycle()
    val resolvedArtistImages by viewModel.resolvedArtistImages.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()
    val selectedLyricsProvider by viewModel.selectedLyricsProvider.collectAsStateWithLifecycle()
    val detailSheetState by viewModel.detailSheetState.collectAsStateWithLifecycle()
    val playlistPageState by viewModel.playlistPageState.collectAsStateWithLifecycle()
    val savedPlaylistIds by viewModel.savedPlaylistIds.collectAsStateWithLifecycle()
    val pinnedPlaylistIds by viewModel.pinnedPlaylistIds.collectAsStateWithLifecycle()
    val artistPageState by viewModel.artistPageState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchFilter by viewModel.searchFilter.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val suggestionsState by viewModel.suggestionsState.collectAsStateWithLifecycle()
    val playerCustomization by viewModel.playerCustomization.collectAsStateWithLifecycle()
    val appearanceSettings by viewModel.appearanceSettings.collectAsStateWithLifecycle()
    val storageSettings by viewModel.storageSettings.collectAsStateWithLifecycle()
    val lyricsSettings by viewModel.lyricsSettings.collectAsStateWithLifecycle()
    val contentSettings by viewModel.contentSettings.collectAsStateWithLifecycle()
    val playerAudioSettings by viewModel.playerAudioSettings.collectAsStateWithLifecycle()
    val behaviorPrivacySettings by viewModel.behaviorPrivacySettings.collectAsStateWithLifecycle()
    val markedAiTracks by viewModel.markedAiTracks.collectAsStateWithLifecycle()

    // Collect downloadProgress and toast feedback messages
    val downloadProgressMap by viewModel.downloadProgress.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        merge(viewModel.downloadEvents, viewModel.uiMessages).collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(isOffline) {
        if (isOffline) {
            canvasRepository.clearActiveSessionCanvas()
        }
    }

    val isFullPlayerOpen by viewModel.isFullPlayerOpen.collectAsStateWithLifecycle()
    val isLyricsOpen by viewModel.isLyricsOpen.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(LunaTab.HOME) }
    var isHomeBottomNavHidden by remember { mutableStateOf(false) }
    var showProfileMenu by remember { mutableStateOf(false) }
    var isHistoryOpen by remember { mutableStateOf(false) }
    var isDeveloperNewsOpen by remember { mutableStateOf(false) }
    var isSettingsOpen by remember { mutableStateOf(false) }
    var isAppearanceSettingsOpen by remember { mutableStateOf(false) }
    var isPlayerAudioOpen by remember { mutableStateOf(false) }
    var isBehaviorOpen by remember { mutableStateOf(false) }
    var isStatsOpen by remember { mutableStateOf(false) }
    var isStorageOpen by remember { mutableStateOf(false) }
    var isLyricsSettingsOpen by remember { mutableStateOf(false) }
    var isContentSettingsOpen by remember { mutableStateOf(false) }
    var activeSettingsModal by remember { mutableStateOf<SettingsModalDestination?>(null) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var trackForPlaylist by remember { mutableStateOf<Track?>(null) }

    // Apply Disable Screenshots (FLAG_SECURE)
    LaunchedEffect(activity, behaviorPrivacySettings.disableScreenshots) {
        val window = activity?.window ?: return@LaunchedEffect
        if (behaviorPrivacySettings.disableScreenshots) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    // Apply Keep Screen On during video playback
    val shouldKeepScreenOn = playerAudioSettings.keepScreenOnDuringVideo &&
        isFullPlayerOpen &&
        playbackState.isPlaying &&
        (playerAudioSettings.youtubeVideoPlayer || playbackState.currentTrack?.isVideo == true)
    LaunchedEffect(activity, shouldKeepScreenOn) {
        val window = activity?.window ?: return@LaunchedEffect
        if (shouldKeepScreenOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val currentView = LocalView.current
    LaunchedEffect(currentView, behaviorPrivacySettings.vibrationEnabled) {
        currentView.isHapticFeedbackEnabled = behaviorPrivacySettings.vibrationEnabled
    }
    val defaultHaptic = LocalHapticFeedback.current
    val resolvedHaptic = remember(defaultHaptic, behaviorPrivacySettings.vibrationEnabled) {
        if (behaviorPrivacySettings.vibrationEnabled) {
            defaultHaptic
        } else {
            object : HapticFeedback {
                override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
            }
        }
    }

    val systemDefaultLocale = remember { Locale.getDefault() }
    LaunchedEffect(contentSettings.appLanguage) {
        val lang = contentSettings.appLanguage
        context.getSharedPreferences(MainActivity.LOCALE_PREFS, android.content.Context.MODE_PRIVATE)
            .edit()
            .putString(MainActivity.KEY_APP_LANGUAGE, lang)
            .apply()
        val targetLocale = if (lang.isBlank() || lang == "system") {
            systemDefaultLocale
        } else {
            Locale.forLanguageTag(lang)
        }
        Locale.setDefault(targetLocale)
        val config = Configuration(context.resources.configuration)
        config.setLocale(targetLocale)
        @Suppress("DEPRECATION")
        context.resources.updateConfiguration(config, context.resources.displayMetrics)
    }

    CompositionLocalProvider(
        LocalIsOffline provides isOffline,
        LocalOfflineMediaStore provides offlineMediaStore,
        LocalHapticFeedback provides resolvedHaptic,
    ) {
        // Dynamic palette derived from current playing artwork (respects strict online vs offline artwork rules)
        val paletteArtworkModel = rememberArtworkModel(
            mediaId = playbackState.currentTrack?.id,
            rawUrl = playbackState.currentTrack?.thumbnailUrl,
        )
        val artworkPalette = rememberArtworkPalette(paletteArtworkModel)

        // Request POST_NOTIFICATIONS gracefully on Android 13+ only once playback actually begins
        val notificationPermissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
            onResult = {},
        )
        LaunchedEffect(playbackState.isPlaying) {
            if (playbackState.isPlaying && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }

        val isArtistOpen = artistPageState != null
        val isPlaylistOpen = playlistPageState != null
        var lastArtistState by remember { mutableStateOf<ArtistPageUiState?>(null) }
        if (artistPageState != null) {
            lastArtistState = artistPageState
        }
        var lastPlaylistState by remember { mutableStateOf<PlaylistPageUiState?>(null) }
        if (playlistPageState != null) {
            lastPlaylistState = playlistPageState
        }

        // Back handler for secondary tabs returns to Home
        BackHandler(
            enabled = !isLyricsOpen && !isFullPlayerOpen && !isSettingsOpen && !isAppearanceSettingsOpen && !isPlayerAudioOpen && !isBehaviorOpen && !isStatsOpen && !isStorageOpen && !isLyricsSettingsOpen && !isContentSettingsOpen && !isHistoryOpen && !isDeveloperNewsOpen && !isArtistOpen && !isPlaylistOpen && !showProfileMenu && currentTab != LunaTab.HOME,
        ) {
            currentTab = LunaTab.HOME
        }

        val navBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val bottomPadding = navBarBottomInset + if (playbackState.currentTrack != null) 168.dp else 96.dp
        val backdropLayer = rememberGraphicsLayer()
        var backdropOriginInRoot by remember { mutableStateOf(Offset.Zero) }

        val rootBackground = androidx.compose.material3.MaterialTheme.colorScheme.background
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(rootBackground),
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    backdropOriginInRoot = coords.positionInRoot()
                }
                .drawWithContent {
                    if (size.width > 0f && size.height > 0f) {
                        backdropLayer.record {
                            this@drawWithContent.drawContent()
                        }
                        drawLayer(backdropLayer)
                    } else {
                        drawContent()
                    }
                },
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(rootBackground),
        )
        // 3 main tabs: Home, Search, Library
        AnimatedContent(
            targetState = currentTab,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "luna_tab_switch",
        ) { tab ->
            when (tab) {
                LunaTab.HOME -> HomeScreen(
                    displayName = displayName,
                    heroSpotlights = heroSpotlights,
                    history = history,
                    homeFeedState = homeFeedState,
                    isOffline = isOffline,
                    bottomContentPadding = bottomPadding,
                    onProfileClick = { showProfileMenu = true },
                    onHeroClick = { spotlight -> viewModel.openHeroSpotlight(spotlight) },
                    onHistoryTrackClick = { track -> viewModel.playTrack(track) },
                    onCardClick = { item, siblings -> viewModel.openCardItem(item, siblings) },
                    onRetry = { viewModel.loadHomeFeed(forceRetry = true) },
                    onScrollDirectionChange = { hide -> isHomeBottomNavHidden = hide },
                )

                LunaTab.SEARCH -> SearchScreen(
                    displayName = displayName,
                    query = searchQuery,
                    filter = searchFilter,
                    searchState = searchState,
                    suggestionsState = suggestionsState,
                    recentSearches = recentSearches,
                    currentTrackId = playbackState.currentTrack?.id,
                    bottomContentPadding = bottomPadding,
                    getDownloadState = { id ->
                        val _keep = downloadProgressMap
                        viewModel.getDownloadState(id)
                    },
                    onProfileClick = { showProfileMenu = true },
                    onQueryChange = { viewModel.onSearchQueryChange(it) },
                    onSubmitSearch = { viewModel.submitSearch(it) },
                    onFilterChange = { viewModel.onSearchFilterChange(it) },
                    onDeleteRecent = { viewModel.deleteRecentSearch(it) },
                    onTrackClick = { track, _ -> viewModel.playTrackFromSearch(track) },
                    onSuggestedTrackClick = { track, queue -> viewModel.playTrack(track, queue) },
                    onCardClick = { item, siblings -> viewModel.openCardItem(item, siblings) },
                    onArtistClick = { artist -> viewModel.openArtistFromSuggestion(artist) },
                    onDownloadTrack = { track -> viewModel.downloadTrackOnly(track) },
                    onAddToPlaylist = { track -> trackForPlaylist = track },
                    onStartRadio = { track -> viewModel.startRadio(track) },
                )

                LunaTab.LIBRARY -> {
                    val pendingDownloads = remember(downloadProgressMap, downloads) {
                        val completedIds = downloads.mapTo(HashSet()) { it.id }
                        downloadProgressMap.values
                            .filter { prog ->
                                prog.track != null &&
                                    prog.trackId !in completedIds &&
                                    (prog.state == com.example.data.model.DownloadState.DOWNLOADING ||
                                        prog.state == com.example.data.model.DownloadState.FAILED)
                            }
                            .sortedBy { it.state != com.example.data.model.DownloadState.DOWNLOADING }
                    }
                    LibraryScreen(
                        likedSongs = likedSongs,
                        downloads = downloads,
                        playlists = playlists,
                        allPlaylistTracks = allPlaylistTracks,
                        subscribedArtists = subscribedArtists,
                        currentTrackId = playbackState.currentTrack?.id,
                        bottomContentPadding = bottomPadding,
                        onTrackClick = { track, queue -> viewModel.playTrack(track, queue) },
                        onRemoveDownload = { track -> viewModel.removeDownload(track) },
                        onCreatePlaylist = { name -> viewModel.createPlaylist(name) },
                        onOpenPlaylist = { pl -> viewModel.openLocalPlaylist(pl) },
                        onDeletePlaylist = { id -> viewModel.deletePlaylist(id) },
                        onOpenArtist = { id, type, name ->
                            viewModel.openCollection(id, type, name)
                        },
                        pendingDownloads = pendingDownloads,
                        onRetryDownload = { track -> viewModel.downloadTrackOnly(track) },
                        onCancelPendingDownload = { trackId -> viewModel.cancelPendingDownload(trackId) },
                        pinnedPlaylistIds = pinnedPlaylistIds,
                    )
                }
            }
        }

        // Settings overlay (opens with fade matching main pages; keeps floating MiniPlayer visible)
        AnimatedVisibility(
            visible = isSettingsOpen && !isFullPlayerOpen && !isLyricsOpen,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            SettingsScreen(
                displayName = displayName,
                palette = artworkPalette,
                playbackState = playbackState,
                selectedLyricsProvider = selectedLyricsProvider,
                history = history,
                downloads = allDownloads,
                recentSearchCount = recentSearches.size,
                isOffline = isOffline,
                updateCheckState = updateCheckState,
                bottomContentPadding = if (playbackState.currentTrack != null) 96.dp else 28.dp,
                onClose = { isSettingsOpen = false },
                onOpenDestination = { dest ->
                    when (dest) {
                        SettingsModalDestination.APPEARANCE -> isAppearanceSettingsOpen = true
                        SettingsModalDestination.PLAYER_AUDIO -> isPlayerAudioOpen = true
                        SettingsModalDestination.BEHAVIOR -> isBehaviorOpen = true
                        SettingsModalDestination.STATS -> isStatsOpen = true
                        SettingsModalDestination.STORAGE -> isStorageOpen = true
                        SettingsModalDestination.LYRICS -> isLyricsSettingsOpen = true
                        SettingsModalDestination.CONTENT -> isContentSettingsOpen = true
                        else -> activeSettingsModal = dest
                    }
                },
            )
        }

        // Storage full-page overlay (opens with fade matching main pages; keeps floating MiniPlayer visible)
        AnimatedVisibility(
            visible = isStorageOpen && !isFullPlayerOpen && !isLyricsOpen,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            StorageScreen(
                downloads = allDownloads,
                storageSettings = storageSettings,
                bottomContentPadding = navBarBottomInset + if (playbackState.currentTrack != null) 96.dp else 28.dp,
                onClose = { isStorageOpen = false },
                onUpdateSettings = { updated -> viewModel.updateStorageSettings(updated) },
                onClearAllDownloads = { viewModel.clearAllDownloads() },
                onClearSongCache = { viewModel.clearSongCache() },
            )
        }

        // Lyrics settings full-page overlay (opens with fade matching main pages; keeps floating MiniPlayer visible)
        AnimatedVisibility(
            visible = isLyricsSettingsOpen && !isFullPlayerOpen && !isLyricsOpen,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            LyricsSettingsScreen(
                lyricsSettings = lyricsSettings,
                bottomContentPadding = navBarBottomInset + if (playbackState.currentTrack != null) 96.dp else 28.dp,
                onClose = { isLyricsSettingsOpen = false },
                onUpdateSettings = { updated -> viewModel.updateLyricsSettings(updated) },
            )
        }

        // Content settings full-page overlay (opens with fade matching main pages; keeps floating MiniPlayer visible)
        AnimatedVisibility(
            visible = isContentSettingsOpen && !isFullPlayerOpen && !isLyricsOpen,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            ContentSettingsScreen(
                contentSettings = contentSettings,
                markedAiTracks = markedAiTracks,
                bottomContentPadding = navBarBottomInset + if (playbackState.currentTrack != null) 96.dp else 28.dp,
                onClose = { isContentSettingsOpen = false },
                onUpdateSettings = { updated -> viewModel.updateContentSettings(updated) },
                onUnmarkAiTrack = { trackId -> viewModel.unmarkAiTrack(trackId) },
                onClearMarkedAiTracks = { viewModel.clearMarkedAiTracks() },
            )
        }

        // Appearance settings full-page overlay (Theme + Customization; keeps floating MiniPlayer visible)
        AnimatedVisibility(
            visible = isAppearanceSettingsOpen && !isFullPlayerOpen && !isLyricsOpen,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            AppearanceSettingsScreen(
                appearanceSettings = appearanceSettings,
                customization = playerCustomization,
                bottomContentPadding = navBarBottomInset + if (playbackState.currentTrack != null) 96.dp else 28.dp,
                onClose = { isAppearanceSettingsOpen = false },
                onUpdateAppearance = { updated -> viewModel.updateAppearanceSettings(updated) },
                onUpdateCustomization = { updated -> viewModel.updatePlayerCustomization(updated) },
            )
        }

        // Player and audio full-page overlay (keeps floating MiniPlayer visible)
        AnimatedVisibility(
            visible = isPlayerAudioOpen && !isFullPlayerOpen && !isLyricsOpen,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            PlayerAudioSettingsScreen(
                settings = playerAudioSettings,
                dynamicThemeEnabled = appearanceSettings.dynamicThemeEnabled,
                pureBlack = appearanceSettings.pureBlack,
                bottomContentPadding = navBarBottomInset + if (playbackState.currentTrack != null) 96.dp else 28.dp,
                onClose = { isPlayerAudioOpen = false },
                onUpdateSettings = { updated -> viewModel.updatePlayerAudioSettings(updated) },
            )
        }

        // Behavior / Privacy full-page overlay (keeps floating MiniPlayer visible)
        AnimatedVisibility(
            visible = isBehaviorOpen && !isFullPlayerOpen && !isLyricsOpen,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            BehaviorSettingsScreen(
                settings = behaviorPrivacySettings,
                dynamicThemeEnabled = appearanceSettings.dynamicThemeEnabled,
                pureBlack = appearanceSettings.pureBlack,
                bottomContentPadding = navBarBottomInset + if (playbackState.currentTrack != null) 96.dp else 28.dp,
                onClose = { isBehaviorOpen = false },
                onUpdateSettings = { updated -> viewModel.updateBehaviorPrivacySettings(updated) },
                onClearListenHistory = { viewModel.clearHistory() },
                onClearSearchHistory = { viewModel.clearRecentSearches() },
            )
        }

        // Listening Stats full-page overlay (keeps floating MiniPlayer visible)
        AnimatedVisibility(
            visible = isStatsOpen && !isFullPlayerOpen && !isLyricsOpen,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            ListeningStatsScreen(
                history = history,
                clearedListeningTime = clearedListeningTime,
                artistImages = resolvedArtistImages,
                onResolveArtists = { names -> viewModel.resolveArtistNames(names) },
                bottomContentPadding = navBarBottomInset + if (playbackState.currentTrack != null) 96.dp else 28.dp,
                hasMiniPlayer = playbackState.currentTrack != null,
                onClose = { isStatsOpen = false },
                onPlayTrack = { track, queue ->
                    viewModel.playTrack(track, queue)
                },
            )
        }

        // History overlay (full page, behind FloatingBottomChrome so floating MiniPlayer stays visible)
        AnimatedVisibility(
            visible = isHistoryOpen && !isFullPlayerOpen && !isLyricsOpen,
            enter = slideInHorizontally { it / 3 } + fadeIn(),
            exit = slideOutHorizontally { it / 3 } + fadeOut(),
        ) {
            HistoryScreen(
                history = history,
                currentTrackId = playbackState.currentTrack?.id,
                bottomContentPadding = if (playbackState.currentTrack != null) 96.dp else 28.dp,
                onClose = { isHistoryOpen = false },
                onPlayTrack = { track, queue ->
                    viewModel.playTrack(track, queue)
                },
                onDeleteTrack = { entry -> viewModel.deleteHistoryEntry(entry.id) },
                onClearHistory = { viewModel.clearHistory() },
            )
        }

        // Developer News overlay (full page, behind FloatingBottomChrome so floating MiniPlayer stays visible)
        AnimatedVisibility(
            visible = isDeveloperNewsOpen && !isFullPlayerOpen && !isLyricsOpen,
            enter = slideInHorizontally { it / 3 } + fadeIn(),
            exit = slideOutHorizontally { it / 3 } + fadeOut(),
        ) {
            DeveloperNewsScreen(
                bottomContentPadding = if (playbackState.currentTrack != null) 96.dp else 28.dp,
                onClose = { isDeveloperNewsOpen = false },
            )
        }

        // Artist Profile full-page overlay (sits underneath PlaylistDetailScreen so opening releases slides cleanly on top)
        AnimatedVisibility(
            visible = isArtistOpen && !isFullPlayerOpen && !isLyricsOpen,
            enter = slideInHorizontally { it / 3 } + fadeIn(),
            exit = slideOutHorizontally { it / 3 } + fadeOut(),
        ) {
            (artistPageState ?: lastArtistState)?.let { state ->
                val isSub = (state as? ArtistPageUiState.Loaded)?.let { loaded ->
                    subscribedArtists.any { it.id == loaded.data.id }
                } ?: false
                ArtistProfileScreen(
                    state = state,
                    currentTrackId = playbackState.currentTrack?.id,
                    isSubscribed = isSub,
                    bottomContentPadding = navBarBottomInset + if (playbackState.currentTrack != null) 96.dp else 28.dp,
                    onClose = { viewModel.dismissArtistPage() },
                    onRetry = {
                        if (state is ArtistPageUiState.Error) {
                            viewModel.openArtistPage(
                                id = state.artistId,
                                fallbackTitle = state.fallbackTitle,
                            )
                        }
                    },
                    onPlayTrack = { track, queue -> viewModel.playTrack(track, queue) },
                    onShuffleTracks = { tracks ->
                        val shuffled = tracks.shuffled()
                        shuffled.firstOrNull()?.let { viewModel.playTrack(it, shuffled) }
                    },
                    onStartRadio = { artist ->
                        val seed = artist.topSongs.firstOrNull() ?: artist.videos.firstOrNull()
                        if (seed != null) {
                            viewModel.startRadio(seed)
                        } else {
                            viewModel.submitSearch(artist.name)
                        }
                    },
                    onToggleSubscribe = { artist ->
                        viewModel.toggleArtistSubscription(
                            id = artist.id,
                            name = artist.name,
                            thumbnailUrl = artist.heroImageUrl,
                        )
                    },
                    onOpenCard = { card ->
                        if (card.type == com.example.data.model.CardType.TRACK) {
                            viewModel.playTrack(
                                com.example.data.model.Track(
                                    id = card.id,
                                    title = card.title,
                                    artist = card.subtitle,
                                    thumbnailUrl = card.thumbnailUrl,
                                    isExplicit = card.isExplicit,
                                ),
                            )
                        } else {
                            viewModel.openCollection(
                                id = card.id,
                                type = card.type,
                                fallbackTitle = card.title,
                                fallbackThumbnailUrl = card.thumbnailUrl,
                                clearArtistOnOpen = false,
                            )
                        }
                    },
                    onDownloadTrack = { track -> viewModel.downloadTrackOnly(track) },
                    onAddToPlaylist = { track -> trackForPlaylist = track },
                )
            }
        }

        // Playlist / Album / Single / EP full-page overlay (above ArtistProfileScreen, behind FloatingBottomChrome)
        AnimatedVisibility(
            visible = isPlaylistOpen && !isFullPlayerOpen && !isLyricsOpen,
            enter = slideInHorizontally { it / 3 } + fadeIn(),
            exit = slideOutHorizontally { it / 3 } + fadeOut(),
        ) {
            (playlistPageState ?: lastPlaylistState)?.let { state ->
                val activePlaylistId = when (state) {
                    is PlaylistPageUiState.Loaded -> state.detail.id
                    is PlaylistPageUiState.Loading -> state.playlistId
                    is PlaylistPageUiState.Error -> state.playlistId
                }
                PlaylistDetailScreen(
                    state = state,
                    currentTrackId = playbackState.currentTrack?.id,
                    likedSongIds = likedSongIds,
                    isSavedPlaylist = savedPlaylistIds.contains(activePlaylistId),
                    isPinnedPlaylist = pinnedPlaylistIds.contains(activePlaylistId),
                    getDownloadState = { id ->
                        val _keep = downloadProgressMap
                        viewModel.getDownloadState(id)
                    },
                    bottomContentPadding = navBarBottomInset + if (playbackState.currentTrack != null) 96.dp else 28.dp,
                    onClose = { viewModel.dismissPlaylistPage() },
                    onRetry = {
                        if (state is PlaylistPageUiState.Error) {
                            viewModel.openPlaylistPage(
                                id = state.playlistId,
                                fallbackTitle = state.fallbackTitle,
                                type = state.type,
                                fallbackThumbnailUrl = state.fallbackThumbnailUrl,
                                clearArtistOnOpen = !isArtistOpen,
                            )
                        }
                    },
                    onPlayTrack = { track, queue -> viewModel.playTrack(track, queue) },
                    onShuffleTracks = { tracks ->
                        val shuffled = tracks.shuffled()
                        shuffled.firstOrNull()?.let { viewModel.playTrack(it, shuffled) }
                    },
                    onStartRadio = { detail ->
                        detail.tracks.firstOrNull()?.let { viewModel.startRadio(it) }
                            ?: viewModel.submitSearch(detail.title)
                    },
                    onPlayNext = { tracks -> viewModel.playNextTracks(tracks) },
                    onAddToQueue = { tracks -> viewModel.addTracksToQueue(tracks) },
                    onToggleSavePlaylist = { id -> viewModel.toggleSavePlaylist(id) },
                    onTogglePinPlaylist = { id -> viewModel.togglePinPlaylist(id) },
                    onImportPlaylist = { detail -> viewModel.importPlaylistToLibrary(detail) },
                    onDeleteLocalPlaylist = { id -> viewModel.deletePlaylist(id) },
                    onDownloadAll = { tracks -> viewModel.downloadTracks(tracks) },
                    onToggleLikeTrack = { track -> viewModel.toggleLike(track) },
                    onDownloadTrack = { track -> viewModel.downloadTrackOnly(track) },
                    onViewArtist = { track ->
                        viewModel.openArtistPage(
                            id = track.artistId ?: "artist_${track.artist.hashCode()}",
                            fallbackTitle = track.artist,
                        )
                    },
                )
            }
        }
        }

        // Floating MiniPlayer + 3-Tab Bottom Navigation Bar (nav hides on Home scroll or inside Settings / History / News / Artist)
        val showBottomNav = !isSettingsOpen && !isAppearanceSettingsOpen && !isPlayerAudioOpen && !isBehaviorOpen && !isStatsOpen && !isStorageOpen && !isLyricsSettingsOpen && !isContentSettingsOpen && !isHistoryOpen && !isDeveloperNewsOpen && !isArtistOpen && !isPlaylistOpen && (currentTab != LunaTab.HOME || !isHomeBottomNavHidden)
        FloatingBottomChrome(
            currentTab = currentTab,
            onSelectTab = {
                currentTab = it
                if (it != LunaTab.HOME) isHomeBottomNavHidden = false
            },
            currentTrack = playbackState.currentTrack,
            isPlaying = playbackState.isPlaying,
            isBuffering = playbackState.isBuffering,
            accentColor = artworkPalette.accent,
            palette = artworkPalette,
            showBottomNav = showBottomNav,
            backdropLayer = backdropLayer,
            backdropOriginProvider = { backdropOriginInRoot },
            onMiniPlayerClick = { viewModel.openFullPlayer() },
            onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
            onPrevious = { viewModel.playbackController.skipPrevious() },
            onNext = { viewModel.playbackController.skipNext() },
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        // Full Player overlay (animated slide up)
        AnimatedVisibility(
            visible = isFullPlayerOpen && playbackState.currentTrack != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            val currentTrack = playbackState.currentTrack
            val (dlState, _) = currentTrack?.let {
                val _keep = downloadProgressMap
                viewModel.getDownloadState(it.id)
            } ?: (com.example.data.model.DownloadState.NOT_DOWNLOADED to 0f)

            val resolvedVideoHeight = remember(playerAudioSettings.videoQuality, isFullPlayerOpen, isOffline) {
                val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
                val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
                val isWifi = caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true ||
                    caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) == true
                when (playerAudioSettings.videoQuality) {
                    com.example.data.local.VideoQualityOption.AUTO -> if (isWifi) 720 else 480
                    com.example.data.local.VideoQualityOption.HD_1080 -> 1080
                    com.example.data.local.VideoQualityOption.HD_720 -> 720
                    com.example.data.local.VideoQualityOption.SD_480 -> 480
                    com.example.data.local.VideoQualityOption.LOW_360 -> 360
                }
            }

            FullPlayerScreen(
                playbackState = playbackState,
                palette = artworkPalette,
                trackArtists = currentTrackArtists,
                lyricsState = lyricsState,
                selectedLyricsProvider = selectedLyricsProvider,
                isLiked = currentTrack != null && likedSongIds.contains(currentTrack.id),
                downloadState = dlState,
                customization = if (isOffline) playerCustomization.copy(artworkCanvas = false) else playerCustomization,
                videoEnabled = playerAudioSettings.youtubeVideoPlayer && !playerAudioSettings.lowDataMode && !isOffline,
                startInVideoMode = playerAudioSettings.startTracksInVideoMode && !playerAudioSettings.lowDataMode && !isOffline,
                maxVideoHeight = resolvedVideoHeight,
                resolveCanvas = { trackKey, title, artist ->
                    if (isOffline || playerAudioSettings.lowDataMode) {
                        com.example.data.model.TrackCanvasResult(trackKey = trackKey)
                    } else {
                        canvasRepository.resolveCanvas(trackKey, title, artist)
                    }
                },
                resolveVideo = { track ->
                    if (isOffline || playerAudioSettings.lowDataMode || !playerAudioSettings.youtubeVideoPlayer) {
                        null
                    } else {
                        val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
                        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
                        val isWifi = caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true ||
                            caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) == true
                        viewModel.resolveMusicVideoStream(
                            track = track,
                            videoQuality = playerAudioSettings.videoQuality,
                            isWifi = isWifi,
                        )
                    }
                },
                onClose = { viewModel.closeFullPlayer() },
                onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                onPrevious = { viewModel.playbackController.skipPrevious() },
                onNext = { viewModel.playbackController.skipNext() },
                onSeek = { pos -> viewModel.playbackController.seekTo(pos) },
                onToggleShuffle = { viewModel.playbackController.toggleShuffle() },
                onCycleRepeat = { viewModel.playbackController.cycleRepeat() },
                onToggleLike = { track -> viewModel.toggleLike(track) },
                onOpenLyrics = { viewModel.openLyrics() },
                onSelectLyricsProvider = { provider -> viewModel.switchLyricsProvider(provider) },
                onOpenQueue = { showQueueSheet = true },
                onDownloadOrRemove = { track -> viewModel.downloadTrackOnly(track) },
                onAddToPlaylist = { track -> trackForPlaylist = track },
                onSubscribeArtist = { track ->
                    viewModel.toggleArtistSubscription(
                        id = track.artistId ?: "artist_${track.artist.hashCode()}",
                        name = track.artist,
                        thumbnailUrl = track.thumbnailUrl,
                    )
                },
                onStartRadio = { track -> viewModel.startRadio(track) },
                onViewArtist = { track ->
                    viewModel.openCollection(
                        id = track.artistId ?: "artist_${track.artist.hashCode()}",
                        type = com.example.data.model.CardType.ARTIST,
                        fallbackTitle = track.artist,
                    )
                },
                onSelectArtist = { artist ->
                    viewModel.openArtistPage(
                        id = artist.artistId ?: "artist_${artist.name.hashCode()}",
                        fallbackTitle = artist.name,
                    )
                },
                onViewAlbum = { track ->
                    if (!track.albumId.isNullOrBlank()) {
                        viewModel.openCollection(
                            id = track.albumId,
                            type = com.example.data.model.CardType.ALBUM,
                            fallbackTitle = track.album ?: track.title,
                            fallbackThumbnailUrl = track.thumbnailUrl,
                        )
                    } else {
                        viewModel.submitSearch("${track.title} ${track.artist}")
                    }
                },
                onMarkAsAi = { track -> viewModel.markTrackAsAi(track) },
                onCycleSleepTimer = { viewModel.playbackController.cycleSleepTimer() },
                onCycleSpeed = { viewModel.playbackController.cyclePlaybackSpeed() },
                onUpdateCustomization = { updated -> viewModel.updatePlayerCustomization(updated) },
                onDismissError = { viewModel.playbackController.dismissError() },
            )
        }

        // Synced Lyrics overlay (Better Lyrics / LRCLIB real-time scroll)
        AnimatedVisibility(
            visible = isLyricsOpen && playbackState.currentTrack != null,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut(),
        ) {
            LyricsScreen(
                playbackState = playbackState,
                palette = artworkPalette,
                lyricsState = lyricsState,
                onClose = { viewModel.closeLyrics() },
                onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                onPrevious = { viewModel.playbackController.skipPrevious() },
                onNext = { viewModel.playbackController.skipNext() },
                onSeek = { pos -> viewModel.playbackController.seekTo(pos) },
                customization = playerCustomization,
                lyricsSettings = lyricsSettings,
            )
        }

        // Translucent top-right Profile popup menu (History, News From Developers, Settings)
        ProfileQuickMenuOverlay(
            visible = showProfileMenu && !isFullPlayerOpen && !isLyricsOpen && !isSettingsOpen && !isAppearanceSettingsOpen && !isPlayerAudioOpen && !isBehaviorOpen && !isStatsOpen && !isStorageOpen && !isLyricsSettingsOpen && !isContentSettingsOpen && !isHistoryOpen && !isDeveloperNewsOpen && artistPageState == null && playlistPageState == null,
            accentTint = artworkPalette.mid,
            hasDeveloperNewsBadge = updateCheckState is UpdateCheckState.UpdateAvailable,
            backdropLayer = backdropLayer,
            backdropOriginProvider = { backdropOriginInRoot },
            onDismiss = { showProfileMenu = false },
            onOpenHistory = {
                isSettingsOpen = false
                isDeveloperNewsOpen = false
                isHistoryOpen = true
            },
            onOpenDeveloperNews = {
                isSettingsOpen = false
                isHistoryOpen = false
                isDeveloperNewsOpen = true
            },
            onOpenSettings = {
                isHistoryOpen = false
                isDeveloperNewsOpen = false
                isSettingsOpen = true
            },
        )
        // First-launch display name onboarding prompt (saved locally) in liquid glass style
        if (displayNameLoaded && displayName == null) {
            DisplayNameOnboardingDialog(
                onSaveName = { name -> viewModel.saveDisplayName(name) },
                backdropLayer = backdropLayer,
                backdropOriginProvider = { backdropOriginInRoot },
            )
        }
    }

    // Detail bottom sheet (Playlist / Album / Artist)
    detailSheetState?.let { state ->
        val isSub = state.detail?.let { det ->
            subscribedArtists.any { it.id == det.id }
        } ?: false
        CollectionDetailBottomSheet(
            state = state,
            currentTrackId = playbackState.currentTrack?.id,
            isArtistSubscribed = isSub,
            getDownloadState = { id ->
                val _keep = downloadProgressMap
                viewModel.getDownloadState(id)
            },
            onDismiss = { viewModel.dismissDetailSheet() },
            onPlayTrack = { track, queue -> viewModel.playTrack(track, queue) },
            onDownloadTrack = { track -> viewModel.downloadTrackOnly(track) },
            onToggleSubscribe = { id, name, thumb ->
                viewModel.toggleArtistSubscription(id, name, thumb)
            },
        )
    }

    // Queue sheet
    if (showQueueSheet) {
        QueueBottomSheet(
            queue = playbackState.queue,
            currentTrackId = playbackState.currentTrack?.id,
            onDismiss = { showQueueSheet = false },
            onSelectTrack = { track ->
                viewModel.playTrack(track, playbackState.queue)
                showQueueSheet = false
            },
            onMoveTrack = { fromIndex, toIndex ->
                viewModel.playbackController.moveQueueItem(fromIndex, toIndex)
            },
            onRemoveTrack = { track ->
                viewModel.playbackController.removeFromQueue(track.id)
            },
        )
    }

    // Add to playlist dialog
    trackForPlaylist?.let { track ->
        AddToPlaylistDialog(
            track = track,
            playlists = playlists,
            onDismiss = { trackForPlaylist = null },
            onAddToExisting = { playlistId -> viewModel.addTrackToPlaylist(playlistId, track) },
            onCreateAndAdd = { name -> viewModel.createPlaylistAndAdd(name, track) },
        )
    }

    // Settings destination modals & bottom sheets
    when (activeSettingsModal) {
        SettingsModalDestination.ACCOUNT -> EditAccountDialog(
            currentName = displayName.orEmpty(),
            onDismiss = { activeSettingsModal = null },
            onSaveName = { viewModel.saveDisplayName(it) },
        )

        SettingsModalDestination.APPEARANCE -> Unit

        SettingsModalDestination.LYRICS -> Unit

        SettingsModalDestination.STATS -> Unit

        SettingsModalDestination.PLAYER_AUDIO -> Unit

        SettingsModalDestination.CONTENT -> Unit

        SettingsModalDestination.STORAGE -> Unit

        SettingsModalDestination.BEHAVIOR -> Unit

        SettingsModalDestination.INTERNET -> InternetSettingsDialog(
            isOffline = isOffline,
            currentPipedUrl = customPiped,
            currentYoutubeCookie = youtubeCookie,
            currentAppleMusicToken = appleMusicToken,
            onSavePipedUrl = { viewModel.saveCustomPipedInstance(it) },
            onSaveYoutubeCookie = { viewModel.saveYoutubeCookie(it) },
            onSaveAppleMusicToken = { viewModel.saveAppleMusicToken(it) },
            onDismiss = { activeSettingsModal = null },
        )

        SettingsModalDestination.UPDATES -> UpdatesSettingsDialog(
            currentGithubRepo = githubRepo,
            updateCheckState = updateCheckState,
            onSaveGithubRepo = { viewModel.saveGithubRepo(it) },
            onCheckForUpdate = { repo -> viewModel.checkForAppUpdate(manual = true, repoOverride = repo) },
            onOpenReleaseDialog = { release ->
                activeSettingsModal = null
                viewModel.openUpdateDialog(release)
            },
            onDismiss = { activeSettingsModal = null },
        )

        SettingsModalDestination.ABOUT -> AboutLunaDialog(
            onDismiss = { activeSettingsModal = null },
        )

        null -> Unit
    }

    // GitHub Release Auto-Update dialog (in-app download + signature-verified in-place install)
    updateDialogRelease?.let { release ->
        UpdateAvailableDialog(
            release = release,
            installState = updateInstallState,
            onDismiss = { viewModel.dismissUpdateDialog() },
            onSkipVersion = { tag -> viewModel.skipReleaseVersion(tag) },
            onUpdateNow = { info ->
                if (info.apkDownloadUrl != null) {
                    viewModel.startInAppUpdate(info)
                } else {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(info.releaseUrl)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            },
                        )
                    }
                    viewModel.dismissUpdateDialog()
                }
            },
            onOpenInstallPermissionSettings = {
                runCatching {
                    context.startActivity(viewModel.buildInstallPermissionIntent())
                }
            },
            onOpenReleaseNotes = { info ->
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(info.releaseUrl)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        },
                    )
                }
            },
        )
    }
    }
}
