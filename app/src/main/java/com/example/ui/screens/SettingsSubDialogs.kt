package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.HistoryEntryEntity
import com.example.data.model.AppReleaseInfo
import com.example.data.model.DownloadState
import com.example.data.model.LyricsProvider
import com.example.data.model.RepeatMode
import com.example.data.model.Track
import com.example.data.model.UpdateCheckState
import com.example.playback.PlaybackUiState
import com.example.ui.components.TrackListRow
import com.example.ui.theme.LunaIceCyan
import com.example.ui.theme.LunaOnIceCyan
import com.example.ui.theme.LunaOutline
import com.example.ui.theme.LunaSurface
import com.example.ui.theme.LunaSurfaceElevated
import com.example.ui.theme.LunaTextPrimary
import com.example.ui.theme.LunaTextSecondary

@Composable
fun EditAccountDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onSaveName: (String) -> Unit,
) {
    var name by remember(currentName) { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LunaSurface,
        icon = {
            Icon(
                imageVector = Icons.Rounded.PersonOutline,
                contentDescription = null,
                tint = LunaIceCyan,
                modifier = Modifier.size(30.dp),
            )
        },
        title = {
            Text(stringResource(R.string.profile_menu_account), color = LunaTextPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 28) name = it },
                    label = { Text(stringResource(R.string.onboarding_name_label)) },
                    placeholder = { Text(stringResource(R.string.onboarding_name_placeholder)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LunaIceCyan,
                        unfocusedBorderColor = LunaOutline,
                        focusedTextColor = LunaTextPrimary,
                        unfocusedTextColor = LunaTextPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_display_name_input"),
                )
                Text(
                    text = "Displayed as your profile name across Luna Music on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LunaTextSecondary,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) onSaveName(name.trim())
                    onDismiss()
                },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = LunaIceCyan, contentColor = LunaOnIceCyan),
                modifier = Modifier.testTag("account_display_name_save"),
            ) {
                Text(stringResource(R.string.profile_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = LunaTextSecondary)
            }
        },
    )
}

@Composable
fun LyricsSettingsDialog(
    selectedProvider: LyricsProvider,
    hasActiveTrack: Boolean,
    onSelectProvider: (LyricsProvider) -> Unit,
    onOpenLyrics: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LunaSurface,
        icon = {
            Icon(
                imageVector = Icons.Rounded.FormatQuote,
                contentDescription = null,
                tint = LunaIceCyan,
                modifier = Modifier.size(30.dp),
            )
        },
        title = {
            Text(stringResource(R.string.settings_lyrics), color = LunaTextPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Choose lyrics source",
                    style = MaterialTheme.typography.bodySmall,
                    color = LunaTextSecondary,
                )
                LyricsProvider.entries.forEach { provider ->
                    val active = provider == selectedProvider
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) LunaIceCyan.copy(alpha = 0.16f) else LunaSurfaceElevated)
                            .border(
                                1.dp,
                                if (active) LunaIceCyan.copy(alpha = 0.6f) else LunaOutline.copy(alpha = 0.5f),
                                RoundedCornerShape(14.dp),
                            )
                            .clickable {
                                onSelectProvider(provider)
                                onDismiss()
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = provider.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = LunaTextPrimary,
                            )
                            Text(
                                text = when (provider) {
                                    LyricsProvider.BETTER_LYRICS -> "Word-by-word karaoke timing"
                                    LyricsProvider.YOULY_PLUS -> "Rich synced & word-level lyrics"
                                    LyricsProvider.LRCLIB -> "Line-synced community lyrics"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = LunaTextSecondary,
                            )
                        }
                        if (active) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = LunaIceCyan,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (hasActiveTrack) {
                Button(
                    onClick = {
                        onDismiss()
                        onOpenLyrics()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LunaIceCyan, contentColor = LunaOnIceCyan),
                ) {
                    Text("Open Lyrics")
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("Done", color = LunaIceCyan)
                }
            }
        },
        dismissButton = if (hasActiveTrack) {
            {
                TextButton(onClick = onDismiss) {
                    Text("Close", color = LunaTextSecondary)
                }
            }
        } else {
            null
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListeningStatsSheet(
    history: List<HistoryEntryEntity>,
    likedCount: Int,
    playlistCount: Int,
    downloadCount: Int,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val totalPlays = remember(history) { history.sumOf { it.playCount.coerceAtLeast(1) } }
    val topTracks = remember(history) { history.sortedByDescending { it.playCount }.take(5) }
    val topArtists = remember(history) {
        history.groupBy { it.artist }
            .mapValues { (_, items) -> items.sumOf { it.playCount.coerceAtLeast(1) } }
            .entries
            .sortedByDescending { it.value }
            .take(5)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LunaSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.BarChart, contentDescription = null, tint = LunaIceCyan)
                Text(
                    text = stringResource(R.string.settings_stats),
                    style = MaterialTheme.typography.headlineSmall,
                    color = LunaTextPrimary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatPillCard("Total plays", totalPlays.toString(), Modifier.weight(1f))
                StatPillCard("Liked", likedCount.toString(), Modifier.weight(1f))
                StatPillCard("Offline", downloadCount.toString(), Modifier.weight(1f))
                StatPillCard("Playlists", playlistCount.toString(), Modifier.weight(1f))
            }

            if (topArtists.isNotEmpty()) {
                Text(
                    text = "Top artists",
                    style = MaterialTheme.typography.titleMedium,
                    color = LunaTextPrimary,
                )
                topArtists.forEach { (artist, plays) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(LunaSurfaceElevated)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = LunaTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "$plays plays",
                            style = MaterialTheme.typography.labelMedium,
                            color = LunaIceCyan,
                        )
                    }
                }
            }

            if (topTracks.isNotEmpty()) {
                Text(
                    text = "Most played songs",
                    style = MaterialTheme.typography.titleMedium,
                    color = LunaTextPrimary,
                )
                val tracks = topTracks.map { it.toTrack() }
                topTracks.forEachIndexed { idx, entry ->
                    val track = tracks[idx]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(LunaSurfaceElevated)
                            .clickable {
                                onPlayTrack(track, tracks)
                                onDismiss()
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = LunaTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = entry.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = LunaTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = "${entry.playCount}×",
                            style = MaterialTheme.typography.labelMedium,
                            color = LunaIceCyan,
                        )
                    }
                }
            } else {
                Text(
                    text = "Play a few tracks to see your listening insights here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LunaTextSecondary,
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun StatPillCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(LunaSurfaceElevated)
            .border(1.dp, LunaOutline.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = LunaIceCyan,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = LunaTextSecondary,
            maxLines = 1,
        )
    }
}

