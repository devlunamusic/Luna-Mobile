package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ArtistProfileInfo
import com.example.data.model.DownloadState
import com.example.data.model.LyricsProvider
import com.example.data.model.Track
import com.example.playback.PlaybackUiState
import com.example.ui.components.formatDuration
import com.example.ui.theme.LunaIceCyan
import com.example.ui.theme.LunaLikeActive
import com.example.ui.theme.LunaOnIceCyan
import com.example.ui.theme.LunaOutline
import com.example.ui.theme.LunaSurface
import com.example.ui.theme.LunaSurfaceElevated
import com.example.ui.theme.LunaTextPrimary
import com.example.ui.theme.LunaTextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerMoreBottomSheet(
    track: Track,
    artistCandidates: List<ArtistProfileInfo> = emptyList(),
    playbackState: PlaybackUiState,
    downloadState: DownloadState,
    isLiked: Boolean,
    selectedLyricsProvider: LyricsProvider,
    onDismiss: () -> Unit,
    onOpenCustomization: () -> Unit,
    onSelectLyricsProvider: (LyricsProvider) -> Unit,
    onCycleSleepTimer: () -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleLike: (Track) -> Unit,
    onDownloadOrRemove: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onStartRadio: (Track) -> Unit,
    onViewArtist: (Track) -> Unit,
    onSelectArtist: (ArtistProfileInfo) -> Unit = {},
    onMarkAsAi: (Track) -> Unit = {},
    onViewAlbum: (Track) -> Unit,
    onSkipNext: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    var showTrackDetailsDialog by remember { mutableStateOf(false) }
    var showLyricsProviderDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LunaSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .width(44.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.35f)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 6.dp)
                .windowInsetsPadding(WindowInsets.navigationBars),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Row 1: Sleep Timer & Equalizer
            val sleepText = playbackState.sleepTimerMinutesLeft?.let { "${it}m" } ?: "Disabled"
            val sleepActive = playbackState.sleepTimerMinutesLeft != null
            val speedValue = playbackState.playbackSpeed
            val speedText = if (speedValue % 1f == 0f) "${speedValue.toInt()}x" else "${speedValue}x"
            val speedActive = speedValue != 1.0f

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TopMenuGridCard(
                    icon = Icons.Rounded.NightsStay,
                    title = "Sleep Timer",
                    valueText = sleepText,
                    valueHighlighted = sleepActive,
                    onClick = onCycleSleepTimer,
                    modifier = Modifier.weight(1f),
                    tag = "player_menu_sleep_timer",
                )
                TopMenuGridCard(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Equalizer",
                    onClick = { launchSystemEqualizer(context) },
                    modifier = Modifier.weight(1f),
                    tag = "player_menu_equalizer",
                )
            }

            // Row 2: Playback Speed & Interface & Visuals
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TopMenuGridCard(
                    icon = Icons.Rounded.Speed,
                    title = "Playback Speed",
                    valueText = speedText,
                    valueHighlighted = speedActive,
                    onClick = onCycleSpeed,
                    modifier = Modifier.weight(1f),
                    tag = "player_menu_speed",
                )
                TopMenuGridCard(
                    icon = Icons.Rounded.Palette,
                    title = "Interface & Visuals",
                    onClick = onOpenCustomization,
                    modifier = Modifier.weight(1f),
                    tag = "player_menu_visuals",
                )
            }

            // Row 3: 4 Action Buttons (Share, Dislike, Download, Pin Track)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ActionButton(
                    icon = Icons.Rounded.Share,
                    label = "Share",
                    onClick = { shareTrack(context, track) },
                    modifier = Modifier.weight(1f),
                    tag = "player_menu_share",
                )
                ActionButton(
                    icon = if (isLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                    label = if (isLiked) "Liked" else "Like",
                    tint = if (isLiked) LunaLikeActive else LunaTextPrimary,
                    onClick = { onToggleLike(track) },
                    modifier = Modifier.weight(1f),
                    tag = "player_menu_like",
                )
                val isSavedOrSaving = downloadState == DownloadState.DOWNLOADED ||
                    downloadState == DownloadState.DOWNLOADING
                ActionButton(
                    icon = if (downloadState == DownloadState.DOWNLOADED) Icons.Rounded.Check else Icons.Rounded.Download,
                    label = when (downloadState) {
                        DownloadState.DOWNLOADED -> "Saved"
                        DownloadState.DOWNLOADING -> "Saving…"
                        else -> "Download"
                    },
                    tint = if (downloadState == DownloadState.DOWNLOADED) LunaIceCyan else LunaTextPrimary,
                    onClick = {
                        if (!isSavedOrSaving) {
                            onDownloadOrRemove(track)
                        }
                    },
                    modifier = Modifier.weight(1f),
                    tag = "player_menu_download",
                )
                ActionButton(
                    icon = if (isLiked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    label = "Pin Track",
                    tint = if (isLiked) LunaIceCyan else LunaTextPrimary,
                    onClick = { onToggleLike(track) },
                    modifier = Modifier.weight(1f),
                    tag = "player_menu_pin",
                )
            }

            // List Strip Items
            // 1. Start Radio
            MenuListStrip(
                icon = Icons.Rounded.Podcasts,
                title = "Start Radio",
                onClick = {
                    onStartRadio(track)
                    onDismiss()
                },
                tag = "player_menu_start_radio",
            )

            // 2. Add to Playlist
            MenuListStrip(
                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                title = "Add to Playlist",
                showChevron = true,
                onClick = {
                    onDismiss()
                    onAddToPlaylist(track)
                },
                tag = "player_menu_add_playlist",
            )

            // 3. View artist (separated directly when a track has multiple artists)
            if (artistCandidates.size > 1) {
                artistCandidates.forEachIndexed { index, artist ->
                    MenuListStrip(
                        icon = Icons.Rounded.PersonOutline,
                        title = "View artist",
                        subtitle = artist.name,
                        showChevron = true,
                        onClick = {
                            onDismiss()
                            onSelectArtist(artist)
                        },
                        tag = "player_menu_view_artist_$index",
                    )
                }
            } else {
                MenuListStrip(
                    icon = Icons.Rounded.PersonOutline,
                    title = "View artist",
                    subtitle = artistCandidates.firstOrNull()?.name ?: track.artist,
                    showChevron = true,
                    onClick = {
                        onDismiss()
                        val single = artistCandidates.firstOrNull()
                        if (single != null) onSelectArtist(single) else onViewArtist(track)
                    },
                    tag = "player_menu_view_artist",
                )
            }

            // 4. Mark as AI (blacklists track from playback; managed in Content settings)
            MenuListStrip(
                icon = Icons.Rounded.Block,
                title = "Mark as AI",
                subtitle = "Blacklist song from playing again",
                onClick = {
                    onDismiss()
                    onMarkAsAi(track)
                },
                tag = "player_menu_mark_as_ai",
            )

            // 5. Track Details
            MenuListStrip(
                icon = Icons.Rounded.Info,
                title = "Track Details",
                showChevron = true,
                onClick = { showTrackDetailsDialog = true },
                tag = "player_menu_track_details",
            )

            // 6. Lyrics Provider (replaces "Mark artist as AI", per user instruction!)
            MenuListStrip(
                icon = Icons.Rounded.ChatBubbleOutline,
                title = "Lyrics Provider",
                subtitle = selectedLyricsProvider.label,
                showChevron = true,
                onClick = { showLyricsProviderDialog = true },
                tag = "player_menu_lyrics_provider",
            )

            // 7. Cast
            MenuListStrip(
                icon = Icons.Rounded.Cast,
                title = "Cast",
                showChevron = true,
                onClick = { launchCastChooser(context) },
                tag = "player_menu_cast",
            )

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showTrackDetailsDialog) {
        TrackDetailsDialog(
            track = track,
            onDismiss = { showTrackDetailsDialog = false },
        )
    }

    if (showLyricsProviderDialog) {
        LyricsProviderSelectorDialog(
            currentProvider = selectedLyricsProvider,
            onSelect = { provider ->
                onSelectLyricsProvider(provider)
                showLyricsProviderDialog = false
            },
            onDismiss = { showLyricsProviderDialog = false },
        )
    }
}

