package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.CollectionDetail
import com.example.data.model.Track
import com.example.ui.components.rememberArtworkModel
import com.example.ui.theme.LunaIceCyan
import com.example.ui.theme.LunaSurface
import com.example.ui.theme.LunaSurfaceElevated
import com.example.ui.theme.LunaTextPrimary
import com.example.ui.theme.LunaTextSecondary

/**
 * Playlist 3-dot options bottom sheet matching the reference design.
 * Intentionally omits: "Auto sync with account", "Select all", and "Add to playlist".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistMoreBottomSheet(
    detail: CollectionDetail,
    isLocal: Boolean,
    isSaved: Boolean,
    isPinned: Boolean,
    allDownloaded: Boolean,
    onDismiss: () -> Unit,
    onToggleSave: () -> Unit,
    onShuffle: () -> Unit,
    onStartRadio: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onTogglePin: () -> Unit,
    onImportPlaylist: () -> Unit,
    onDeleteLocalPlaylist: () -> Unit,
    onDownloadAll: () -> Unit,
    onShare: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val thumbRaw = detail.thumbnailUrl.ifBlank { detail.tracks.firstOrNull()?.thumbnailUrl.orEmpty() }
    val thumbModel = rememberArtworkModel(mediaId = null, rawUrl = thumbRaw, allowOfflineLookup = false)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LunaSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 10.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.28f)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header card: artwork thumbnail, title, song count, Heart button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(LunaSurfaceElevated)
                    .border(0.75.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
                    .padding(start = 12.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.06f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (thumbModel.isNotBlank()) {
                        AsyncImage(
                            model = thumbModel,
                            contentDescription = detail.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = detail.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = LunaTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (detail.tracks.size == 1) {
                            stringResource(R.string.playlist_one_song)
                        } else {
                            stringResource(R.string.playlist_songs_count, detail.tracks.size)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = LunaTextSecondary,
                        maxLines = 1,
                    )
                }
                IconButton(
                    onClick = onToggleSave,
                    modifier = Modifier.testTag("playlist_menu_save_button"),
                ) {
                    Icon(
                        imageVector = if (isSaved) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = stringResource(
                            if (isSaved) R.string.playlist_saved else R.string.playlist_save,
                        ),
                        tint = if (isSaved) LunaIceCyan else LunaTextPrimary.copy(alpha = 0.85f),
                        modifier = Modifier.size(23.dp),
                    )
                }
            }

            // Two-column quick actions: Shuffle | Start radio
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PlaylistQuickPillButton(
                    icon = Icons.Rounded.Shuffle,
                    label = stringResource(R.string.playlist_menu_shuffle),
                    onClick = {
                        onDismiss()
                        onShuffle()
                    },
                    modifier = Modifier.weight(1f),
                    testTag = "playlist_menu_shuffle_button",
                )
                PlaylistQuickPillButton(
                    icon = Icons.Rounded.Podcasts,
                    label = stringResource(R.string.playlist_menu_start_radio),
                    onClick = {
                        onDismiss()
                        onStartRadio()
                    },
                    modifier = Modifier.weight(1f),
                    testTag = "playlist_menu_radio_button",
                )
            }

            // Stacked action group (omits Add to playlist, Auto sync with account, Select all)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp)),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                PlaylistMenuStripRow(
                    icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    label = stringResource(R.string.playlist_menu_play_next),
                    onClick = {
                        onDismiss()
                        onPlayNext()
                    },
                    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
                    testTag = "playlist_menu_play_next",
                )
                PlaylistMenuStripRow(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    label = stringResource(R.string.playlist_menu_add_to_queue),
                    onClick = {
                        onDismiss()
                        onAddToQueue()
                    },
                    shape = RoundedCornerShape(4.dp),
                    testTag = "playlist_menu_add_to_queue",
                )
                PlaylistMenuStripRow(
                    icon = if (isPinned) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    label = stringResource(
                        if (isPinned) R.string.playlist_menu_pinned_speed_dial
                        else R.string.playlist_menu_pin_speed_dial,
                    ),
                    iconTint = if (isPinned) LunaIceCyan else LunaTextPrimary,
                    onClick = {
                        onTogglePin()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(4.dp),
                    testTag = "playlist_menu_pin_button",
                )
                if (isLocal) {
                    PlaylistMenuStripRow(
                        icon = Icons.Rounded.DeleteOutline,
                        label = stringResource(R.string.playlist_menu_delete),
                        onClick = {
                            onDismiss()
                            onDeleteLocalPlaylist()
                        },
                        shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
                        testTag = "playlist_menu_delete_button",
                    )
                } else {
                    PlaylistMenuStripRow(
                        icon = Icons.Rounded.Add,
                        label = stringResource(R.string.playlist_menu_import),
                        onClick = {
                            onDismiss()
                            onImportPlaylist()
                        },
                        shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
                        testTag = "playlist_menu_import_button",
                    )
                }
            }

            // Standalone Download pill strip
            PlaylistMenuStripRow(
                icon = if (allDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                label = stringResource(
                    if (allDownloaded) R.string.playlist_downloaded_all else R.string.playlist_menu_download,
                ),
                iconTint = if (allDownloaded) LunaIceCyan else LunaTextPrimary,
                onClick = {
                    onDismiss()
                    onDownloadAll()
                },
                shape = RoundedCornerShape(18.dp),
                testTag = "playlist_menu_download_button",
            )

            // Standalone Share pill strip
            PlaylistMenuStripRow(
                icon = Icons.Rounded.Share,
                label = stringResource(R.string.playlist_menu_share),
                onClick = {
                    onDismiss()
                    onShare()
                },
                shape = RoundedCornerShape(18.dp),
                testTag = "playlist_menu_share_button",
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistTrackOptionsBottomSheet(
    track: Track,
    isDownloaded: Boolean,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onDownload: () -> Unit,
    onViewArtist: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val thumbModel = rememberArtworkModel(mediaId = track.id, rawUrl = track.thumbnailUrl)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LunaSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(LunaSurfaceElevated),
                    contentAlignment = Alignment.Center,
                ) {
                    if (thumbModel.isNotBlank()) {
                        AsyncImage(
                            model = thumbModel,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize(),
                        )
                    } else {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = LunaTextSecondary)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = LunaTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = LunaTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                PlaylistMenuStripRow(
                    icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    label = stringResource(R.string.playlist_track_play_next),
                    onClick = {
                        onDismiss()
                        onPlayNext()
                    },
                    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
                    testTag = "playlist_track_sheet_play_next",
                )
                PlaylistMenuStripRow(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    label = stringResource(R.string.playlist_track_add_to_queue),
                    onClick = {
                        onDismiss()
                        onAddToQueue()
                    },
                    shape = RoundedCornerShape(4.dp),
                    testTag = "playlist_track_sheet_queue",
                )
                PlaylistMenuStripRow(
                    icon = if (isDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                    label = stringResource(
                        if (isDownloaded) R.string.downloaded_offline else R.string.download_offline,
                    ),
                    iconTint = if (isDownloaded) LunaIceCyan else LunaTextPrimary,
                    onClick = {
                        onDismiss()
                        onDownload()
                    },
                    shape = RoundedCornerShape(4.dp),
                    testTag = "playlist_track_sheet_download",
                )
                PlaylistMenuStripRow(
                    icon = Icons.Rounded.PersonOutline,
                    label = stringResource(R.string.playlist_track_view_artist),
                    onClick = {
                        onDismiss()
                        onViewArtist()
                    },
                    shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
                    testTag = "playlist_track_sheet_artist",
                )
            }
        }
    }
}

@Composable
private fun PlaylistQuickPillButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String,
) {
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(LunaSurfaceElevated)
            .border(0.75.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = LunaTextPrimary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = LunaTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PlaylistMenuStripRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    shape: RoundedCornerShape,
    iconTint: Color = LunaTextPrimary,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(shape)
            .background(LunaSurfaceElevated)
            .border(0.5.dp, Color.White.copy(alpha = 0.06f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = LunaTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