@Composable
fun PlayerAudioSettingsDialog(
    playbackState: PlaybackUiState,
    onCycleSpeed: () -> Unit,
    onCycleSleepTimer: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onDismiss: () -> Unit,
) {
    val speedLabel = if (playbackState.playbackSpeed == 1.0f) "1x" else "${playbackState.playbackSpeed}x"
    val sleepLabel = playbackState.sleepTimerMinutesLeft?.let { "${it}m" } ?: "Disabled"
    val repeatLabel = when (playbackState.repeatMode) {
        RepeatMode.OFF -> "Off"
        RepeatMode.ALL -> "Repeat all"
        RepeatMode.ONE -> "Repeat one"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LunaSurface,
        icon = {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = LunaIceCyan, modifier = Modifier.size(30.dp))
        },
        title = {
            Text(stringResource(R.string.settings_player_audio), color = LunaTextPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingActionRow("Playback speed", speedLabel, onCycleSpeed)
                SettingActionRow("Sleep timer", sleepLabel, onCycleSleepTimer)
                SettingActionRow("Repeat mode", repeatLabel, onCycleRepeat)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(LunaSurfaceElevated)
                        .clickable(onClick = onToggleShuffle)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Shuffle queue", style = MaterialTheme.typography.titleSmall, color = LunaTextPrimary)
                    Switch(
                        checked = playbackState.shuffleEnabled,
                        onCheckedChange = { onToggleShuffle() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = LunaOnIceCyan,
                            checkedTrackColor = LunaIceCyan,
                        ),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = LunaIceCyan)
            }
        },
    )
}