@Composable
private fun TopMenuGridCard(
    icon: ImageVector,
    title: String,
    valueText: String? = null,
    valueHighlighted: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String,
) {
    Box(
        modifier = modifier
            .height(84.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(LunaSurfaceElevated)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag(tag),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = LunaTextPrimary,
            modifier = Modifier
                .size(26.dp)
                .align(Alignment.TopStart),
        )
        if (!valueText.isNullOrBlank()) {
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = if (valueHighlighted) LunaIceCyan else LunaTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = LunaTextPrimary,
            modifier = Modifier.align(Alignment.BottomStart),
        )
    }
}

@Composable
private fun ActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LunaTextPrimary,
    tag: String,
) {
    Column(
        modifier = modifier
            .height(76.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(LunaSurfaceElevated)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = LunaTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MenuListStrip(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    showChevron: Boolean = false,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(LunaSurfaceElevated)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = if (subtitle.isNullOrBlank()) 14.dp else 12.dp)
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = LunaTextPrimary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = LunaTextPrimary,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = LunaTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (showChevron) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = LunaTextSecondary.copy(alpha = 0.7f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun TrackDetailsDialog(
    track: Track,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LunaSurface,
        title = {
            Text(
                text = "Track Details",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = LunaTextPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailRow(label = "Title", value = track.title)
                DetailRow(label = "Artist", value = track.artist)
                if (!track.album.isNullOrBlank()) {
                    DetailRow(label = "Album", value = track.album)
                }
                DetailRow(label = "Duration", value = formatDuration(track.durationMs))
                if (track.sourceLabel.isNotBlank() && track.sourceLabel != "Audio" && track.sourceLabel != "Video") {
                    DetailRow(label = "Source", value = track.sourceLabel)
                }
                DetailRow(label = "Track ID", value = track.id)
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = LunaIceCyan, contentColor = LunaOnIceCyan),
            ) {
                Text("Close")
            }
        },
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = LunaTextSecondary)
        Text(text = value, style = MaterialTheme.typography.bodyMedium, color = LunaTextPrimary)
    }
}

@Composable
private fun LyricsProviderSelectorDialog(
    currentProvider: LyricsProvider,
    onSelect: (LyricsProvider) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LunaSurface,
        title = {
            Text(
                text = "Lyrics Provider",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = LunaTextPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LyricsProvider.entries.forEach { provider ->
                    val isSelected = provider == currentProvider
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) LunaIceCyan.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable { onSelect(provider) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = provider.label,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            ),
                            color = if (isSelected) LunaIceCyan else LunaTextPrimary,
                        )
                        if (isSelected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = LunaIceCyan)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = LunaTextSecondary)
            }
        },
    )
}

private fun launchSystemEqualizer(context: Context) {
    val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
        putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
    }
    if (intent.resolveActivity(context.packageManager) != null) {
        context.startActivity(intent)
    } else {
        Toast.makeText(context, "No system equalizer app found on this device", Toast.LENGTH_SHORT).show()
    }
}

private fun shareTrack(context: Context, track: Track) {
    val sendIntent = Intent().apply {
        action = Intent.ACTION_SEND
        putExtra(
            Intent.EXTRA_TEXT,
            "Listening to \"${track.title}\" by ${track.artist} on Luna Music: https://music.youtube.com/watch?v=${track.id}",
        )
        type = "text/plain"
    }
    context.startActivity(Intent.createChooser(sendIntent, "Share Track"))
}

private fun launchCastChooser(context: Context) {
    val intent = Intent(android.provider.Settings.ACTION_CAST_SETTINGS)
    if (intent.resolveActivity(context.packageManager) != null) {
        context.startActivity(intent)
    } else {
        Toast.makeText(context, "Cast / Media Output", Toast.LENGTH_SHORT).show()
    }
}
