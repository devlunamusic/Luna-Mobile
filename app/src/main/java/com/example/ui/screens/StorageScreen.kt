package com.example.ui.screens

import android.os.StatFs
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.example.R
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.StorageSettings
import com.example.ui.components.StarfieldOverlay
import com.example.ui.theme.LunaIceCyan
import com.example.ui.theme.LunaObsidian
import com.example.ui.theme.LunaOutline
import com.example.ui.theme.LunaSurface
import com.example.ui.theme.LunaSurfaceElevated
import com.example.ui.theme.LunaTextPrimary
import com.example.ui.theme.LunaTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private data class StorageUsageStats(
    val downloadedBytes: Long = 0L,
    val songCacheBytes: Long = 0L,
    val imageCacheBytes: Long = 0L,
    val canvasCacheBytes: Long = 0L,
    val freeInternalBytes: Long = 0L,
) {
    val totalBytes: Long
        get() = songCacheBytes + imageCacheBytes + canvasCacheBytes
}

private val StorageClearBg = Color(0xFF362425)
private val StorageClearBorder = Color(0xFF5A3739)
private val StorageClearContent = Color(0xFFFF8F8A)
private val StorageSegmentDownloads = Color(0xFFFFFFFF)
private val StorageSegmentSongCache = Color(0xFF9EA2AC)
private val StorageSegmentImageCache = Color(0xFFE6E8EC)
private val StorageSegmentCanvasCache = Color(0xFF727680)

private val SONG_CACHE_LIMIT_OPTIONS_MB = listOf(256, 512, 1024, 2048, 4096)
private val IMAGE_CACHE_LIMIT_OPTIONS_MB = listOf(128, 256, 512, 1024, 2048)
private val CANVAS_CACHE_LIMIT_OPTIONS_MB = listOf(128, 256, 512, 1024)
private val SONG_CACHE_QUALITY_OPTIONS = listOf("Same as streaming", "High", "Medium", "Low")

