package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.R
import com.example.data.local.LocalPlaylistEntity
import com.example.data.model.AppReleaseInfo
import com.example.data.model.CardType
import com.example.data.model.DownloadState
import com.example.data.model.Track
import com.example.data.model.UpdateCheckState
import com.example.data.model.UpdateInstallState
import com.example.ui.DetailSheetState
import com.example.ui.components.DetailSheetSkeleton
import com.example.ui.components.TrackListRow
import com.example.ui.components.rememberArtworkModel
import com.example.ui.theme.LunaIceCyan
import com.example.ui.theme.LunaOnIceCyan
import com.example.ui.theme.LunaOutline
import com.example.ui.theme.LunaSurface
import com.example.ui.theme.LunaSurfaceElevated
import com.example.ui.theme.LunaTextPrimary
import com.example.ui.theme.LunaTextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionDetailBottomSheet(
    state: DetailSheetState,
    currentTrackId: String?,
    isArtistSubscribed: Boolean,
    getDownloadState: (String) -> Pair<DownloadState, Float>,
    onDismiss: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onToggleSubscribe: (String, String, String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LunaSurface,
    ) {
        when {
            state.isLoading -> {
                DetailSheetSkeleton()
            }
            state.error != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(state.error, color = LunaTextSecondary)
                }
            }
            state.detail != null -> {
                val detail = state.detail
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(78.dp)
                                .clip(if (detail.type == CardType.ARTIST) CircleShape else RoundedCornerShape(14.dp))
                                .background(LunaSurfaceElevated),
                        ) {
                            val headerArt = rememberArtworkModel(
                                mediaId = detail.id,
                                rawUrl = detail.thumbnailUrl,
                                allowOfflineLookup = false,
                            )
                            if (headerArt.isNotBlank()) {
                                AsyncImage(
                                    model = headerArt,
                                    contentDescription = detail.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.matchParentSize(),
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = detail.title,
                                style = MaterialTheme.typography.titleLarge,
                                color = LunaTextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (detail.subtitle.isNotBlank()) {
                                Text(
                                    text = detail.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LunaTextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = {
                                if (detail.tracks.isNotEmpty()) {
                                    onPlayTrack(detail.tracks.first(), detail.tracks)
                                }
                            },
                            enabled = detail.tracks.isNotEmpty(),
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LunaIceCyan,
                                contentColor = LunaOnIceCyan,
                            ),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Play all", fontWeight = FontWeight.Bold)
                        }

                        if (detail.type == CardType.ARTIST) {
                            OutlinedButton(
                                onClick = {
                                    onToggleSubscribe(detail.id, detail.title, detail.thumbnailUrl)
                                },
                                shape = RoundedCornerShape(24.dp),
                            ) {
                                Text(
                                    text = stringResource(
                                        if (isArtistSubscribed) R.string.subscribed_artist else R.string.subscribe_artist,
                                    ),
                                    color = LunaIceCyan,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                    ) {
                        items(detail.tracks, key = { "det_${it.id}" }) { track ->
                            val (dl, p) = getDownloadState(track.id)
                            TrackListRow(
                                track = track,
                                isCurrent = track.id == currentTrackId,
                                downloadState = dl,
                                downloadProgress = p,
                                onClick = { onPlayTrack(track, detail.tracks) },
                                onDownloadClick = { onDownloadTrack(track) },
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueBottomSheet(
    queue: List<Track>,
    currentTrackId: String?,
    onDismiss: () -> Unit,
    onSelectTrack: (Track) -> Unit,
    onMoveTrack: (fromIndex: Int, toIndex: Int) -> Unit,
    onRemoveTrack: (Track) -> Unit,
) {
    val listState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    var draggedTrackId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LunaSurface,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Up Next",
                style = MaterialTheme.typography.headlineSmall,
                color = LunaTextPrimary,
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .testTag("queue_sheet_title"),
            )
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .testTag("queue_list"),
            ) {
                itemsIndexed(queue, key = { _, track -> "q_${track.id}" }) { _, track ->
                    val isDragging = draggedTrackId == track.id
                    val canRemove = queue.size > 1
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { value ->
                            if (canRemove &&
                                (value == SwipeToDismissBoxValue.StartToEnd ||
                                    value == SwipeToDismissBoxValue.EndToStart)
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onRemoveTrack(track)
                                true
                            } else {
                                false
                            }
                        },
                    )

                    SwipeToDismissBox(
                        state = dismissState,
                        enableDismissFromStartToEnd = canRemove && draggedTrackId == null,
                        enableDismissFromEndToStart = canRemove && draggedTrackId == null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 1f else 0f)
                            .graphicsLayer {
                                if (isDragging) {
                                    translationY = dragOffsetY
                                    scaleX = 1.02f
                                    scaleY = 1.02f
                                }
                            },
                        backgroundContent = {
                            val bgColor by animateColorAsState(
                                targetValue = when (dismissState.targetValue) {
                                    SwipeToDismissBoxValue.StartToEnd,
                                    SwipeToDismissBoxValue.EndToStart,
                                    -> Color(0xFFB3261E).copy(alpha = 0.85f)
                                    SwipeToDismissBoxValue.Settled -> LunaSurfaceElevated.copy(alpha = 0.35f)
                                },
                                label = "queue_swipe_bg",
                            )
                            val alignment = if (dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd) {
                                Alignment.CenterStart
                            } else {
                                Alignment.CenterEnd
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(bgColor)
                                    .padding(horizontal = 24.dp),
                                contentAlignment = alignment,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_remove_from_queue),
                                    tint = Color.White,
                                )
                            }
                        },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isDragging) LunaSurfaceElevated else LunaSurface),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TrackListRow(
                                track = track,
                                isCurrent = track.id == currentTrackId,
                                onClick = { onSelectTrack(track) },
                                modifier = Modifier.weight(1f),
                            )
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .pointerInput(track.id) {
                                        detectDragGestures(
                                            onDragStart = {
                                                draggedTrackId = track.id
                                                dragOffsetY = 0f
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            },
                                            onDragEnd = {
                                                draggedTrackId = null
                                                dragOffsetY = 0f
                                            },
                                            onDragCancel = {
                                                draggedTrackId = null
                                                dragOffsetY = 0f
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragOffsetY += dragAmount.y
                                                val currentQueue = queue
                                                val fromIdx = currentQueue.indexOfFirst { it.id == track.id }
                                                if (fromIdx < 0) return@detectDragGestures
                                                val visibleItems = listState.layoutInfo.visibleItemsInfo
                                                val currentInfo = visibleItems.firstOrNull { it.index == fromIdx }
                                                    ?: return@detectDragGestures
                                                val draggedCenterY = currentInfo.offset + dragOffsetY + currentInfo.size / 2f

                                                val targetInfo = visibleItems.firstOrNull { item ->
                                                    item.index != fromIdx &&
                                                        draggedCenterY >= item.offset &&
                                                        draggedCenterY <= item.offset + item.size
                                                }
                                                if (targetInfo != null && targetInfo.index in currentQueue.indices) {
                                                    val offsetShift = targetInfo.offset - currentInfo.offset
                                                    onMoveTrack(fromIdx, targetInfo.index)
                                                    dragOffsetY -= offsetShift
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                            },
                                        )
                                    }
                                    .testTag("queue_drag_handle_${track.id}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragHandle,
                                    contentDescription = stringResource(R.string.cd_reorder_queue),
                                    tint = if (isDragging) LunaIceCyan else LunaTextSecondary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
fun AddToPlaylistDialog(
    track: Track,
    playlists: List<LocalPlaylistEntity>,
    onDismiss: () -> Unit,
    onAddToExisting: (String) -> Unit,
    onCreateAndAdd: (String) -> Unit,
) {
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LunaSurface,
        title = {
            Text(stringResource(R.string.add_to_playlist), color = LunaTextPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = LunaTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                playlists.forEach { pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(LunaSurfaceElevated)
                            .clickable {
                                onAddToExisting(pl.id)
                                onDismiss()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, tint = LunaIceCyan)
                        Spacer(Modifier.width(10.dp))
                        Text(pl.name, color = LunaTextPrimary)
                    }
                }
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text("Or create new playlist…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (newName.isNotBlank()) {
                        onCreateAndAdd(newName)
                        onDismiss()
                    }
                },
                enabled = newName.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = LunaIceCyan, contentColor = LunaOnIceCyan),
            ) {
                Text("Create & Add")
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
fun ProfileSettingsDialog(
    currentName: String,
    currentPipedUrl: String?,
    currentYoutubeCookie: String?,
    currentGithubRepo: String?,
    updateCheckState: UpdateCheckState,
    onDismiss: () -> Unit,
    onSaveName: (String) -> Unit,
    onSavePipedUrl: (String) -> Unit,
    onSaveYoutubeCookie: (String) -> Unit,
    onSaveGithubRepo: (String) -> Unit,
    onCheckForUpdate: (String) -> Unit,
    onOpenReleaseDialog: (AppReleaseInfo) -> Unit,
) {
    var name by remember { mutableStateOf(currentName) }
    var pipedUrl by remember { mutableStateOf(currentPipedUrl.orEmpty()) }
    var ytCookie by remember { mutableStateOf(currentYoutubeCookie.orEmpty()) }
    var githubRepo by remember {
        mutableStateOf(currentGithubRepo ?: BuildConfig.GITHUB_REPO)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LunaSurface,
        title = {
            Text(stringResource(R.string.profile_title), color = LunaTextPrimary)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 28) name = it },
                    label = { Text(stringResource(R.string.onboarding_name_label)) },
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
                    text = "If YouTube blocks playback with LOGIN_REQUIRED on this network, paste your YouTube Music Cookie header (stored strictly on this device) or a working Piped/Invidious URL.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LunaTextSecondary,
                )

                HorizontalDivider(color = LunaOutline.copy(alpha = 0.5f))

                Text(
                    text = "App Updates • Installed v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("github_repo_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = {
                            onSaveGithubRepo(githubRepo)
                            onCheckForUpdate(githubRepo)
                        },
                        enabled = updateCheckState !is UpdateCheckState.Checking,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.testTag("check_updates_button"),
                    ) {
                        if (updateCheckState is UpdateCheckState.Checking) {
                            CircularProgressIndicator(
                                color = LunaIceCyan,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = LunaIceCyan,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (updateCheckState is UpdateCheckState.Checking) {
                                "Checking…"
                            } else {
                                stringResource(R.string.update_check_action)
                            },
                            color = LunaIceCyan,
                        )
                    }
                    if (updateCheckState is UpdateCheckState.UpdateAvailable) {
                        Button(
                            onClick = { onOpenReleaseDialog(updateCheckState.release) },
                            shape = RoundedCornerShape(20.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LunaIceCyan,
                                contentColor = LunaOnIceCyan,
                            ),
                            modifier = Modifier.testTag("open_available_update_button"),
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
                    if (name.isNotBlank()) onSaveName(name)
                    onSavePipedUrl(pipedUrl)
                    onSaveYoutubeCookie(ytCookie)
                    onSaveGithubRepo(githubRepo)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = LunaIceCyan, contentColor = LunaOnIceCyan),
                modifier = Modifier.testTag("profile_save_button"),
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
fun UpdateAvailableDialog(
    release: AppReleaseInfo,
    installState: UpdateInstallState,
    onDismiss: () -> Unit,
    onSkipVersion: (String) -> Unit,
    onUpdateNow: (AppReleaseInfo) -> Unit,
    onOpenInstallPermissionSettings: () -> Unit,
    onOpenReleaseNotes: (AppReleaseInfo) -> Unit,
) {
    val isDownloading = installState is UpdateInstallState.Downloading
    val needsPermission = installState is UpdateInstallState.NeedsInstallPermission

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LunaSurface,
        icon = {
            Icon(
                imageVector = Icons.Rounded.NewReleases,
                contentDescription = null,
                tint = LunaIceCyan,
                modifier = Modifier.size(32.dp),
            )
        },
        title = {
            Text(
                text = "${stringResource(R.string.update_available_title)} (${release.tagName})",
                color = LunaTextPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 280.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Installed v${BuildConfig.VERSION_NAME} → Latest v${release.versionName}",
                    style = MaterialTheme.typography.labelLarge,
                    color = LunaIceCyan,
                )
                if (release.releaseName.isNotBlank()) {
                    Text(
                        text = release.releaseName,
                        style = MaterialTheme.typography.titleSmall,
                        color = LunaTextPrimary,
                    )
                }
                if (release.changelog.isNotBlank()) {
                    Text(
                        text = release.changelog,
                        style = MaterialTheme.typography.bodySmall,
                        color = LunaTextSecondary,
                    )
                } else {
                    Text(
                        text = "Luna will download the update inside the app and upgrade in-place so your playlists, history, and offline downloads stay safe.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LunaTextSecondary,
                    )
                }

                when (installState) {
                    is UpdateInstallState.Downloading -> {
                        val downloadedMb = installState.downloadedBytes / (1024f * 1024f)
                        val totalMb = installState.totalBytes / (1024f * 1024f)
                        if (installState.progress >= 0f) {
                            LinearProgressIndicator(
                                progress = { installState.progress },
                                color = LunaIceCyan,
                                trackColor = LunaOutline.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = String.format(
                                    java.util.Locale.US,
                                    "Downloading update… %.1f / %.1f MB (%d%%)",
                                    downloadedMb,
                                    totalMb,
                                    (installState.progress * 100).toInt(),
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = LunaIceCyan,
                            )
                        } else {
                            LinearProgressIndicator(
                                color = LunaIceCyan,
                                trackColor = LunaOutline.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = String.format(
                                    java.util.Locale.US,
                                    "Downloading update… %.1f MB",
                                    downloadedMb,
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = LunaIceCyan,
                            )
                        }
                    }
                    is UpdateInstallState.NeedsInstallPermission -> {
                        Text(
                            text = "Allow \"Install unknown apps\" for Luna Music once so Android can upgrade the app in-place without removing your data.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LunaIceCyan,
                        )
                    }
                    is UpdateInstallState.Installing -> {
                        Text(
                            text = "Verifying APK signature & launching Android installer…",
                            style = MaterialTheme.typography.labelMedium,
                            color = LunaIceCyan,
                        )
                    }
                    is UpdateInstallState.Failed -> {
                        Text(
                            text = installState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    UpdateInstallState.Idle -> Unit
                }

                if (release.apkDownloadUrl != null && !isDownloading) {
                    TextButton(
                        onClick = { onOpenReleaseNotes(release) },
                        modifier = Modifier.testTag("update_release_notes_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInBrowser,
                            contentDescription = null,
                            tint = LunaIceCyan,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.update_view_release), color = LunaIceCyan)
                    }
                }
            }
        },
        confirmButton = {
            if (needsPermission) {
                Button(
                    onClick = onOpenInstallPermissionSettings,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LunaIceCyan,
                        contentColor = LunaOnIceCyan,
                    ),
                    modifier = Modifier.testTag("update_allow_install_button"),
                ) {
                    Text("Allow & install", fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = { onUpdateNow(release) },
                    enabled = !isDownloading && installState !is UpdateInstallState.Installing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LunaIceCyan,
                        contentColor = LunaOnIceCyan,
                    ),
                    modifier = Modifier.testTag("update_now_button"),
                ) {
                    Text(
                        text = when (installState) {
                            is UpdateInstallState.Downloading -> "Downloading…"
                            is UpdateInstallState.Installing -> "Installing…"
                            is UpdateInstallState.Failed -> "Retry update"
                            else -> stringResource(R.string.update_now)
                        },
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!isDownloading) {
                    TextButton(
                        onClick = { onSkipVersion(release.tagName) },
                        modifier = Modifier.testTag("update_skip_button"),
                    ) {
                        Text(stringResource(R.string.update_skip), color = LunaTextSecondary)
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("update_later_button"),
                ) {
                    Text(
                        text = if (isDownloading) "Cancel" else stringResource(R.string.update_later),
                        color = LunaTextSecondary,
                    )
                }
            }
        },
    )
}
