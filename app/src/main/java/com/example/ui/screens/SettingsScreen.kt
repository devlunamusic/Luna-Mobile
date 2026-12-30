package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.HistoryEntryEntity
import com.example.data.model.LyricsProvider
import com.example.data.model.UpdateCheckState
import com.example.playback.PlaybackUiState
import com.example.ui.components.ArtworkPalette
import com.example.ui.components.StarfieldOverlay
import com.example.ui.theme.LunaObsidian
import com.example.ui.theme.LunaSurface
import com.example.ui.theme.LunaTextPrimary
import com.example.ui.theme.LunaTextSecondary

enum class SettingsModalDestination {
    ACCOUNT,
    APPEARANCE,
    LYRICS,
    STATS,
    PLAYER_AUDIO,
    CONTENT,
    STORAGE,
    BEHAVIOR,
    INTERNET,
    UPDATES,
    ABOUT,
}

private val WarmCreamTile = Color(0xFFFFFFFF)
private val WarmPeachTile = Color(0xFFE5E5EA)
private val CoolIceTile = Color(0xFFD1D1D6)
private val WarmGoldActive = Color(0xFFFFFFFF)
private val TileIconDark = Color(0xFF000000)

@Composable
fun SettingsScreen(
    displayName: String?,
    palette: ArtworkPalette,
    playbackState: PlaybackUiState,
    selectedLyricsProvider: LyricsProvider,
    history: List<HistoryEntryEntity>,
    downloads: List<DownloadedTrackEntity>,
    recentSearchCount: Int,
    isOffline: Boolean,
    updateCheckState: UpdateCheckState,
    bottomContentPadding: Dp,
    onClose: () -> Unit,
    onOpenDestination: (SettingsModalDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    val listState = rememberLazyListState()
    var isGridMode by rememberSaveable { mutableStateOf(true) }

    val speedLabel = if (playbackState.playbackSpeed == 1.0f) "1x" else "${playbackState.playbackSpeed}x"
    val sleepLabel = playbackState.sleepTimerMinutesLeft?.let { "${it}m" } ?: "Off"
    val totalMb = remember(downloads) { downloads.sumOf { it.fileSizeBytes } / (1024f * 1024f) }
    val storageSubtitle = remember(downloads.size, totalMb) {
        String.format(java.util.Locale.US, "%d M4A tracks • %.1f MB", downloads.size, totalMb)
    }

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
        StarfieldOverlay(dotCount = 36, maxAlpha = 0.52f, seed = 909, speedMultiplier = 0.9f)

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("settings_scroll_list"),
            contentPadding = PaddingValues(
                bottom = bottomContentPadding,
            ),
        ) {
            // Top bar (back + List/Grid pill) and large Doto "Settings" title that scroll naturally
            item(key = "settings_big_title") {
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                                .clickable(onClick = onClose)
                                .testTag("settings_back_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronLeft,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = LunaTextPrimary,
                                modifier = Modifier.size(24.dp),
                            )
                        }

                        // [List | Grid] toggle pill
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(24.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(24.dp))
                                .padding(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            ViewModeSegment(
                                icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
                                contentDescription = stringResource(R.string.cd_view_list),
                                selected = !isGridMode,
                                onClick = { isGridMode = false },
                                testTag = "settings_view_list_button",
                            )
                            ViewModeSegment(
                                icon = Icons.Rounded.GridView,
                                contentDescription = stringResource(R.string.cd_view_grid),
                                selected = isGridMode,
                                onClick = { isGridMode = true },
                                testTag = "settings_view_grid_button",
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 31.sp),
                        color = LunaTextPrimary,
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .padding(top = 6.dp, bottom = 16.dp),
                    )
                }
            }

            // Hero Account Card (Display Name)
            item(key = "settings_account_card") {
                SettingsAccountHeroCard(
                    displayName = displayName,
                    palette = palette,
                    onClick = { onOpenDestination(SettingsModalDestination.ACCOUNT) },
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 18.dp),
                )
            }

            // INTERFACE & APPEARANCE
            item(key = "sec_interface") {
                SettingsSectionHeader(stringResource(R.string.settings_section_appearance))
            }
            item(key = "card_appearance") {
                SettingsWideCard(
                    icon = Icons.Rounded.Palette,
                    iconBg = WarmCreamTile,
                    title = stringResource(R.string.settings_appearance),
                    subtitle = stringResource(R.string.settings_appearance_sub),
                    onClick = { onOpenDestination(SettingsModalDestination.APPEARANCE) },
                    testTag = "settings_card_appearance",
                )
            }
            if (isGridMode) {
                item(key = "row_lyrics_stats") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SettingsCompactCard(
                            icon = Icons.Rounded.FormatQuote,
                            iconBg = WarmPeachTile,
                            title = stringResource(R.string.settings_lyrics),
                            subtitle = "Provider: ${selectedLyricsProvider.label}",
                            onClick = { onOpenDestination(SettingsModalDestination.LYRICS) },
                            testTag = "settings_card_lyrics",
                            modifier = Modifier.weight(1f),
                        )
                        SettingsCompactCard(
                            icon = Icons.Rounded.BarChart,
                            iconBg = CoolIceTile,
                            title = stringResource(R.string.settings_stats),
                            subtitle = "${history.size} played tracks",
                            onClick = { onOpenDestination(SettingsModalDestination.STATS) },
                            testTag = "settings_card_stats",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                item(key = "list_lyrics") {
                    SettingsWideCard(
                        icon = Icons.Rounded.FormatQuote,
                        iconBg = WarmPeachTile,
                        title = stringResource(R.string.settings_lyrics),
                        subtitle = "Provider: ${selectedLyricsProvider.label}, karaoke & timing",
                        onClick = { onOpenDestination(SettingsModalDestination.LYRICS) },
                        testTag = "settings_card_lyrics",
                    )
                }
                item(key = "list_stats") {
                    SettingsWideCard(
                        icon = Icons.Rounded.BarChart,
                        iconBg = CoolIceTile,
                        title = stringResource(R.string.settings_stats),
                        subtitle = "Your top songs, artists, and ${history.size} tracks",
                        onClick = { onOpenDestination(SettingsModalDestination.STATS) },
                        testTag = "settings_card_stats",
                    )
                }
            }

            // PLAYER & CONTENT
            item(key = "sec_player") {
                Spacer(Modifier.height(10.dp))
                SettingsSectionHeader(stringResource(R.string.settings_section_player))
            }
            if (isGridMode) {
                item(key = "row_player_content") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SettingsCompactCard(
                            icon = Icons.Rounded.PlayArrow,
                            iconBg = WarmCreamTile,
                            title = stringResource(R.string.settings_player_audio),
                            subtitle = "Speed $speedLabel, sleep ($sleepLabel)",
                            onClick = { onOpenDestination(SettingsModalDestination.PLAYER_AUDIO) },
                            testTag = "settings_card_player_audio",
                            modifier = Modifier.weight(1f),
                        )
                        SettingsCompactCard(
                            icon = Icons.Rounded.Tune,
                            iconBg = WarmPeachTile,
                            title = stringResource(R.string.settings_content),
                            subtitle = stringResource(R.string.settings_content_sub),
                            onClick = { onOpenDestination(SettingsModalDestination.CONTENT) },
                            testTag = "settings_card_content",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                item(key = "card_player_audio") {
                    SettingsWideCard(
                        icon = Icons.Rounded.PlayArrow,
                        iconBg = WarmCreamTile,
                        title = stringResource(R.string.settings_player_audio),
                        subtitle = "Speed $speedLabel, sleep timer ($sleepLabel), shuffle & repeat",
                        onClick = { onOpenDestination(SettingsModalDestination.PLAYER_AUDIO) },
                        testTag = "settings_card_player_audio",
                    )
                }
                item(key = "card_content") {
                    SettingsWideCard(
                        icon = Icons.Rounded.Tune,
                        iconBg = WarmPeachTile,
                        title = stringResource(R.string.settings_content),
                        subtitle = stringResource(R.string.settings_content_sub),
                        onClick = { onOpenDestination(SettingsModalDestination.CONTENT) },
                        testTag = "settings_card_content",
                    )
                }
            }
            if (isGridMode) {
                item(key = "row_storage_behavior") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SettingsCompactCard(
                            icon = Icons.Rounded.Storage,
                            iconBg = CoolIceTile,
                            title = stringResource(R.string.settings_storage),
                            subtitle = storageSubtitle,
                            onClick = { onOpenDestination(SettingsModalDestination.STORAGE) },
                            testTag = "settings_card_storage",
                            modifier = Modifier.weight(1f),
                        )
                        SettingsCompactCard(
                            icon = Icons.Rounded.TouchApp,
                            iconBg = WarmCreamTile,
                            title = stringResource(R.string.settings_behavior),
                            subtitle = "History & search privacy",
                            onClick = { onOpenDestination(SettingsModalDestination.BEHAVIOR) },
                            testTag = "settings_card_behavior",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                item(key = "list_storage") {
                    SettingsWideCard(
                        icon = Icons.Rounded.Storage,
                        iconBg = CoolIceTile,
                        title = stringResource(R.string.settings_storage),
                        subtitle = storageSubtitle,
                        onClick = { onOpenDestination(SettingsModalDestination.STORAGE) },
                        testTag = "settings_card_storage",
                    )
                }
                item(key = "list_behavior") {
                    SettingsWideCard(
                        icon = Icons.Rounded.TouchApp,
                        iconBg = WarmCreamTile,
                        title = stringResource(R.string.settings_behavior),
                        subtitle = "History (${history.size}), recent searches ($recentSearchCount) & privacy",
                        onClick = { onOpenDestination(SettingsModalDestination.BEHAVIOR) },
                        testTag = "settings_card_behavior",
                    )
                }
            }

            // NETWORK & SERVICES
            item(key = "sec_network") {
                Spacer(Modifier.height(10.dp))
                SettingsSectionHeader(stringResource(R.string.settings_section_network))
            }
            item(key = "card_internet") {
                SettingsWideCard(
                    icon = Icons.Rounded.Public,
                    iconBg = CoolIceTile,
                    title = stringResource(R.string.settings_internet),
                    subtitle = if (isOffline) {
                        "Offline • Configure Piped mirror & YouTube cookie"
                    } else {
                        "Connected • Piped mirror, cookie & playback behavior"
                    },
                    onClick = { onOpenDestination(SettingsModalDestination.INTERNET) },
                    testTag = "settings_card_internet",
                )
            }

            // ABOUT & SYSTEM
            item(key = "sec_about") {
                Spacer(Modifier.height(10.dp))
                SettingsSectionHeader(stringResource(R.string.settings_section_about))
            }
            val updateSub = when (updateCheckState) {
                is UpdateCheckState.UpdateAvailable -> "v${updateCheckState.release.versionName} available"
                is UpdateCheckState.UpToDate -> "Up to date • release notes"
                else -> "Version, release notes & repo"
            }
            if (isGridMode) {
                item(key = "row_updates_about") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SettingsCompactCard(
                            icon = Icons.Rounded.Refresh,
                            iconBg = WarmCreamTile,
                            title = stringResource(R.string.settings_updates),
                            subtitle = updateSub,
                            badgeText = BuildConfig.VERSION_NAME,
                            onClick = { onOpenDestination(SettingsModalDestination.UPDATES) },
                            testTag = "settings_card_updates",
                            modifier = Modifier.weight(1f),
                        )
                        SettingsCompactCard(
                            icon = Icons.Rounded.Info,
                            iconBg = WarmCreamTile,
                            title = stringResource(R.string.settings_about),
                            subtitle = "v${BuildConfig.VERSION_NAME}",
                            onClick = { onOpenDestination(SettingsModalDestination.ABOUT) },
                            testTag = "settings_card_about",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                item(key = "list_updates") {
                    SettingsWideCard(
                        icon = Icons.Rounded.Refresh,
                        iconBg = WarmCreamTile,
                        title = stringResource(R.string.settings_updates),
                        subtitle = updateSub,
                        badgeText = BuildConfig.VERSION_NAME,
                        onClick = { onOpenDestination(SettingsModalDestination.UPDATES) },
                        testTag = "settings_card_updates",
                    )
                }
                item(key = "list_about") {
                    SettingsWideCard(
                        icon = Icons.Rounded.Info,
                        iconBg = WarmCreamTile,
                        title = stringResource(R.string.settings_about),
                        subtitle = "Luna Music v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        onClick = { onOpenDestination(SettingsModalDestination.ABOUT) },
                        testTag = "settings_card_about",
                    )
                }
            }
        }
    }
}

@Composable
private fun ViewModeSegment(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .width(42.dp)
            .height(34.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) WarmGoldActive else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (selected) TileIconDark else LunaTextSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun SettingsAccountHeroCard(
    displayName: String?,
    palette: ArtworkPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(24.dp)
    val warmTop = Color(0xFF3A3A3C).copy(alpha = 0.72f)
    val warmMid = Color(0xFF1C1C1E).copy(alpha = 0.86f)
    val warmBottom = Color(0xFF0A0A0A).copy(alpha = 0.96f)
    val resolvedName = displayName?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.profile_menu_set_name)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 198.dp)
            .clip(cardShape)
            .background(Brush.verticalGradient(listOf(warmTop, warmMid, warmBottom)))
            .border(1.dp, Color.White.copy(alpha = 0.14f), cardShape)
            .clickable(onClick = onClick)
            .padding(20.dp)
            .testTag("settings_account_hero_card"),
    ) {
        // Subtle 4-point sparkles beside the avatar matching the UI design
        Canvas(
            modifier = Modifier
                .size(120.dp)
                .align(Alignment.TopStart),
        ) {
            fun drawFourPointStar(center: Offset, radius: Float, alpha: Float) {
                val inner = radius * 0.28f
                val path = Path().apply {
                    moveTo(center.x, center.y - radius)
                    lineTo(center.x + inner, center.y - inner)
                    lineTo(center.x + radius, center.y)
                    lineTo(center.x + inner, center.y + inner)
                    lineTo(center.x, center.y + radius)
                    lineTo(center.x - inner, center.y + inner)
                    lineTo(center.x - radius, center.y)
                    lineTo(center.x - inner, center.y - inner)
                    close()
                }
                drawPath(path, Color.White.copy(alpha = alpha))
            }
            drawFourPointStar(Offset(size.width * 0.84f, size.height * 0.22f), 8.dp.toPx(), 0.26f)
            drawFourPointStar(Offset(size.width * 0.92f, size.height * 0.56f), 5.dp.toPx(), 0.20f)
            drawFourPointStar(Offset(size.width * 0.10f, size.height * 0.72f), 6.dp.toPx(), 0.22f)
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.62f))
                    .border(1.5.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PersonOutline,
                    contentDescription = resolvedName,
                    tint = LunaTextPrimary,
                    modifier = Modifier.size(46.dp),
                )
            }

            Spacer(Modifier.height(22.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = resolvedName,
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 23.sp),
                        color = LunaTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = stringResource(R.string.settings_account_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = LunaTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = LunaTextSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 12.sp,
            letterSpacing = 0.8.sp,
        ),
        color = LunaTextSecondary,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    )
}