@OptIn(ExperimentalCoilApi::class)
@Composable
fun StorageScreen(
    downloads: List<DownloadedTrackEntity>,
    storageSettings: StorageSettings,
    bottomContentPadding: Dp,
    onClose: () -> Unit,
    onUpdateSettings: (StorageSettings) -> Unit,
    onClearAllDownloads: () -> Unit,
    onClearSongCache: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var refreshTick by remember { mutableIntStateOf(0) }
    var stats by remember { mutableStateOf(StorageUsageStats()) }

    var showClearDownloadsConfirm by remember { mutableStateOf(false) }
    var showClearSongCacheConfirm by remember { mutableStateOf(false) }
    var showSongLimitPicker by remember { mutableStateOf(false) }
    var showSongQualityPicker by remember { mutableStateOf(false) }
    var showImageLimitPicker by remember { mutableStateOf(false) }
    var showCanvasLimitPicker by remember { mutableStateOf(false) }

    val downloadsDir = remember(context) { File(context.filesDir, "downloads") }
    val songCacheDir = remember(context) { File(context.cacheDir, "song_cache") }
    val imageCacheDir = remember(context) { File(context.cacheDir, "image_cache") }
    val canvasCacheDir = remember(context) { File(context.cacheDir, "canvas_cache") }
    val offlineCanvasDir = remember(context) { File(context.filesDir, "canvas_cache") }

    LaunchedEffect(downloads.size, refreshTick) {
        stats = withContext(Dispatchers.IO) {
            val (offlineAudioBytes, offlineArtworkBytes, offlineOtherBytes) = splitDownloadsDirBytes(downloadsDir)
            val dlDirTotalBytes = offlineAudioBytes + offlineArtworkBytes + offlineOtherBytes
            val songCacheDirBytes = directorySizeBytes(songCacheDir)
            val coilImageCacheBytes = directorySizeBytes(imageCacheDir)
            val canvasDirBytes = directorySizeBytes(canvasCacheDir) + directorySizeBytes(offlineCanvasDir)
            val freeBytes = runCatching { StatFs(context.filesDir.path).availableBytes }.getOrDefault(0L)
            StorageUsageStats(
                downloadedBytes = dlDirTotalBytes,
                songCacheBytes = offlineAudioBytes + songCacheDirBytes,
                imageCacheBytes = coilImageCacheBytes + offlineArtworkBytes,
                canvasCacheBytes = canvasDirBytes,
                freeInternalBytes = freeBytes,
            )
        }
    }

    val songCacheLimitBytes = storageSettings.maxSongCacheMb * 1024L * 1024L
    val imageCacheLimitBytes = storageSettings.maxImageCacheMb * 1024L * 1024L
    val canvasCacheLimitBytes = storageSettings.maxCanvasCacheMb * 1024L * 1024L

    val songPercent = computeUsagePercent(stats.songCacheBytes, songCacheLimitBytes)
    val imagePercent = computeUsagePercent(stats.imageCacheBytes, imageCacheLimitBytes)
    val canvasPercent = computeUsagePercent(stats.canvasCacheBytes, canvasCacheLimitBytes)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(LunaObsidian)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        StarfieldOverlay(dotCount = 34, maxAlpha = 0.44f, seed = 641, speedMultiplier = 0.85f)

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("storage_settings_list"),
            contentPadding = PaddingValues(
                bottom = bottomContentPadding,
            ),
        ) {
            // Non-sticky back button and large page title
            item(key = "storage_title") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                                .clickable(onClick = onClose)
                                .testTag("storage_back_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronLeft,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = LunaTextPrimary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.settings_storage),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 31.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = LunaTextPrimary,
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .padding(top = 6.dp, bottom = 14.dp),
                    )
                }
            }

            // Summary card with multi-segment progress bar and 2x2 legend
            item(key = "storage_summary_card") {
                StorageSummaryCard(
                    stats = stats,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            // Storage folder section
            item(key = "storage_folder_section") {
                Spacer(Modifier.height(22.dp))
                StorageSectionLabel(text = stringResource(R.string.storage_section_folder))
                Spacer(Modifier.height(10.dp))
                StorageIconValueCard(
                    icon = Icons.Rounded.Folder,
                    title = stringResource(R.string.storage_internal_storage),
                    subtitle = stringResource(
                        R.string.storage_free_format,
                        formatBytes(stats.freeInternalBytes),
                    ),
                    showChevron = false,
                    onClick = null,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Spacer(Modifier.height(10.dp))
                StorageToggleCard(
                    title = stringResource(R.string.storage_smart_trimmer),
                    description = stringResource(R.string.storage_smart_trimmer_desc),
                    checked = storageSettings.smartTrimmerEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateSettings(storageSettings.copy(smartTrimmerEnabled = enabled))
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "storage_smart_trimmer_switch",
                )
            }

            // Downloaded songs section
            item(key = "storage_downloads_section") {
                Spacer(Modifier.height(22.dp))
                StorageSectionLabel(text = stringResource(R.string.storage_downloaded_songs))
                Spacer(Modifier.height(10.dp))
                StorageClearButton(
                    label = stringResource(
                        R.string.storage_clear_all_downloads,
                        formatBytes(stats.downloadedBytes),
                    ),
                    onClick = { showClearDownloadsConfirm = true },
                    enabled = downloads.isNotEmpty() || stats.downloadedBytes > 0L,
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "storage_clear_downloads_button",
                )
            }

            // Song Cache section
            item(key = "storage_song_cache_section") {
                Spacer(Modifier.height(22.dp))
                StorageSectionLabel(text = stringResource(R.string.storage_song_cache))
                Spacer(Modifier.height(10.dp))
                StorageIconValueCard(
                    icon = Icons.Rounded.MusicNote,
                    title = stringResource(R.string.storage_max_song_cache_size),
                    subtitle = "${formatBytes(stats.songCacheBytes)} / ${formatMbLabel(storageSettings.maxSongCacheMb)}",
                    pillText = formatMbLabel(storageSettings.maxSongCacheMb),
                    showChevron = true,
                    onClick = { showSongLimitPicker = true },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "storage_song_cache_limit_card",
                )
                Spacer(Modifier.height(10.dp))
                StorageUsageBarCard(
                    percent = songPercent,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Spacer(Modifier.height(10.dp))
                StorageIconValueCard(
                    icon = Icons.Rounded.MusicNote,
                    title = stringResource(R.string.storage_song_cache_quality),
                    subtitle = storageSettings.songCacheQuality,
                    pillText = storageSettings.songCacheQuality,
                    showChevron = true,
                    onClick = { showSongQualityPicker = true },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "storage_song_cache_quality_card",
                )
                Spacer(Modifier.height(12.dp))
                StorageClearButton(
                    label = stringResource(R.string.storage_clear_song_cache),
                    onClick = { showClearSongCacheConfirm = true },
                    enabled = stats.songCacheBytes > 0L || downloads.isNotEmpty(),
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "storage_clear_song_cache_button",
                )
            }

            // Image Cache section
            item(key = "storage_image_cache_section") {
                Spacer(Modifier.height(22.dp))
                StorageSectionLabel(text = stringResource(R.string.storage_image_cache))
                Spacer(Modifier.height(10.dp))
                StorageIconValueCard(
                    icon = Icons.Rounded.Image,
                    title = stringResource(R.string.storage_max_image_cache_size),
                    subtitle = "${formatBytes(stats.imageCacheBytes)} / ${formatMbLabel(storageSettings.maxImageCacheMb)}",
                    pillText = formatMbLabel(storageSettings.maxImageCacheMb),
                    showChevron = true,
                    onClick = { showImageLimitPicker = true },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "storage_image_cache_limit_card",
                )
                Spacer(Modifier.height(10.dp))
                StorageUsageBarCard(
                    percent = imagePercent,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Spacer(Modifier.height(12.dp))
                StorageClearButton(
                    label = stringResource(R.string.storage_clear_image_cache),
                    onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                runCatching { context.imageLoader.memoryCache?.clear() }
                                runCatching { context.imageLoader.diskCache?.clear() }
                                clearDirectoryContents(imageCacheDir)
                            }
                            refreshTick++
                            Toast.makeText(
                                context,
                                context.getString(R.string.storage_cleared_image_cache_toast),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "storage_clear_image_cache_button",
                )
            }

            // Canvas Cache section (animated artwork cache ready for future Canvas feature)
            item(key = "storage_canvas_cache_section") {
                Spacer(Modifier.height(22.dp))
                StorageSectionLabel(text = stringResource(R.string.storage_canvas_cache))
                Spacer(Modifier.height(10.dp))
                StorageIconValueCard(
                    icon = Icons.Rounded.Loop,
                    title = stringResource(R.string.storage_max_canvas_cache_size),
                    subtitle = "${formatBytes(stats.canvasCacheBytes)} / ${formatMbLabel(storageSettings.maxCanvasCacheMb)}",
                    pillText = formatMbLabel(storageSettings.maxCanvasCacheMb),
                    showChevron = true,
                    onClick = { showCanvasLimitPicker = true },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "storage_canvas_cache_limit_card",
                )
                Spacer(Modifier.height(10.dp))
                StorageUsageBarCard(
                    percent = canvasPercent,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Spacer(Modifier.height(12.dp))
                StorageClearButton(
                    label = stringResource(R.string.storage_clear_canvas_cache),
                    onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                clearDirectoryContents(canvasCacheDir)
                                clearDirectoryContents(offlineCanvasDir)
                            }
                            refreshTick++
                            Toast.makeText(
                                context,
                                context.getString(R.string.storage_cleared_canvas_cache_toast),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    enabled = stats.canvasCacheBytes > 0L,
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "storage_clear_canvas_cache_button",
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showClearDownloadsConfirm) {
        AlertDialog(
            onDismissRequest = { showClearDownloadsConfirm = false },
            containerColor = LunaSurface,
            title = {
                Text(
                    text = stringResource(R.string.storage_clear_downloads_title),
                    color = LunaTextPrimary,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.storage_clear_downloads_message),
                    color = LunaTextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDownloadsConfirm = false
                        onClearAllDownloads()
                        refreshTick++
                        Toast.makeText(
                            context,
                            context.getString(R.string.storage_cleared_downloads_toast),
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StorageClearBorder,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier.testTag("storage_clear_downloads_confirm"),
                ) {
                    Text(stringResource(R.string.storage_clear_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDownloadsConfirm = false }) {
                    Text(stringResource(R.string.cancel), color = LunaTextSecondary)
                }
            },
        )
    }

    if (showClearSongCacheConfirm) {
        AlertDialog(
            onDismissRequest = { showClearSongCacheConfirm = false },
            containerColor = LunaSurface,
            title = {
                Text(
                    text = stringResource(R.string.storage_clear_song_cache_title),
                    color = LunaTextPrimary,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.storage_clear_song_cache_message),
                    color = LunaTextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearSongCacheConfirm = false
                        scope.launch {
                            withContext(Dispatchers.IO) { clearDirectoryContents(songCacheDir) }
                            onClearSongCache()
                            refreshTick++
                            Toast.makeText(
                                context,
                                context.getString(R.string.storage_cleared_song_cache_toast),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StorageClearBorder,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier.testTag("storage_clear_song_cache_confirm"),
                ) {
                    Text(stringResource(R.string.storage_clear_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearSongCacheConfirm = false }) {
                    Text(stringResource(R.string.cancel), color = LunaTextSecondary)
                }
            },
        )
    }

    if (showSongLimitPicker) {
        StorageOptionPickerDialog(
            title = stringResource(R.string.storage_max_song_cache_size),
            options = SONG_CACHE_LIMIT_OPTIONS_MB.map { it to formatMbLabel(it) },
            selectedValue = storageSettings.maxSongCacheMb,
            onSelect = { mb ->
                onUpdateSettings(storageSettings.copy(maxSongCacheMb = mb))
                showSongLimitPicker = false
            },
            onDismiss = { showSongLimitPicker = false },
        )
    }

    if (showSongQualityPicker) {
        StorageOptionPickerDialog(
            title = stringResource(R.string.storage_song_cache_quality),
            options = SONG_CACHE_QUALITY_OPTIONS.map { it to it },
            selectedValue = storageSettings.songCacheQuality,
            onSelect = { quality ->
                onUpdateSettings(storageSettings.copy(songCacheQuality = quality))
                showSongQualityPicker = false
            },
            onDismiss = { showSongQualityPicker = false },
        )
    }

    if (showImageLimitPicker) {
        StorageOptionPickerDialog(
            title = stringResource(R.string.storage_max_image_cache_size),
            options = IMAGE_CACHE_LIMIT_OPTIONS_MB.map { it to formatMbLabel(it) },
            selectedValue = storageSettings.maxImageCacheMb,
            onSelect = { mb ->
                onUpdateSettings(storageSettings.copy(maxImageCacheMb = mb))
                showImageLimitPicker = false
            },
            onDismiss = { showImageLimitPicker = false },
        )
    }

    if (showCanvasLimitPicker) {
        StorageOptionPickerDialog(
            title = stringResource(R.string.storage_max_canvas_cache_size),
            options = CANVAS_CACHE_LIMIT_OPTIONS_MB.map { it to formatMbLabel(it) },
            selectedValue = storageSettings.maxCanvasCacheMb,
            onSelect = { mb ->
                onUpdateSettings(storageSettings.copy(maxCanvasCacheMb = mb))
                showCanvasLimitPicker = false
            },
            onDismiss = { showCanvasLimitPicker = false },
        )
    }
}

@Composable
private fun StorageSummaryCard(
    stats: StorageUsageStats,
    modifier: Modifier = Modifier,
) {
    val total = stats.totalBytes.coerceAtLeast(1L).toFloat()
    val songFrac = if (stats.totalBytes > 0L) (stats.songCacheBytes / total).coerceIn(0f, 1f) else 0f
    val imageFrac = if (stats.totalBytes > 0L) (stats.imageCacheBytes / total).coerceIn(0f, 1f) else 0f
    val canvasFrac = if (stats.totalBytes > 0L) (stats.canvasCacheBytes / total).coerceIn(0f, 1f) else 0f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(LunaSurface.copy(alpha = 0.88f))
            .border(1.dp, LunaOutline.copy(alpha = 0.36f), RoundedCornerShape(22.dp))
            .padding(18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.settings_storage),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = LunaTextPrimary,
            )
            Text(
                text = formatBytes(stats.totalBytes),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                color = LunaTextSecondary,
            )
        }

        Spacer(Modifier.height(14.dp))

        // Multi-segment horizontal storage bar (no double counting: offline tracks + artwork/artist images + canvas)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White.copy(alpha = 0.10f)),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (songFrac > 0.005f) {
                Box(
                    modifier = Modifier
                        .weight(songFrac)
                        .fillMaxHeight()
                        .background(StorageSegmentSongCache),
                )
            }
            if (imageFrac > 0.005f) {
                Box(
                    modifier = Modifier
                        .weight(imageFrac)
                        .fillMaxHeight()
                        .background(StorageSegmentImageCache),
                )
            }
            if (canvasFrac > 0.005f) {
                Box(
                    modifier = Modifier
                        .weight(canvasFrac)
                        .fillMaxHeight()
                        .background(StorageSegmentCanvasCache),
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // 2x2 Legend
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StorageLegendDot(
                    color = StorageSegmentDownloads,
                    text = "${stringResource(R.string.storage_downloaded_songs)}: ${formatBytes(stats.downloadedBytes)}",
                    modifier = Modifier.weight(1f),
                )
                StorageLegendDot(
                    color = StorageSegmentSongCache,
                    text = "${stringResource(R.string.storage_song_cache)}: ${formatBytes(stats.songCacheBytes)}",
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StorageLegendDot(
                    color = StorageSegmentImageCache,
                    text = "${stringResource(R.string.storage_image_cache)}: ${formatBytes(stats.imageCacheBytes)}",
                    modifier = Modifier.weight(1f),
                )
                StorageLegendDot(
                    color = StorageSegmentCanvasCache,
                    text = "${stringResource(R.string.storage_canvas_cache)}: ${formatBytes(stats.canvasCacheBytes)}",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun StorageLegendDot(
    color: Color,
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
            color = LunaTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StorageSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall.copy(
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        ),
        color = LunaTextPrimary.copy(alpha = 0.90f),
        modifier = Modifier.padding(horizontal = 20.dp),
    )
}

@Composable
private fun StorageIconValueCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    pillText: String? = null,
    showChevron: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    testTag: String? = null,
) {
    val clickableMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    val tagMod = if (testTag != null) Modifier.testTag(testTag) else Modifier
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(LunaSurface.copy(alpha = 0.88f))
            .border(1.dp, LunaOutline.copy(alpha = 0.34f), RoundedCornerShape(20.dp))
            .then(clickableMod)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .then(tagMod),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color(0xFF14151A),
                modifier = Modifier.size(24.dp),
            )
        }

        Spacer(Modifier.width(14.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = LunaTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = LunaTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (pillText != null) {
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = LunaSurfaceElevated,
                    modifier = Modifier.border(
                        0.75.dp,
                        Color.White.copy(alpha = 0.08f),
                        RoundedCornerShape(16.dp),
                    ),
                ) {
                    Text(
                        text = pillText,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = LunaTextPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
        }

        if (showChevron) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = LunaTextSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun StorageToggleCard(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(LunaSurface.copy(alpha = 0.88f))
            .border(1.dp, LunaOutline.copy(alpha = 0.34f), RoundedCornerShape(20.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 18.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = LunaTextPrimary,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                color = LunaTextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFF454952),
                uncheckedThumbColor = LunaTextSecondary,
                uncheckedTrackColor = LunaSurfaceElevated,
                checkedBorderColor = Color.White.copy(alpha = 0.25f),
                uncheckedBorderColor = LunaOutline,
            ),
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun StorageUsageBarCard(
    percent: Int,
    modifier: Modifier = Modifier,
) {
    val clamped = percent.coerceIn(0, 100)
    val fillFrac = clamped / 100f
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(LunaSurface.copy(alpha = 0.88f))
            .border(1.dp, LunaOutline.copy(alpha = 0.34f), RoundedCornerShape(20.dp))
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.storage_percent_used, clamped),
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = LunaTextPrimary,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.14f)),
            )
            if (fillFrac > 0.005f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fillFrac.coerceAtLeast(0.03f))
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
    }
}

@Composable
private fun StorageClearButton(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    testTag: String,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(StorageClearBg.copy(alpha = if (enabled) 1f else 0.55f))
            .border(0.75.dp, StorageClearBorder.copy(alpha = if (enabled) 0.85f else 0.45f), RoundedCornerShape(18.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = null,
            tint = StorageClearContent.copy(alpha = if (enabled) 1f else 0.55f),
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = StorageClearContent.copy(alpha = if (enabled) 1f else 0.55f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun <T> StorageOptionPickerDialog(
    title: String,
    options: List<Pair<T, String>>,
    selectedValue: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LunaSurface,
        title = {
            Text(text = title, color = LunaTextPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                options.forEach { (value, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(value) }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = value == selectedValue,
                            onClick = { onSelect(value) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = LunaIceCyan,
                                unselectedColor = LunaTextSecondary,
                            ),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = LunaTextPrimary,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), color = LunaTextSecondary)
            }
        },
    )
}

private fun splitDownloadsDirBytes(dir: File): Triple<Long, Long, Long> {
    if (!dir.exists()) return Triple(0L, 0L, 0L)
    var audioBytes = 0L
    var artworkBytes = 0L
    var otherBytes = 0L
    dir.walkTopDown().forEach { file ->
        if (file.isFile) {
            val size = file.length().coerceAtLeast(0L)
            val name = file.name.lowercase(Locale.US)
            val ext = file.extension.lowercase(Locale.US)
            when {
                ext == "jpg" || ext == "jpeg" || ext == "png" || ext == "webp" -> artworkBytes += size
                ext == "m4a" || ext == "mp4" || ext == "webm" || ext == "ogg" || ext == "opus" || ext == "mp3" ||
                    name.endsWith(".download.tmp") -> audioBytes += size
                else -> otherBytes += size
            }
        }
    }
    return Triple(audioBytes, artworkBytes, otherBytes)
}

private fun directorySizeBytes(dir: File): Long {
    if (!dir.exists()) return 0L
    var total = 0L
    dir.walkTopDown().forEach { file ->
        if (file.isFile) {
            total += file.length().coerceAtLeast(0L)
        }
    }
    return total
}

private fun clearDirectoryContents(dir: File) {
    if (!dir.exists()) return
    dir.listFiles()?.forEach { child ->
        runCatching { child.deleteRecursively() }
    }
}

private fun computeUsagePercent(usedBytes: Long, maxBytes: Long): Int {
    if (usedBytes <= 0L || maxBytes <= 0L) return 0
    return ((usedBytes.toDouble() / maxBytes.toDouble()) * 100.0).toInt().coerceIn(0, 100)
}

private fun formatMbLabel(mb: Int): String =
    if (mb >= 1024 && mb % 1024 == 0) "${mb / 1024} GB" else "$mb MB"

private fun formatBytes(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L).toDouble()
    return when {
        safe >= 1024.0 * 1024.0 * 1024.0 -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
        safe >= 1024.0 * 1024.0 -> {
            val mb = safe / (1024.0 * 1024.0)
            if (mb == mb.toLong().toDouble()) "${mb.toLong()} MB" else String.format(Locale.US, "%.1f MB", mb)
        }
        safe >= 1024.0 -> String.format(Locale.US, "%.0f KB", safe / 1024.0)
        else -> "${bytes.coerceAtLeast(0L)} B"
    }
}
