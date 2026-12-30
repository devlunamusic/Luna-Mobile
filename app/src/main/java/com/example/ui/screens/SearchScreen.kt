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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.RecentSearchEntity
import com.example.data.model.CardItem
import com.example.data.model.CardType
import com.example.data.model.DownloadState
import com.example.data.model.SearchFilter
import com.example.data.model.SectionStyle
import com.example.data.model.SuggestedArtist
import com.example.data.model.Track
import com.example.data.network.InnerTubeClient
import com.example.ui.SearchUiState
import com.example.ui.SuggestionsUiState
import com.example.ui.components.LunaSectionHeader
import com.example.ui.components.SearchResultsSkeleton
import com.example.ui.components.SkeletonTrackList
import com.example.ui.components.SquareMediaCard
import com.example.ui.components.StarfieldOverlay
import com.example.ui.components.TrackListRow
import com.example.ui.components.formatDuration
import com.example.ui.components.rememberArtworkModel
import com.example.ui.theme.LunaExplicitBadge
import com.example.ui.theme.LunaIceCyan
import com.example.ui.theme.LunaObsidian
import com.example.ui.theme.LunaOnIceCyan
import com.example.ui.theme.LunaOutline
import com.example.ui.theme.LunaSurface
import com.example.ui.theme.LunaSurfaceElevated
import com.example.ui.theme.LunaTextPrimary
import com.example.ui.theme.LunaTextSecondary