@Composable
private fun SettingsWideCard(
    icon: ImageVector,
    iconBg: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
    badgeText: String? = null,
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(shape)
            .background(LunaSurface.copy(alpha = 0.88f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
            .clipToBounds()
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier
                .size(86.dp)
                .align(Alignment.BottomEnd)
                .offset(x = 14.dp, y = 18.dp)
                .alpha(0.08f),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 82.dp)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = TileIconDark,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                    color = LunaTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = LunaTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!badgeText.isNullOrBlank()) {
                Spacer(Modifier.width(8.dp))
                VersionPillBadge(badgeText)
            }
        }
    }
}

@Composable
private fun SettingsCompactCard(
    icon: ImageVector,
    iconBg: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .heightIn(min = 136.dp)
            .clip(shape)
            .background(LunaSurface.copy(alpha = 0.88f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
            .clipToBounds()
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier
                .size(84.dp)
                .align(Alignment.BottomEnd)
                .offset(x = 16.dp, y = 18.dp)
                .alpha(0.08f),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(iconBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = TileIconDark,
                        modifier = Modifier.size(22.dp),
                    )
                }
                if (!badgeText.isNullOrBlank()) {
                    VersionPillBadge(badgeText)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
                color = LunaTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                color = LunaTextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun VersionPillBadge(version: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = version,
            style = MaterialTheme.typography.labelMedium,
            color = LunaTextSecondary,
        )
    }
}
