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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.LikedSongEntity
import com.example.data.local.LocalPlaylistEntity
import com.example.data.local.PlaylistTrackEntity
import com.example.data.local.SubscribedArtistEntity
import com.example.data.model.CardType
import com.example.data.model.DownloadProgress
import com.example.data.model.DownloadState
import com.example.data.model.Track
import com.example.ui.components.StarfieldOverlay
import com.example.ui.components.TrackListRow
import com.example.ui.components.rememberArtworkModel
import com.example.ui.theme.LunaIceCyan
import com.example.ui.theme.LunaObsidian
import com.example.ui.theme.LunaOnIceCyan
import com.example.ui.theme.LunaOutline
import com.example.ui.theme.LunaSurface
import com.example.ui.theme.LunaSurfaceElevated
import com.example.ui.theme.LunaTextPrimary
import com.example.ui.theme.LunaTextSecondary

private enum class LibrarySection(val labelRes: Int) {
    LIKED(R.string.library_liked),
    DOWNLOADS(R.string.library_downloads),
    PLAYLISTS(R.string.library_playlists),
    ARTISTS(R.string.library_artists),
}

@Composable
fun LibraryScreen(
    likedSongs: List<LikedSongEntity>,
    downloads: List<DownloadedTrackEntity>,
    playlists: List<LocalPlaylistEntity>,
    allPlaylistTracks: List<PlaylistTrackEntity>,
    subscribedArtists: List<SubscribedArtistEntity>,
    currentTrackId: String?,
    bottomContentPadding: Dp,
    onTrackClick: (Track, List<Track>) -> Unit,
    onRemoveDownload: (Track) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onOpenPlaylist: (LocalPlaylistEntity) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onOpenArtist: (String, CardType, String) -> Unit,
    pendingDownloads: List<DownloadProgress> = emptyList(),
    onRetryDownload: (Track) -> Unit = {},
    onCancelPendingDownload: (String) -> Unit = {},
    pinnedPlaylistIds: Set<String> = emptySet(),
    modifier: Modifier = Modifier,
) {
    var selectedSection by remember { mutableStateOf(LibrarySection.LIKED) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(LunaObsidian),
    ) {
        StarfieldOverlay(dotCount = 28, maxAlpha = 0.4f, seed = 515)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.library_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = LunaTextPrimary,
                )
                IconButton(
                    onClick = { showCreatePlaylistDialog = true },
                    modifier = Modifier.testTag("library_create_playlist_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.create_playlist),
                        tint = LunaIceCyan,
                    )
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(LibrarySection.entries, key = { it.name }) { sec ->
                    val selected = sec == selectedSection
                    val label = if (sec == LibrarySection.DOWNLOADS && pendingDownloads.isNotEmpty()) {
                        "${stringResource(sec.labelRes)} (${pendingDownloads.size})"
                    } else {
                        stringResource(sec.labelRes)
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (selected) LunaIceCyan else LunaSurfaceElevated.copy(alpha = 0.85f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .border(
                                1.dp,
                                if (selected) Color.Transparent else LunaOutline,
                                RoundedCornerShape(20.dp),
                            )
                            .clickable { selectedSection = sec }
                            .testTag("library_tab_${sec.name.lowercase()}"),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (selected) LunaOnIceCyan else LunaTextPrimary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomContentPadding),
            ) {
                when (selectedSection) {
                    LibrarySection.LIKED -> {
                        if (likedSongs.isEmpty()) {
                            item { EmptyLibraryHint(Icons.Rounded.Favorite, "No liked songs yet. Tap the heart in the player.") }
                        } else {
                            val queue = likedSongs.map { it.toTrack() }
                            items(likedSongs, key = { "lk_${it.id}" }) { entity ->
                                val t = entity.toTrack()
                                TrackListRow(
                                    track = t,
                                    isCurrent = t.id == currentTrackId,
                                    onClick = { onTrackClick(t, queue) },
                                    onDownloadClick = null,
                                )
                            }
                        }
                    }

                    LibrarySection.DOWNLOADS -> {
                        if (pendingDownloads.isEmpty() && downloads.isEmpty()) {
                            item { EmptyLibraryHint(Icons.Rounded.DownloadDone, "Offline downloaded tracks stay saved on your phone.") }
                        } else {
                            if (pendingDownloads.isNotEmpty()) {
                                item(key = "pending_downloads_header") {
                                    Text(
                                        text = stringResource(R.string.library_pending_downloads),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = LunaIceCyan,
                                        modifier = Modifier
                                            .padding(horizontal = 20.dp, vertical = 8.dp)
                                            .testTag("library_pending_downloads_header"),
                                    )
                                }
                                items(pendingDownloads, key = { "pending_${it.trackId}" }) { item ->
                                    val pendingTrack = item.track
                                    if (pendingTrack != null) {
                                        PendingDownloadRow(
                                            item = item,
                                            track = pendingTrack,
                                            onRetry = { onRetryDownload(pendingTrack) },
                                            onCancel = { onCancelPendingDownload(pendingTrack.id) },
                                        )
                                    }
                                }
                            }

                            if (downloads.isNotEmpty()) {
                                if (pendingDownloads.isNotEmpty()) {
                                    item(key = "downloaded_tracks_header") {
                                        Text(
                                            text = "${stringResource(R.string.library_downloaded_tracks)} (${downloads.size})",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = LunaTextSecondary,
                                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                                        )
                                    }
                                }
                                val queue = downloads.map { it.toTrack() }
                                items(downloads, key = { "dl_${it.id}" }) { entity ->
                                    val t = entity.toTrack()
                                    TrackListRow(
                                        track = t,
                                        isCurrent = t.id == currentTrackId,
                                        downloadState = DownloadState.DOWNLOADED,
                                        downloadProgress = 1f,
                                        isRemoveAction = true,
                                        onClick = { onTrackClick(t, queue) },
                                        onDownloadClick = { onRemoveDownload(t) },
                                    )
                                }
                            }
                        }
                    }

                    LibrarySection.PLAYLISTS -> {
                        if (playlists.isEmpty()) {
                            item { EmptyLibraryHint(Icons.AutoMirrored.Rounded.QueueMusic, "Tap + above to create a local playlist.") }
                        } else {
                            items(playlists, key = { "pl_${it.id}" }) { pl ->
                                val count = allPlaylistTracks.count { it.playlistId == pl.id }
                                val isPinned = pinnedPlaylistIds.contains(pl.id)
                                val coverModel = rememberArtworkModel(
                                    mediaId = null,
                                    rawUrl = pl.coverUrl,
                                    allowOfflineLookup = false,
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenPlaylist(pl) }
                                        .padding(horizontal = 20.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(LunaSurfaceElevated),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (coverModel.isNotBlank()) {
                                            AsyncImage(
                                                model = coverModel,
                                                contentDescription = pl.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = LunaIceCyan)
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(pl.name, style = MaterialTheme.typography.titleMedium, color = LunaTextPrimary)
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text("$count songs • Local", style = MaterialTheme.typography.bodySmall, color = LunaTextSecondary)
                                            if (isPinned) {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = LunaIceCyan.copy(alpha = 0.16f),
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.library_pinned_badge),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = LunaIceCyan,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    IconButton(onClick = { onDeletePlaylist(pl.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete playlist", tint = LunaTextSecondary)
                                    }
                                }
                            }
                        }
                    }

                    LibrarySection.ARTISTS -> {
                        if (subscribedArtists.isEmpty()) {
                            item { EmptyLibraryHint(Icons.Rounded.Person, "Subscribed artists are saved locally on your phone.") }
                        } else {
                            items(subscribedArtists, key = { "sub_${it.id}" }) { artist ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenArtist(artist.id, CardType.ARTIST, artist.name) }
                                        .padding(horizontal = 20.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(CircleShape)
                                            .background(LunaSurfaceElevated),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        val artistArt = rememberArtworkModel(
                                            mediaId = artist.id,
                                            rawUrl = artist.thumbnailUrl,
                                            allowOfflineLookup = false,
                                            highRes = false,
                                        )
                                        if (artistArt.isNotBlank()) {
                                            AsyncImage(
                                                model = artistArt,
                                                contentDescription = artist.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            Icon(Icons.Rounded.Person, contentDescription = null, tint = LunaIceCyan)
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Text(artist.name, style = MaterialTheme.typography.titleMedium, color = LunaTextPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreatePlaylistDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            containerColor = LunaSurface,
            title = { Text(stringResource(R.string.create_playlist), color = LunaTextPrimary) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("Playlist name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreatePlaylist(name)
                            showCreatePlaylistDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LunaIceCyan, contentColor = LunaOnIceCyan),
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) {
                    Text("Cancel", color = LunaTextSecondary)
                }
            },
        )
    }
}

@Composable
private fun PendingDownloadRow(
    item: DownloadProgress,
    track: Track,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    val isFailed = item.state == DownloadState.FAILED
    val pct = (item.progress * 100f).toInt().coerceIn(0, 99)
    val statusText = when {
        isFailed -> item.errorMessage?.ifBlank { null } ?: "Download failed"
        item.progress <= 0.04f -> "${track.artist} • Pending…"
        else -> "${track.artist} • Downloading $pct%"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = isFailed, onClick = onRetry)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("pending_download_row_${track.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(LunaSurfaceElevated),
            contentAlignment = Alignment.Center,
        ) {
            val artworkModel = rememberArtworkModel(mediaId = track.id, rawUrl = track.thumbnailUrl)
            if (artworkModel.isNotBlank()) {
                AsyncImage(
                    model = artworkModel,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = LunaIceCyan,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = LunaTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = if (isFailed) Color(0xFFFF8F8A) else LunaIceCyan.copy(alpha = 0.9f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isFailed) {
            IconButton(
                onClick = onRetry,
                modifier = Modifier.testTag("retry_download_btn_${track.id}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Retry download",
                    tint = LunaIceCyan,
                    modifier = Modifier.size(20.dp),
                )
            }
        } else {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (item.progress <= 0.04f) {
                    CircularProgressIndicator(
                        color = LunaIceCyan,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    CircularProgressIndicator(
                        progress = { item.progress.coerceIn(0.05f, 1f) },
                        color = LunaIceCyan,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        IconButton(
            onClick = onCancel,
            modifier = Modifier.testTag("cancel_pending_download_btn_${track.id}"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Cancel download",
                tint = LunaTextSecondary,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
private fun EmptyLibraryHint(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    message: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 60.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = null, tint = LunaIceCyan.copy(alpha = 0.7f), modifier = Modifier.size(42.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = LunaTextSecondary)
    }
}