@Composable
fun SearchScreen(
    displayName: String?,
    query: String,
    filter: SearchFilter,
    searchState: SearchUiState,
    suggestionsState: SuggestionsUiState,
    recentSearches: List<RecentSearchEntity>,
    currentTrackId: String?,
    bottomContentPadding: Dp,
    getDownloadState: (String) -> Pair<DownloadState, Float>,
    onProfileClick: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onFilterChange: (SearchFilter) -> Unit,
    onDeleteRecent: (String) -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onSuggestedTrackClick: (Track, List<Track>) -> Unit,
    onCardClick: (CardItem, List<CardItem>) -> Unit,
    onArtistClick: (SuggestedArtist) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onStartRadio: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    var showRecentDrawer by rememberSaveable { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(LunaObsidian),
    ) {
        StarfieldOverlay(dotCount = 34, maxAlpha = 0.50f, seed = 777)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars),
        ) {
            // Top bar matching Home (Luna logo left + Profile badge right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_luna_moon),
                        contentDescription = stringResource(R.string.brand_luna),
                        tint = LunaTextPrimary,
                        modifier = Modifier.size(26.dp),
                    )
                    Text(
                        text = stringResource(R.string.brand_luna),
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 26.sp),
                        color = LunaTextPrimary,
                    )
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onProfileClick)
                        .testTag("search_profile_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!displayName.isNullOrBlank()) {
                            Text(
                                text = displayName.first().uppercase(),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = LunaTextPrimary,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PersonOutline,
                                contentDescription = stringResource(R.string.cd_profile),
                                tint = LunaTextPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            // Rounded search pill matching the reference layout
            OutlinedTextField(
                value = query,
                onValueChange = {
                    showRecentDrawer = false
                    onQueryChange(it)
                },
                placeholder = {
                    Text(
                        text = stringResource(R.string.search_youtube_placeholder),
                        color = LunaTextSecondary,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = LunaTextPrimary,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { onQueryChange("") },
                            modifier = Modifier.testTag("search_clear_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_clear),
                                tint = LunaTextSecondary,
                            )
                        }
                    } else if (recentSearches.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .minimumInteractiveComponentSize()
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(
                                    if (showRecentDrawer) Color.White else Color(0xFF262629),
                                )
                                .clickable { showRecentDrawer = !showRecentDrawer }
                                .testTag("search_recent_toggle_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = stringResource(R.string.search_recent),
                                tint = if (showRecentDrawer) Color.Black else LunaTextPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        keyboard?.hide()
                        showRecentDrawer = false
                        onSubmitSearch(query)
                    },
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.White.copy(alpha = 0.55f),
                    unfocusedBorderColor = LunaOutline,
                    focusedContainerColor = Color(0xFF151519),
                    unfocusedContainerColor = Color(0xFF131317),
                    focusedTextColor = LunaTextPrimary,
                    unfocusedTextColor = LunaTextPrimary,
                    cursorColor = LunaIceCyan,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("search_input_field"),
            )

            Spacer(Modifier.height(14.dp))

            if (query.isNotBlank()) {
                // Active Search Filter Chips + Live Results
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(SearchFilter.entries, key = { it.name }) { chipFilter ->
                        val selected = chipFilter == filter
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (selected) LunaIceCyan else LunaSurfaceElevated,
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .border(
                                    1.dp,
                                    if (selected) Color.Transparent else LunaOutline,
                                    RoundedCornerShape(20.dp),
                                )
                                .clickable { onFilterChange(chipFilter) }
                                .testTag("search_filter_${chipFilter.name.lowercase()}"),
                        ) {
                            Text(
                                text = chipFilter.label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (selected) LunaOnIceCyan else LunaTextPrimary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                ActiveSearchResultsList(
                    filter = filter,
                    searchState = searchState,
                    currentTrackId = currentTrackId,
                    bottomContentPadding = bottomContentPadding,
                    onTrackClick = onTrackClick,
                    onCardClick = onCardClick,
                )
            } else if (showRecentDrawer && recentSearches.isNotEmpty()) {
                RecentSearchesList(
                    recentSearches = recentSearches,
                    bottomContentPadding = bottomContentPadding,
                    onSelectRecent = { q ->
                        keyboard?.hide()
                        showRecentDrawer = false
                        onSubmitSearch(q)
                    },
                    onDeleteRecent = onDeleteRecent,
                )
            } else {
                HistorySuggestionsFeed(
                    suggestionsState = suggestionsState,
                    currentTrackId = currentTrackId,
                    bottomContentPadding = bottomContentPadding,
                    getDownloadState = getDownloadState,
                    onTrackClick = onSuggestedTrackClick,
                    onArtistClick = onArtistClick,
                    onDownloadTrack = onDownloadTrack,
                    onAddToPlaylist = onAddToPlaylist,
                    onStartRadio = onStartRadio,
                )
            }
        }
    }
}

@Composable
private fun HistorySuggestionsFeed(
    suggestionsState: SuggestionsUiState,
    currentTrackId: String?,
    bottomContentPadding: Dp,
    getDownloadState: (String) -> Pair<DownloadState, Float>,
    onTrackClick: (Track, List<Track>) -> Unit,
    onArtistClick: (SuggestedArtist) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onStartRadio: (Track) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("suggestions_feed_list"),
        contentPadding = PaddingValues(bottom = bottomContentPadding),
    ) {
        if (suggestionsState.isLoading && suggestionsState.suggestedSongs.isEmpty()) {
            item(key = "suggested_songs_hdr") {
                LunaSectionHeader(title = stringResource(R.string.suggestions_songs))
                Spacer(Modifier.height(10.dp))
            }
            item(key = "suggestions_loading") {
                SkeletonTrackList(rowCount = 6)
            }
        } else if (suggestionsState.suggestedSongs.isNotEmpty()) {
            item(key = "suggested_songs_hdr") {
                LunaSectionHeader(title = stringResource(R.string.suggestions_songs))
                Spacer(Modifier.height(10.dp))
            }
            items(suggestionsState.suggestedSongs, key = { "sug_${it.id}" }) { track ->
                val (dlState, _) = getDownloadState(track.id)
                SuggestedSongCard(
                    track = track,
                    isCurrent = track.id == currentTrackId,
                    downloadState = dlState,
                    onClick = { onTrackClick(track, suggestionsState.suggestedSongs) },
                    onStartRadio = { onStartRadio(track) },
                    onDownloadClick = { onDownloadTrack(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                )
            }
        }

        if (suggestionsState.uniqueArtists.isNotEmpty()) {
            item(key = "unique_artists_sec") {
                Spacer(Modifier.height(22.dp))
                LunaSectionHeader(title = stringResource(R.string.suggestions_unique_artists))
                Spacer(Modifier.height(12.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    items(suggestionsState.uniqueArtists, key = { "u_art_${it.name.lowercase()}" }) { artist ->
                        Column(
                            modifier = Modifier
                                .width(124.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onArtistClick(artist) }
                                .testTag("suggested_artist_${artist.name.lowercase().replace(' ', '_')}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(124.dp)
                                    .clip(CircleShape)
                                    .background(LunaSurfaceElevated)
                                    .border(1.dp, LunaOutline, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                val artistArt = rememberArtworkModel(
                                    mediaId = artist.artistId,
                                    rawUrl = artist.imageUrl,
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
                                    Icon(
                                        imageVector = Icons.Rounded.PersonOutline,
                                        contentDescription = artist.name,
                                        tint = LunaTextSecondary,
                                        modifier = Modifier.size(46.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = artist.name,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                color = LunaTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun SuggestedSongCard(
    track: Track,
    isCurrent: Boolean,
    downloadState: DownloadState,
    onClick: () -> Unit,
    onStartRadio: () -> Unit,
    onDownloadClick: () -> Unit,
    onAddToPlaylist: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp)
            .testTag("suggested_song_${track.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(8.dp))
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
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = LunaIceCyan)
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (isCurrent) LunaIceCyan else LunaTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (track.isExplicit) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(LunaExplicitBadge),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "E",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = LunaTextSecondary,
                        )
                    }
                }
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = LunaTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (track.durationMs > 0L) {
                    Text(
                        text = "• ${formatDuration(track.durationMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = LunaTextSecondary.copy(alpha = 0.75f),
                    )
                }
            }
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.testTag("suggested_song_menu_${track.id}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.cd_more),
                    tint = LunaTextSecondary,
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                modifier = Modifier.background(LunaSurface),
            ) {
                DropdownMenuItem(
                    text = { Text("Play", color = LunaTextPrimary) },
                    leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = LunaTextPrimary) },
                    onClick = {
                        menuExpanded = false
                        onClick()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Start Radio", color = LunaTextPrimary) },
                    leadingIcon = { Icon(Icons.Rounded.Podcasts, contentDescription = null, tint = LunaTextPrimary) },
                    onClick = {
                        menuExpanded = false
                        onStartRadio()
                    },
                )
                val canDownload = downloadState == DownloadState.NOT_DOWNLOADED ||
                    downloadState == DownloadState.FAILED
                DropdownMenuItem(
                    text = {
                        Text(
                            text = when (downloadState) {
                                DownloadState.DOWNLOADED -> "Saved offline"
                                DownloadState.DOWNLOADING -> "Downloading…"
                                else -> "Download M4A"
                            },
                            color = if (canDownload) LunaTextPrimary else LunaTextSecondary,
                        )
                    },
                    enabled = canDownload,
                    leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null, tint = if (canDownload) LunaTextPrimary else LunaTextSecondary) },
                    onClick = {
                        menuExpanded = false
                        if (canDownload) onDownloadClick()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Add to Playlist", color = LunaTextPrimary) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, tint = LunaTextPrimary) },
                    onClick = {
                        menuExpanded = false
                        onAddToPlaylist()
                    },
                )
            }
        }
    }
}

@Composable
private fun RecentSearchesList(
    recentSearches: List<RecentSearchEntity>,
    bottomContentPadding: Dp,
    onSelectRecent: (String) -> Unit,
    onDeleteRecent: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomContentPadding),
    ) {
        item(key = "recent_header") {
            LunaSectionHeader(title = stringResource(R.string.search_recent))
            Spacer(Modifier.height(6.dp))
        }
        items(recentSearches, key = { "rec_${it.query}" }) { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectRecent(item.query) }
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(LunaSurfaceElevated),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = LunaTextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = item.query,
                    style = MaterialTheme.typography.bodyLarge,
                    color = LunaTextPrimary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onDeleteRecent(item.query) }) {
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
}

@Composable
private fun ActiveSearchResultsList(
    filter: SearchFilter,
    searchState: SearchUiState,
    currentTrackId: String?,
    bottomContentPadding: Dp,
    onTrackClick: (Track, List<Track>) -> Unit,
    onCardClick: (CardItem, List<CardItem>) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomContentPadding),
    ) {
        when (searchState) {
            is SearchUiState.Idle -> Unit
            is SearchUiState.Loading -> {
                item(key = "search_loading") {
                    SearchResultsSkeleton(filter = filter)
                }
            }
            is SearchUiState.Error -> {
                item(key = "search_error") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = searchState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = LunaTextSecondary,
                        )
                    }
                }
            }
            is SearchUiState.Success -> {
                val res = searchState.results
                if (res.isEmpty) {
                    item(key = "search_no_results") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 56.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.search_no_results),
                                style = MaterialTheme.typography.bodyMedium,
                                color = LunaTextSecondary,
                            )
                        }
                    }
                } else {
                    if (res.songs.isNotEmpty()) {
                        item(key = "res_songs_hdr") {
                            Spacer(Modifier.height(8.dp))
                            LunaSectionHeader(title = stringResource(R.string.search_songs))
                        }
                        items(res.songs, key = { "song_${it.id}" }) { track ->
                            TrackListRow(
                                track = track,
                                isCurrent = track.id == currentTrackId,
                                onClick = { onTrackClick(track, res.songs) },
                            )
                        }
                    }
                    if (res.videos.isNotEmpty()) {
                        item(key = "res_videos_hdr") {
                            Spacer(Modifier.height(14.dp))
                            LunaSectionHeader(title = stringResource(R.string.search_videos))
                        }
                        items(res.videos, key = { "vid_${it.id}" }) { track ->
                            TrackListRow(
                                track = track,
                                isCurrent = track.id == currentTrackId,
                                onClick = { onTrackClick(track, res.videos) },
                            )
                        }
                    }
                    if (res.artists.isNotEmpty()) {
                        item(key = "res_artists_sec") {
                            Spacer(Modifier.height(18.dp))
                            LunaSectionHeader(title = stringResource(R.string.search_artists))
                            Spacer(Modifier.height(8.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(res.artists, key = { "art_${it.id}" }) { artist ->
                                    SquareMediaCard(
                                        item = artist,
                                        style = SectionStyle.ARTIST_CIRCLE,
                                        onClick = { onCardClick(artist, res.artists) },
                                    )
                                }
                            }
                        }
                    }
                    if (res.albums.isNotEmpty()) {
                        item(key = "res_albums_sec") {
                            Spacer(Modifier.height(22.dp))
                            LunaSectionHeader(title = stringResource(R.string.search_albums))
                            Spacer(Modifier.height(8.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(res.albums, key = { "alb_${it.id}" }) { album ->
                                    SquareMediaCard(
                                        item = album,
                                        style = SectionStyle.STANDARD_SQUARE,
                                        onClick = { onCardClick(album, res.albums) },
                                    )
                                }
                            }
                        }
                    }
                    if (res.playlists.isNotEmpty()) {
                        item(key = "res_playlists_sec") {
                            Spacer(Modifier.height(22.dp))
                            LunaSectionHeader(title = stringResource(R.string.search_playlists))
                            Spacer(Modifier.height(8.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(res.playlists, key = { "pl_${it.id}" }) { pl ->
                                    SquareMediaCard(
                                        item = pl,
                                        style = SectionStyle.MIX_BADGE,
                                        onClick = { onCardClick(pl, res.playlists) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
