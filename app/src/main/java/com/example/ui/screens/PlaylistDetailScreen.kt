package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.CollectionDetail
import com.example.data.model.DownloadState
import com.example.data.model.Track
import com.example.data.network.InnerTubeClient
import com.example.ui.PlaylistPageUiState
import com.example.ui.components.formatDuration
import com.example.ui.components.rememberArtworkModel
import com.example.ui.theme.LunaIceCyan
import com.example.ui.theme.LunaObsidian
import com.example.ui.theme.LunaSurfaceElevated
import com.example.ui.theme.LunaTextPrimary
import com.example.ui.theme.LunaTextSecondary

@Composable
fun PlaylistDetailScreen(
    state: PlaylistPageUiState,
    currentTrackId: String?,
    likedSongIds: Set<String>,
    isSavedPlaylist: Boolean,
    isPinnedPlaylist: Boolean,
    getDownloadState: (String) -> Pair<DownloadState, Float>,
    bottomContentPadding: Dp,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onShuffleTracks: (List<Track>) -> Unit,
    onStartRadio: (CollectionDetail) -> Unit,
    onPlayNext: (List<Track>) -> Unit,
    onAddToQueue: (List<Track>) -> Unit,
    onToggleSavePlaylist: (String) -> Unit,
    onTogglePinPlaylist: (String) -> Unit,
    onImportPlaylist: (CollectionDetail) -> Unit,
    onDeleteLocalPlaylist: (String) -> Unit,
    onDownloadAll: (List<Track>) -> Unit,
    onToggleLikeTrack: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onViewArtist: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeId = when (state) {
        is PlaylistPageUiState.Loading -> state.playlistId
        is PlaylistPageUiState.Loaded -> state.detail.id
        is PlaylistPageUiState.Error -> state.playlistId
    }
    var showSearchBar by remember(activeId) { mutableStateOf(false) }

    BackHandler {
        if (showSearchBar) {
            showSearchBar = false
        } else {
            onClose()
        }
    }

    when (state) {
        is PlaylistPageUiState.Loading -> {
            PlaylistPageLoading(
                fallbackTitle = state.fallbackTitle,
                fallbackThumbnailUrl = state.fallbackThumbnailUrl,
                bottomContentPadding = bottomContentPadding,
                onClose = onClose,
                modifier = modifier,
            )
        }

        is PlaylistPageUiState.Error -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(LunaObsidian),
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("playlist_back_button"),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronLeft,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = state.fallbackTitle.ifBlank { "Playlist" },
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = LunaTextPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LunaTextSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = LunaObsidian,
                        ),
                        modifier = Modifier.testTag("playlist_retry_button"),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.playlist_retry))
                    }
                }
            }
        }

        is PlaylistPageUiState.Loaded -> {
            PlaylistLoadedContent(
                detail = state.detail,
                fallbackThumbnailUrl = state.fallbackThumbnailUrl,
                isLocal = state.isLocal,
                currentTrackId = currentTrackId,
                likedSongIds = likedSongIds,
                isSavedPlaylist = isSavedPlaylist,
                isPinnedPlaylist = isPinnedPlaylist,
                showSearchBar = showSearchBar,
                onToggleSearchBar = { showSearchBar = !showSearchBar },
                getDownloadState = getDownloadState,
                bottomContentPadding = bottomContentPadding,
                onClose = onClose,
                onPlayTrack = onPlayTrack,
                onShuffleTracks = onShuffleTracks,
                onStartRadio = onStartRadio,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onToggleSavePlaylist = onToggleSavePlaylist,
                onTogglePinPlaylist = onTogglePinPlaylist,
                onImportPlaylist = onImportPlaylist,
                onDeleteLocalPlaylist = onDeleteLocalPlaylist,
                onDownloadAll = onDownloadAll,
                onToggleLikeTrack = onToggleLikeTrack,
                onDownloadTrack = onDownloadTrack,
                onViewArtist = onViewArtist,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun PlaylistLoadedContent(
    detail: CollectionDetail,
    fallbackThumbnailUrl: String = "",
    isLocal: Boolean,
    currentTrackId: String?,
    likedSongIds: Set<String>,
    isSavedPlaylist: Boolean,
    isPinnedPlaylist: Boolean,
    showSearchBar: Boolean,
    onToggleSearchBar: () -> Unit,
    getDownloadState: (String) -> Pair<DownloadState, Float>,
    bottomContentPadding: Dp,
    onClose: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onShuffleTracks: (List<Track>) -> Unit,
    onStartRadio: (CollectionDetail) -> Unit,
    onPlayNext: (List<Track>) -> Unit,
    onAddToQueue: (List<Track>) -> Unit,
    onToggleSavePlaylist: (String) -> Unit,
    onTogglePinPlaylist: (String) -> Unit,
    onImportPlaylist: (CollectionDetail) -> Unit,
    onDeleteLocalPlaylist: (String) -> Unit,
    onDownloadAll: (List<Track>) -> Unit,
    onToggleLikeTrack: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onViewArtist: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var filterQuery by remember(detail.id) { mutableStateOf("") }
    var showMoreSheet by remember { mutableStateOf(false) }
    var selectedTrackForSheet by remember { mutableStateOf<Track?>(null) }

    val firstTrack = detail.tracks.firstOrNull()
    val detailHeroModel = rememberArtworkModel(
        mediaId = null,
        rawUrl = detail.thumbnailUrl,
        allowOfflineLookup = false,
        highRes = true,
    )
    val detailStdModel = remember(detail.thumbnailUrl) {
        InnerTubeClient.resolveRemoteArtworkUrl(null, detail.thumbnailUrl, highRes = false)
    }
    val fallbackHeroModel = rememberArtworkModel(
        mediaId = null,
        rawUrl = fallbackThumbnailUrl,
        allowOfflineLookup = false,
        highRes = true,
    )
    val fallbackStdModel = remember(fallbackThumbnailUrl) {
        InnerTubeClient.resolveRemoteArtworkUrl(null, fallbackThumbnailUrl, highRes = false)
    }
    val heroCandidates = remember(
        detail.id,
        detail.thumbnailUrl,
        fallbackThumbnailUrl,
        detailHeroModel,
        detailStdModel,
        fallbackHeroModel,
        fallbackStdModel,
        firstTrack?.id,
        firstTrack?.thumbnailUrl,
    ) {
        buildList {
            fun addIfValid(url: String) {
                val clean = url.trim()
                if (clean.isNotBlank() && !clean.contains("no_thumbnail", ignoreCase = true)) {
                    add(clean)
                }
            }
            addIfValid(detailHeroModel)
            addIfValid(detailStdModel)
            addIfValid(detail.thumbnailUrl)
            addIfValid(fallbackHeroModel)
            addIfValid(fallbackStdModel)
            addIfValid(fallbackThumbnailUrl)
            // Keep first track artwork at the end of the fallback chain if collection URLs fail to load.
            addIfValid(InnerTubeClient.resolveRemoteArtworkUrl(firstTrack?.id, firstTrack?.thumbnailUrl, highRes = true))
            addIfValid(InnerTubeClient.resolveRemoteArtworkUrl(firstTrack?.id, firstTrack?.thumbnailUrl, highRes = false))
            firstTrack?.id?.takeIf { it.matches(Regex("^[A-Za-z0-9_-]{8,16}$")) }?.let { vid ->
                add("https://i.ytimg.com/vi/$vid/hqdefault.jpg")
            }
        }.distinct()
    }
    var heroCandidateIndex by remember(detail.id, heroCandidates) { mutableIntStateOf(0) }
    val heroImageModel = heroCandidates.getOrNull(heroCandidateIndex).orEmpty()
    val placeholderKey = remember(heroImageModel, detailStdModel, fallbackStdModel) {
        when {
            detailStdModel.isNotBlank() && detailStdModel != heroImageModel -> detailStdModel
            fallbackStdModel.isNotBlank() && fallbackStdModel != heroImageModel -> fallbackStdModel
            else -> null
        }
    }
    val heroRequest = remember(context, heroImageModel, placeholderKey) {
        if (heroImageModel.isBlank()) return@remember null
        ImageRequest.Builder(context)
            .data(heroImageModel)
            .crossfade(false)
            .apply {
                if (placeholderKey != null) {
                    placeholderMemoryCacheKey(placeholderKey)
                }
            }
            .build()
    }
    val allDownloaded = detail.tracks.isNotEmpty() && detail.tracks.all {
        getDownloadState(it.id).first == DownloadState.DOWNLOADED
    }

    val filteredTracks = remember(detail.tracks, filterQuery, showSearchBar) {
        val q = if (showSearchBar) filterQuery.trim().lowercase() else ""
        if (q.isEmpty()) detail.tracks
        else detail.tracks.filter {
            it.title.lowercase().contains(q) || it.artist.lowercase().contains(q)
        }
    }

    val sharePlaylist: () -> Unit = {
        val shareText = if (!isLocal && detail.id.isNotBlank()) {
            val cleanId = detail.id.removePrefix("VL")
            val shareUrl = if (cleanId.startsWith("MPRE")) {
                "https://music.youtube.com/browse/$cleanId"
            } else {
                "https://music.youtube.com/playlist?list=$cleanId"
            }
            "${detail.title}\n$shareUrl"
        } else {
            val preview = detail.tracks.take(8).joinToString("\n") { "• ${it.title} — ${it.artist}" }
            "${detail.title} (${detail.tracks.size} songs)\n$preview"
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, detail.title)
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        runCatching { context.startActivity(Intent.createChooser(intent, detail.title)) }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(LunaObsidian)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        val artworkBoxSize = (maxWidth * 0.56f).coerceIn(196.dp, 240.dp)

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("playlist_detail_list"),
            contentPadding = PaddingValues(bottom = bottomContentPadding),
        ) {
            item(key = "playlist_hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Non-sticky top bar that scrolls naturally with the header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("playlist_back_button"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape),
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

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    if (showSearchBar) filterQuery = ""
                                    onToggleSearchBar()
                                },
                                modifier = Modifier.testTag("playlist_search_button"),
                            ) {
                                Icon(
                                    imageVector = if (showSearchBar) Icons.Rounded.Close else Icons.Rounded.Search,
                                    contentDescription = stringResource(R.string.playlist_cd_search),
                                    tint = LunaTextPrimary,
                                    modifier = Modifier.size(23.dp),
                                )
                            }
                            IconButton(
                                onClick = { showMoreSheet = true },
                                modifier = Modifier.testTag("playlist_more_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.cd_more),
                                    tint = LunaTextPrimary,
                                    modifier = Modifier.size(23.dp),
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = showSearchBar,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .height(44.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(LunaSurfaceElevated)
                                .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = LunaTextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (filterQuery.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.playlist_search_placeholder),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = LunaTextSecondary,
                                        maxLines = 1,
                                    )
                                }
                                BasicTextField(
                                    value = filterQuery,
                                    onValueChange = { filterQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = LunaTextPrimary),
                                    cursorBrush = SolidColor(LunaIceCyan),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("playlist_filter_input"),
                                )
                            }
                            if (filterQuery.isNotEmpty()) {
                                IconButton(onClick = { filterQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.cd_clear),
                                        tint = LunaTextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Centered artwork box aligned to top-middle of page
                    Box(
                        modifier = Modifier
                            .size(artworkBoxSize)
                            .shadow(
                                elevation = 18.dp,
                                shape = RoundedCornerShape(20.dp),
                                ambientColor = Color.Black,
                                spotColor = Color.Black,
                            )
                            .clip(RoundedCornerShape(20.dp))
                            .background(LunaSurfaceElevated)
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (heroRequest != null) {
                            AsyncImage(
                                model = heroRequest,
                                contentDescription = detail.title,
                                contentScale = ContentScale.Crop,
                                onError = {
                                    if (heroCandidateIndex + 1 < heroCandidates.size) {
                                        heroCandidateIndex++
                                    }
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(64.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(20.dp))

                    // Title directly under the artwork box
                    Text(
                        text = detail.title,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 25.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = LunaTextPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = 24.dp)
                            .testTag("playlist_detail_title"),
                    )

                    Spacer(Modifier.height(10.dp))

                    // Song count pill badge
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (detail.tracks.size == 1) {
                                stringResource(R.string.playlist_one_song)
                            } else {
                                stringResource(R.string.playlist_songs_count, detail.tracks.size)
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = Color.White.copy(alpha = 0.92f),
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    // 3 circular action buttons: Heart (Save), Shuffle, Download
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlaylistCircleActionButton(
                            icon = if (isSavedPlaylist) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = stringResource(
                                if (isSavedPlaylist) R.string.playlist_saved else R.string.playlist_save,
                            ),
                            active = isSavedPlaylist,
                            onClick = { onToggleSavePlaylist(detail.id) },
                            testTag = "playlist_save_button",
                        )
                        PlaylistCircleActionButton(
                            icon = Icons.Rounded.Shuffle,
                            contentDescription = stringResource(R.string.playlist_menu_shuffle),
                            onClick = {
                                if (detail.tracks.isNotEmpty()) {
                                    onShuffleTracks(detail.tracks)
                                }
                            },
                            testTag = "playlist_shuffle_button",
                        )
                        PlaylistCircleActionButton(
                            icon = if (allDownloaded) Icons.Rounded.Check else Icons.Rounded.Download,
                            contentDescription = stringResource(
                                if (allDownloaded) R.string.playlist_downloaded_all else R.string.playlist_download_all,
                            ),
                            active = allDownloaded,
                            onClick = {
                                if (detail.tracks.isNotEmpty()) {
                                    onDownloadAll(detail.tracks)
                                    if (!allDownloaded) {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.playlist_downloading_toast),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            },
                            testTag = "playlist_download_button",
                        )
                    }

                    Spacer(Modifier.height(18.dp))
                }
            }

            if (filteredTracks.isEmpty()) {
                item(key = "playlist_empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(
                                if (showSearchBar && filterQuery.isNotBlank()) {
                                    R.string.playlist_no_filter_matches
                                } else {
                                    R.string.playlist_empty_songs
                                },
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.72f),
                        )
                    }
                }
            } else {
                items(filteredTracks, key = { "pl_trk_${it.id}" }) { track ->
                    PlaylistTrackRow(
                        track = track,
                        isCurrent = track.id == currentTrackId,
                        isLiked = likedSongIds.contains(track.id),
                        onClick = { onPlayTrack(track, detail.tracks) },
                        onToggleLike = { onToggleLikeTrack(track) },
                        onMoreClick = { selectedTrackForSheet = track },
                    )
                }
            }
        }
    }

    if (showMoreSheet) {
        PlaylistMoreBottomSheet(
            detail = detail,
            isLocal = isLocal,
            isSaved = isSavedPlaylist,
            isPinned = isPinnedPlaylist,
            allDownloaded = allDownloaded,
            onDismiss = { showMoreSheet = false },
            onToggleSave = { onToggleSavePlaylist(detail.id) },
            onShuffle = {
                if (detail.tracks.isNotEmpty()) onShuffleTracks(detail.tracks)
            },
            onStartRadio = { onStartRadio(detail) },
            onPlayNext = {
                if (detail.tracks.isNotEmpty()) {
                    onPlayNext(detail.tracks)
                    Toast.makeText(
                        context,
                        context.getString(R.string.playlist_queued_next_toast),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
            onAddToQueue = {
                if (detail.tracks.isNotEmpty()) {
                    onAddToQueue(detail.tracks)
                    Toast.makeText(
                        context,
                        context.getString(R.string.playlist_queued_toast),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
            onTogglePin = {
                val nextPinned = !isPinnedPlaylist
                onTogglePinPlaylist(detail.id)
                Toast.makeText(
                    context,
                    context.getString(
                        if (nextPinned) R.string.playlist_pinned_toast else R.string.playlist_unpinned_toast,
                    ),
                    Toast.LENGTH_SHORT,
                ).show()
            },
            onImportPlaylist = {
                onImportPlaylist(detail)
                Toast.makeText(
                    context,
                    context.getString(R.string.playlist_imported_toast),
                    Toast.LENGTH_SHORT,
                ).show()
            },
            onDeleteLocalPlaylist = {
                onDeleteLocalPlaylist(detail.id)
                onClose()
            },
            onDownloadAll = {
                if (detail.tracks.isNotEmpty()) {
                    onDownloadAll(detail.tracks)
                    if (!allDownloaded) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.playlist_downloading_toast),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            },
            onShare = sharePlaylist,
        )
    }

    selectedTrackForSheet?.let { track ->
        val (dlState, _) = getDownloadState(track.id)
        PlaylistTrackOptionsBottomSheet(
            track = track,
            isDownloaded = dlState == DownloadState.DOWNLOADED,
            onDismiss = { selectedTrackForSheet = null },
            onPlayNext = {
                onPlayNext(listOf(track))
                Toast.makeText(
                    context,
                    context.getString(R.string.playlist_queued_next_toast),
                    Toast.LENGTH_SHORT,
                ).show()
            },
            onAddToQueue = {
                onAddToQueue(listOf(track))
                Toast.makeText(
                    context,
                    context.getString(R.string.playlist_queued_toast),
                    Toast.LENGTH_SHORT,
                ).show()
            },
            onDownload = { onDownloadTrack(track) },
            onViewArtist = { onViewArtist(track) },
        )
    }
}

@Composable
private fun PlaylistCircleActionButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean = false,
    onClick: () -> Unit,
    testTag: String,
) {
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(if (active) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.08f))
            .border(
                width = 0.75.dp,
                color = if (active) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.16f),
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun PlaylistTrackRow(
    track: Track,
    isCurrent: Boolean,
    isLiked: Boolean,
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val thumbModel = rememberArtworkModel(mediaId = track.id, rawUrl = track.thumbnailUrl)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 18.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            .testTag("playlist_track_${track.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(56.dp)
                .height(40.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(LunaSurfaceElevated),
            contentAlignment = Alignment.Center,
        ) {
            if (thumbModel.isNotBlank()) {
                AsyncImage(
                    model = thumbModel,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.5f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (isCurrent) LunaIceCyan else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (track.durationMs > 0L) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White.copy(alpha = 0.11f))
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = formatDuration(track.durationMs),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                            color = Color.White.copy(alpha = 0.80f),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }

        IconButton(
            onClick = onToggleLike,
            modifier = Modifier.testTag("playlist_track_like_${track.id}"),
        ) {
            Icon(
                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = stringResource(R.string.cd_like),
                tint = if (isLiked) Color.White else Color.White.copy(alpha = 0.82f),
                modifier = Modifier.size(20.dp),
            )
        }

        IconButton(
            onClick = onMoreClick,
            modifier = Modifier.testTag("playlist_track_more_${track.id}"),
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = stringResource(R.string.playlist_cd_track_options),
                tint = Color.White.copy(alpha = 0.82f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun PlaylistPageLoading(
    fallbackTitle: String,
    fallbackThumbnailUrl: String,
    bottomContentPadding: Dp,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val heroHighModel = rememberArtworkModel(
        mediaId = null,
        rawUrl = fallbackThumbnailUrl,
        allowOfflineLookup = false,
        highRes = true,
    )
    val heroStdModel = remember(fallbackThumbnailUrl) {
        InnerTubeClient.resolveRemoteArtworkUrl(null, fallbackThumbnailUrl, highRes = false)
    }
    val loadingCandidates = remember(fallbackThumbnailUrl, heroHighModel, heroStdModel) {
        buildList {
            if (heroHighModel.isNotBlank()) add(heroHighModel)
            if (heroStdModel.isNotBlank()) add(heroStdModel)
            val raw = fallbackThumbnailUrl.trim()
            if (raw.isNotBlank()) add(raw)
        }.distinct()
    }
    var loadingCandidateIndex by remember(loadingCandidates) { mutableIntStateOf(0) }
    val activeLoadingModel = loadingCandidates.getOrNull(loadingCandidateIndex).orEmpty()
    val heroRequest = remember(context, activeLoadingModel, heroStdModel) {
        if (activeLoadingModel.isBlank()) return@remember null
        ImageRequest.Builder(context)
            .data(activeLoadingModel)
            .crossfade(false)
            .apply {
                if (heroStdModel.isNotBlank() && heroStdModel != activeLoadingModel) {
                    placeholderMemoryCacheKey(heroStdModel)
                }
            }
            .build()
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(LunaObsidian)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        val artworkBoxSize = (maxWidth * 0.56f).coerceIn(196.dp, 240.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(bottom = bottomContentPadding)
                .testTag("playlist_page_loading"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("playlist_back_button"),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape),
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
            }

            Spacer(Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .size(artworkBoxSize)
                    .shadow(
                        elevation = 18.dp,
                        shape = RoundedCornerShape(20.dp),
                        ambientColor = Color.Black,
                        spotColor = Color.Black,
                    )
                    .clip(RoundedCornerShape(20.dp))
                    .background(LunaSurfaceElevated)
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (heroRequest != null) {
                    AsyncImage(
                        model = heroRequest,
                        contentDescription = fallbackTitle,
                        contentScale = ContentScale.Crop,
                        onError = {
                            if (loadingCandidateIndex + 1 < loadingCandidates.size) {
                                loadingCandidateIndex++
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.32f),
                        modifier = Modifier.size(64.dp),
                    )
                }
            }

            if (fallbackTitle.isNotBlank()) {
                Spacer(Modifier.height(20.dp))
                Text(
                    text = fallbackTitle,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = LunaTextPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }

            Spacer(Modifier.height(24.dp))
            CircularProgressIndicator(
                color = Color.White.copy(alpha = 0.85f),
                trackColor = Color.White.copy(alpha = 0.14f),
                strokeWidth = 2.6.dp,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}