@Composable
private fun SettingActionRow(
    title: String,
    value: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(LunaSurfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = LunaTextPrimary)
        Text(value, style = MaterialTheme.typography.labelLarge, color = LunaIceCyan)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageSettingsSheet(
    downloads: List<DownloadedTrackEntity>,
    currentTrackId: String?,
    getDownloadState: (String) -> Pair<DownloadState, Float>,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onRemoveDownload: (Track) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val totalMb = remember(downloads) {
        downloads.sumOf { it.fileSizeBytes } / (1024f * 1024f)
    }
    val tracks = remember(downloads) { downloads.map { it.toTrack() } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LunaSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 240.dp, max = 560.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.Storage, contentDescription = null, tint = LunaIceCyan)
                    Text(
                        text = stringResource(R.string.settings_storage),
                        style = MaterialTheme.typography.headlineSmall,
                        color = LunaTextPrimary,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = String.format(
                        java.util.Locale.US,
                        "%d M4A tracks saved offline • %.1f MB",
                        downloads.size,
                        totalMb,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = LunaTextSecondary,
                )
            }
            HorizontalDivider(color = LunaOutline.copy(alpha = 0.45f))

            if (tracks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No offline M4A tracks downloaded yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LunaTextSecondary,
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(vertical = 8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(tracks, key = { it.id }) { track ->
                        val (dlState, dlProgress) = getDownloadState(track.id)
                        TrackListRow(
                            track = track,
                            isCurrent = track.id == currentTrackId,
                            downloadState = dlState,
                            downloadProgress = dlProgress,
                            onClick = {
                                onPlayTrack(track, tracks)
                                onDismiss()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BehaviorSettingsDialog(
    historyCount: Int,
    recentSearchCount: Int,
    onClearHistory: () -> Unit,
    onClearRecentSearches: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LunaSurface,
        title = {
            Text(stringResource(R.string.settings_behavior), color = LunaTextPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Manage your local playback history and search records stored on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LunaTextSecondary,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(LunaSurfaceElevated)
                        .clickable(enabled = historyCount > 0, onClick = onClearHistory)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("Clear listening history", style = MaterialTheme.typography.titleSmall, color = LunaTextPrimary)
                        Text("$historyCount tracks recorded", style = MaterialTheme.typography.bodySmall, color = LunaTextSecondary)
                    }
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = if (historyCount > 0) LunaIceCyan else LunaTextSecondary.copy(alpha = 0.4f),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(LunaSurfaceElevated)
                        .clickable(enabled = recentSearchCount > 0, onClick = onClearRecentSearches)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("Clear recent searches", style = MaterialTheme.typography.titleSmall, color = LunaTextPrimary)
                        Text("$recentSearchCount saved queries", style = MaterialTheme.typography.bodySmall, color = LunaTextSecondary)
                    }
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = if (recentSearchCount > 0) LunaIceCyan else LunaTextSecondary.copy(alpha = 0.4f),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = LunaIceCyan)
            }
        },
    )
}

@Composable
fun InternetSettingsDialog(
    isOffline: Boolean,
    currentPipedUrl: String?,
    currentYoutubeCookie: String?,
    currentAppleMusicToken: String? = null,
    onSavePipedUrl: (String) -> Unit,
    onSaveYoutubeCookie: (String) -> Unit,
    onSaveAppleMusicToken: (String) -> Unit = {},
    onDismiss: () -> Unit,
) {
    var pipedUrl by remember(currentPipedUrl) { mutableStateOf(currentPipedUrl.orEmpty()) }
    var ytCookie by remember(currentYoutubeCookie) { mutableStateOf(currentYoutubeCookie.orEmpty()) }
    var appleToken by remember(currentAppleMusicToken) { mutableStateOf(currentAppleMusicToken.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LunaSurface,
        icon = {
            Icon(Icons.Rounded.Public, contentDescription = null, tint = LunaIceCyan, modifier = Modifier.size(30.dp))
        },
        title = {
            Text(stringResource(R.string.settings_internet), color = LunaTextPrimary)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = if (isOffline) "Status: Offline" else "Status: Connected",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isOffline) LunaTextSecondary else LunaIceCyan,
                )
                OutlinedTextField(
                    value = pipedUrl,
                    onValueChange = { pipedUrl = it },
                    label = { Text("Piped / Invidious URL (optional)") },
                    placeholder = { Text("https://api.piped.private.coffee") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LunaIceCyan,
                        unfocusedBorderColor = LunaOutline,
                        focusedTextColor = LunaTextPrimary,
                        unfocusedTextColor = LunaTextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = ytCookie,
                    onValueChange = { ytCookie = it },
                    label = { Text("YouTube Cookie (fixes LOGIN_REQUIRED)") },
                    placeholder = { Text("SAPISID=...; __Secure-3PAPISID=...") },
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LunaIceCyan,
                        unfocusedBorderColor = LunaOutline,
                        focusedTextColor = LunaTextPrimary,
                        unfocusedTextColor = LunaTextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "If YouTube blocks playback on this network, paste your YouTube Music Cookie header (stored strictly on this device) or a working Piped/Invidious URL.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LunaTextSecondary,
                )

                Text(
                    text = "Canvas Overrides (Optional)",
                    style = MaterialTheme.typography.labelLarge,
                    color = LunaIceCyan,
                )
                OutlinedTextField(
                    value = appleToken,
                    onValueChange = { appleToken = it },
                    label = { Text("Apple Music Web Token") },
                    placeholder = { Text("Auto-fetched if left blank") },
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LunaIceCyan,
                        unfocusedBorderColor = LunaOutline,
                        focusedTextColor = LunaTextPrimary,
                        unfocusedTextColor = LunaTextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "Leave blank to auto-fetch public tokens for Apple Music Canvas lookups.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LunaTextSecondary,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSavePipedUrl(pipedUrl)
                    onSaveYoutubeCookie(ytCookie)
                    onSaveAppleMusicToken(appleToken)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = LunaIceCyan, contentColor = LunaOnIceCyan),
            ) {
                Text(stringResource(R.string.profile_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = LunaTextSecondary)
            }
        },
    )
}

@Composable
fun UpdatesSettingsDialog(
    currentGithubRepo: String?,
    updateCheckState: UpdateCheckState,
    onSaveGithubRepo: (String) -> Unit,
    onCheckForUpdate: (String) -> Unit,
    onOpenReleaseDialog: (AppReleaseInfo) -> Unit,
    onDismiss: () -> Unit,
) {
    var githubRepo by remember(currentGithubRepo) {
        mutableStateOf(currentGithubRepo ?: BuildConfig.GITHUB_REPO)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LunaSurface,
        icon = {
            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = LunaIceCyan, modifier = Modifier.size(30.dp))
        },
        title = {
            Text(stringResource(R.string.settings_updates), color = LunaTextPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Installed: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.labelLarge,
                    color = LunaTextPrimary,
                )
                OutlinedTextField(
                    value = githubRepo,
                    onValueChange = { githubRepo = it },
                    label = { Text(stringResource(R.string.update_github_repo_label)) },
                    placeholder = { Text(stringResource(R.string.update_github_repo_placeholder)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LunaIceCyan,
                        unfocusedBorderColor = LunaOutline,
                        focusedTextColor = LunaTextPrimary,
                        unfocusedTextColor = LunaTextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            onSaveGithubRepo(githubRepo)
                            onCheckForUpdate(githubRepo)
                        },
                        enabled = updateCheckState !is UpdateCheckState.Checking,
                    ) {
                        if (updateCheckState is UpdateCheckState.Checking) {
                            CircularProgressIndicator(
                                color = LunaIceCyan,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(stringResource(R.string.update_check_action), color = LunaIceCyan)
                    }
                    if (updateCheckState is UpdateCheckState.UpdateAvailable) {
                        Button(
                            onClick = {
                                onDismiss()
                                onOpenReleaseDialog(updateCheckState.release)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = LunaIceCyan, contentColor = LunaOnIceCyan),
                        ) {
                            Text("v${updateCheckState.release.versionName}")
                        }
                    }
                }
                when (updateCheckState) {
                    is UpdateCheckState.UpToDate -> Text(
                        text = "You're on the latest release (v${updateCheckState.currentVersion}).",
                        style = MaterialTheme.typography.bodySmall,
                        color = LunaIceCyan,
                    )
                    is UpdateCheckState.UpdateAvailable -> Text(
                        text = "New release ${updateCheckState.release.tagName} is available on GitHub.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LunaIceCyan,
                    )
                    is UpdateCheckState.Error -> Text(
                        text = updateCheckState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    else -> Unit
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveGithubRepo(githubRepo)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = LunaIceCyan, contentColor = LunaOnIceCyan),
            ) {
                Text(stringResource(R.string.profile_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = LunaTextSecondary)
            }
        },
    )
}

@Composable
fun AboutLunaDialog(
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LunaSurface,
        icon = {
            Icon(Icons.Rounded.Info, contentDescription = null, tint = LunaIceCyan, modifier = Modifier.size(30.dp))
        },
        title = {
            Text("Luna Music", color = LunaTextPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Version ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.labelLarge,
                    color = LunaIceCyan,
                )
                Text(
                    text = "A local-first music player powered by Android Media3 ExoPlayer, NewPipeExtractor, InnerTube, Better Lyrics, and LRCLIB.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LunaTextSecondary,
                )
                Text(
                    text = "Offline downloads save in unified M4A format with embedded artwork and synced lyrics sidecars stored strictly on-device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LunaTextSecondary,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = LunaIceCyan)
            }
        },
    )
}
