package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.example.R
import com.example.data.model.ArtistPageData
import com.example.data.model.CardItem
import com.example.data.model.Track
import com.example.ui.ArtistPageUiState
import com.example.ui.components.ArtistProfileSkeleton
import com.example.ui.components.SoftBlurTransformation
import com.example.ui.components.clampColorLuminance
import com.example.ui.components.rememberArtworkModel
import com.example.ui.components.rememberArtworkPalette
import com.example.ui.theme.LunaObsidian
import com.example.ui.theme.LunaSurface
import com.example.ui.theme.LunaSurfaceElevated
import com.example.ui.theme.LunaTextPrimary
import com.example.ui.theme.LunaTextSecondary
import com.example.ui.theme.PlusJakartaSansFontFamily

private val ArtistHeroSoftBlur = SoftBlurTransformation(radius = 2, passes = 2, targetSize = 160)

@Composable
fun ArtistProfileScreen(
    state: ArtistPageUiState,
    currentTrackId: String?,
    isSubscribed: Boolean,
    bottomContentPadding: Dp,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onShuffleTracks: (List<Track>) -> Unit,
    onStartRadio: (ArtistPageData) -> Unit,
    onToggleSubscribe: (ArtistPageData) -> Unit,
    onOpenCard: (CardItem) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    when (state) {
        is ArtistPageUiState.Loading -> {
            ArtistProfileSkeleton(
                bottomContentPadding = bottomContentPadding,
                onClose = onClose,
                modifier = modifier,
            )
        }

        is ArtistPageUiState.Error -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(LunaObsidian),
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("artist_back_button"),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f)),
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
                        text = state.fallbackTitle.ifBlank { "Artist" },
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = PlusJakartaSansFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = LunaTextPrimary,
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
                        modifier = Modifier.testTag("artist_retry_button"),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.artist_retry))
                    }
                }
            }
        }

        is ArtistPageUiState.Loaded -> {
            ArtistProfileLoadedContent(
                data = state.data,
                currentTrackId = currentTrackId,
                isSubscribed = isSubscribed,
                bottomContentPadding = bottomContentPadding,
                onClose = onClose,
                onPlayTrack = onPlayTrack,
                onShuffleTracks = onShuffleTracks,
                onStartRadio = onStartRadio,
                onToggleSubscribe = onToggleSubscribe,
                onOpenCard = onOpenCard,
                onDownloadTrack = onDownloadTrack,
                onAddToPlaylist = onAddToPlaylist,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun ArtistProfileLoadedContent(
    data: ArtistPageData,
    currentTrackId: String?,
    isSubscribed: Boolean,
    bottomContentPadding: Dp,
    onClose: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onShuffleTracks: (List<Track>) -> Unit,
    onStartRadio: (ArtistPageData) -> Unit,
    onToggleSubscribe: (ArtistPageData) -> Unit,
    onOpenCard: (CardItem) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var showAllTopSongs by remember(data.id) { mutableStateOf(false) }
    var showAboutDialog by remember(data.id) { mutableStateOf(false) }

    val heroImageModel = rememberArtworkModel(
        mediaId = null,
        rawUrl = data.heroImageUrl,
        allowOfflineLookup = false,
        highRes = true,
    )
    val artistPalette = rememberArtworkPalette(heroImageModel)

    val targetBgMain = remember(artistPalette) {
        clampColorLuminance(
            lerp(artistPalette.mid, Color(0xFF24201E), 0.34f),
            maxLuminance = 0.11f,
            anchor = Color(0xFF1F1F23),
        )
    }
    val targetBgBottom = remember(artistPalette, targetBgMain) {
        clampColorLuminance(
            lerp(artistPalette.bottom, targetBgMain, 0.45f),
            maxLuminance = 0.08f,
            anchor = Color(0xFF1A1A1E),
        )
    }
    val targetPlayButtonBg = remember(artistPalette) {
        clampColorLuminance(
            lerp(artistPalette.mid, artistPalette.accent, 0.32f),
            maxLuminance = 0.24f,
            anchor = Color(0xFF3E342D),
        )
    }
    val bgMain by animateColorAsState(
        targetValue = targetBgMain,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "artist_bg_main",
    )
    val bgBottom by animateColorAsState(
        targetValue = targetBgBottom,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "artist_bg_bottom",
    )
    val playButtonBg by animateColorAsState(
        targetValue = targetPlayButtonBg,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "artist_play_btn_bg",
    )

    val displayedSongs = remember(data.topSongs, showAllTopSongs) {
        if (showAllTopSongs) data.topSongs else data.topSongs.take(5)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to bgMain,
                        0.48f to bgMain,
                        0.78f to lerp(bgMain, bgBottom, 0.6f),
                        1.0f to bgBottom,
                    ),
                ),
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        val heroHeight = (maxHeight * 0.43f)
            .coerceAtMost(maxWidth * 0.94f)
            .coerceIn(320.dp, 390.dp)
        var heroLoadFailed by remember(heroImageModel) { mutableStateOf(false) }
        val heroAlignment = remember { BiasAlignment(0f, -0.22f) }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("artist_profile_list"),
            contentPadding = PaddingValues(bottom = bottomContentPadding),
        ) {
            // 1. Full-bleed artist hero with name, stats pills, and action row
            item(key = "artist_hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(heroHeight + 74.dp),
                ) {
                    // Full-bleed portrait photo with smooth blurred dissolve into bgMain
                    val tintSoft = lerp(artistPalette.secondary, bgMain, 0.45f)
                    val tintDeep = lerp(tintSoft, bgMain, 0.42f)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(heroHeight),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (heroImageModel.isNotBlank() && !heroLoadFailed) {
                            // Layer 0: Subtle ambient portrait color bloom sitting behind the dissolving edge
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colorStops = arrayOf(
                                                0.0f to Color.Transparent,
                                                0.52f to Color.Transparent,
                                                0.76f to tintSoft.copy(alpha = 0.24f),
                                                0.90f to tintDeep.copy(alpha = 0.16f),
                                                1.0f to Color.Transparent,
                                            ),
                                        ),
                                    ),
                            )

                            // Layer 1A: Blurred portrait underneath (35% reduced blur at bottom edge, fading smoothly to transparent at heroHeight)
                            val heroBlurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                Modifier.blur(radius = 4.9.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                            } else {
                                Modifier
                            }
                            val blurRequest = remember(heroImageModel) {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    ImageRequest.Builder(context)
                                        .data(heroImageModel)
                                        .crossfade(false)
                                        .build()
                                } else {
                                    ImageRequest.Builder(context)
                                        .data(heroImageModel)
                                        .memoryCacheKey("luna_artist_hero_blur_v3_$heroImageModel")
                                        .size(160, 160)
                                        .precision(Precision.EXACT)
                                        .allowHardware(false)
                                        .transformations(ArtistHeroSoftBlur)
                                        .crossfade(false)
                                        .build()
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clipToBounds()
                                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                    .drawWithContent {
                                        drawContent()
                                        drawRect(
                                            brush = Brush.verticalGradient(
                                                colorStops = arrayOf(
                                                    0.0f to Color.Transparent,
                                                    0.56f to Color.Transparent,
                                                    0.67f to Color.Black,
                                                    0.76f to Color.Black.copy(alpha = 0.85f),
                                                    0.85f to Color.Black.copy(alpha = 0.50f),
                                                    0.92f to Color.Black.copy(alpha = 0.18f),
                                                    0.97f to Color.Black.copy(alpha = 0.04f),
                                                    1.0f to Color.Transparent,
                                                ),
                                            ),
                                            blendMode = BlendMode.DstIn,
                                        )
                                    },
                            ) {
                                AsyncImage(
                                    model = blurRequest,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    alignment = heroAlignment,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(heroBlurModifier),
                                )
                            }

                            // Layer 1B: Crisp portrait on top progressively dissolving into Layer 1A's blur and bgMain
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clipToBounds()
                                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                    .drawWithContent {
                                        drawContent()
                                        drawRect(
                                            brush = Brush.verticalGradient(
                                                colorStops = arrayOf(
                                                    0.0f to Color.Black,
                                                    0.67f to Color.Black,
                                                    0.76f to Color.Black.copy(alpha = 0.68f),
                                                    0.85f to Color.Black.copy(alpha = 0.28f),
                                                    0.91f to Color.Black.copy(alpha = 0.07f),
                                                    0.95f to Color.Transparent,
                                                ),
                                            ),
                                            blendMode = BlendMode.DstIn,
                                        )
                                    },
                            ) {
                                AsyncImage(
                                    model = heroImageModel,
                                    contentDescription = data.name,
                                    contentScale = ContentScale.Crop,
                                    alignment = heroAlignment,
                                    onSuccess = {
                                        heroLoadFailed = false
                                    },
                                    onError = {
                                        heroLoadFailed = true
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(LunaSurfaceElevated),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = LunaTextSecondary,
                                    modifier = Modifier.size(96.dp),
                                )
                            }
                        }

                        // Layer 2: Soft top scrim + seamless fade into exact page background bgMain (zero cutoff line)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.0f to bgMain.copy(alpha = 0.34f),
                                            0.20f to Color.Transparent,
                                            0.50f to Color.Transparent,
                                            0.64f to bgMain.copy(alpha = 0.16f),
                                            0.76f to bgMain.copy(alpha = 0.48f),
                                            0.87f to bgMain.copy(alpha = 0.78f),
                                            0.95f to bgMain.copy(alpha = 0.94f),
                                            1.0f to bgMain,
                                        ),
                                    ),
                                ),
                        )
                    }

                    // Centered artist name, stat pills, and action button row
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = data.name,
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontFamily = PlusJakartaSansFontFamily,
                                fontSize = 33.sp,
                                fontWeight = FontWeight.Bold,
                                shadow = Shadow(
                                    color = Color.Black.copy(alpha = 0.45f),
                                    blurRadius = 10f,
                                ),
                            ),
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("artist_hero_name"),
                        )

                        Spacer(Modifier.height(10.dp))

                        // Stat pills row (real metrics from NewPipeExtractor & InnerTube)
                        val statPills = remember(data) {
                            buildList {
                                if (data.monthlyListenersLabel.isNotBlank()) {
                                    add(Icons.Rounded.Hearing to data.monthlyListenersLabel)
                                }
                                if (data.subscribersLabel.isNotBlank()) {
                                    add(Icons.Rounded.GroupAdd to data.subscribersLabel)
                                }
                                if (data.songsCountLabel.isNotBlank()) {
                                    add(Icons.Rounded.MusicNote to data.songsCountLabel)
                                }
                                if (data.albumsCountLabel.isNotBlank()) {
                                    add(Icons.Rounded.Album to data.albumsCountLabel)
                                }
                            }
                        }
                        if (statPills.isNotEmpty()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                statPills.forEach { (icon, value) ->
                                    ArtistStatPill(icon = icon, label = value)
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                        } else {
                            Spacer(Modifier.height(10.dp))
                        }

                        // Action row: Shuffle | wide Play | Subscribe (+) | Radio
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ArtistRoundActionButton(
                                icon = Icons.Rounded.Shuffle,
                                contentDescription = stringResource(R.string.artist_shuffle),
                                onClick = {
                                    if (data.topSongs.isNotEmpty()) {
                                        onShuffleTracks(data.topSongs)
                                    } else if (data.videos.isNotEmpty()) {
                                        onShuffleTracks(data.videos)
                                    }
                                },
                                testTag = "artist_shuffle_button",
                            )

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .clip(RoundedCornerShape(27.dp))
                                    .background(playButtonBg)
                                    .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(27.dp))
                                    .clickable {
                                        val first = data.topSongs.firstOrNull() ?: data.videos.firstOrNull()
                                        if (first != null) {
                                            val queue = if (data.topSongs.isNotEmpty()) data.topSongs else data.videos
                                            onPlayTrack(first, queue)
                                        }
                                    }
                                    .testTag("artist_play_button"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.artist_play),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp,
                                        ),
                                        color = Color.White,
                                    )
                                }
                            }

                            ArtistRoundActionButton(
                                icon = if (isSubscribed) Icons.Rounded.Check else Icons.Rounded.Add,
                                contentDescription = stringResource(
                                    if (isSubscribed) R.string.artist_following else R.string.artist_follow,
                                ),
                                highlighted = isSubscribed,
                                onClick = { onToggleSubscribe(data) },
                                testTag = "artist_subscribe_button",
                            )

                            ArtistRoundActionButton(
                                icon = Icons.Rounded.Podcasts,
                                contentDescription = stringResource(R.string.artist_radio),
                                onClick = { onStartRadio(data) },
                                testTag = "artist_radio_button",
                            )
                        }
                    }

                    // Non-sticky back button at top-left of hero portrait
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.28f))
                            .clickable(onClick = onClose)
                            .testTag("artist_back_button"),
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
            }

            // 2. Highlight cards row: New release + About peek card
            if (data.newRelease != null || data.description.isNotBlank()) {
                item(key = "artist_highlight_row") {
                    Spacer(Modifier.height(22.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        data.newRelease?.let { release ->
                            item(key = "highlight_new_release") {
                                ArtistNewReleaseCard(
                                    release = release,
                                    artistName = data.name,
                                    onClick = { onOpenCard(release) },
                                )
                            }
                        }
                        if (data.description.isNotBlank()) {
                            item(key = "highlight_about") {
                                ArtistAboutPeekCard(
                                    description = data.description,
                                    onClick = { showAboutDialog = true },
                                )
                            }
                        }
                    }
                }
            }

            // 3. Top songs list
            if (data.topSongs.isNotEmpty()) {
                item(key = "header_top_songs") {
                    Spacer(Modifier.height(26.dp))
                    ArtistSectionHeader(
                        title = stringResource(R.string.artist_top_songs),
                        showChevron = data.topSongs.size > 5,
                        onClick = {
                            if (data.topSongs.size > 5) {
                                showAllTopSongs = !showAllTopSongs
                            }
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                }

                itemsIndexed(
                    items = displayedSongs,
                    key = { _, track -> "artist_song_${track.id}" },
                ) { _, track ->
                    ArtistTopSongRow(
                        track = track,
                        isCurrent = track.id == currentTrackId,
                        onClick = { onPlayTrack(track, data.topSongs) },
                        onDownloadClick = { onDownloadTrack(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                    )
                }

                if (data.topSongs.size > 5) {
                    item(key = "top_songs_show_all") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(Color.White.copy(alpha = 0.10f))
                                    .border(0.9.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
                                    .clickable { showAllTopSongs = !showAllTopSongs }
                                    .padding(horizontal = 18.dp, vertical = 10.dp)
                                    .testTag("artist_top_songs_show_all_button"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(
                                        if (showAllTopSongs) {
                                            R.string.artist_show_less_songs
                                        } else {
                                            R.string.artist_show_all_songs
                                        },
                                    ),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
            }

            // 4. Albums carousel
            if (data.albums.isNotEmpty()) {
                item(key = "section_albums") {
                    Spacer(Modifier.height(28.dp))
                    ArtistSectionHeader(
                        title = stringResource(R.string.artist_albums),
                        showChevron = true,
                    )
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(data.albums, key = { "album_${it.id}" }) { album ->
                            ArtistReleaseCard(
                                item = album,
                                onClick = { onOpenCard(album) },
                            )
                        }
                    }
                }
            }

            // 5. Singles & EPs carousel
            if (data.singlesAndEps.isNotEmpty()) {
                item(key = "section_singles") {
                    Spacer(Modifier.height(28.dp))
                    ArtistSectionHeader(
                        title = stringResource(R.string.artist_singles_eps),
                        showChevron = true,
                    )
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(data.singlesAndEps, key = { "single_${it.id}" }) { single ->
                            ArtistReleaseCard(
                                item = single,
                                onClick = { onOpenCard(single) },
                            )
                        }
                    }
                }
            }

            // 6. Videos carousel
            if (data.videos.isNotEmpty()) {
                item(key = "section_videos") {
                    Spacer(Modifier.height(28.dp))
                    ArtistSectionHeader(
                        title = stringResource(R.string.artist_videos),
                        showChevron = true,
                    )
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(data.videos, key = { "video_${it.id}" }) { video ->
                            ArtistVideoCard(
                                track = video,
                                onClick = { onPlayTrack(video, data.videos) },
                            )
                        }
                    }
                }
            }

        }
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            containerColor = LunaSurface,
            title = {
                Text(
                    text = data.name,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = LunaTextPrimary,
                )
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = data.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LunaTextSecondary,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text(stringResource(R.string.artist_close), color = Color.White)
                }
            },
        )
    }
}

@Composable
private fun ArtistStatPill(
    icon: ImageVector,
    label: String,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .border(0.75.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(18.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.90f),
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = Color.White,
            maxLines = 1,
        )
    }
}

@Composable
private fun ArtistRoundActionButton(
    icon: ImageVector,
    contentDescription: String,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    testTag: String,
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(54.dp)
            .clip(CircleShape)
            .background(
                if (highlighted) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.28f),
            )
            .border(
                width = 0.8.dp,
                color = if (highlighted) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.12f),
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
private fun ArtistNewReleaseCard(
    release: CardItem,
    artistName: String,
    onClick: () -> Unit,
) {
    val artModel = rememberArtworkModel(mediaId = null, rawUrl = release.thumbnailUrl, highRes = false)
    val subLine = remember(release.subtitle, artistName) {
        val yearToken = Regex("""\b(19|20)\d{2}\b""").find(release.subtitle)?.value
        if (yearToken != null) "$artistName • $yearToken" else artistName
    }
    Row(
        modifier = Modifier
            .width(308.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.9.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(12.dp)
            .testTag("artist_new_release_card"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(LunaSurfaceElevated),
            contentAlignment = Alignment.Center,
        ) {
            if (artModel.isNotBlank()) {
                AsyncImage(
                    model = artModel,
                    contentDescription = release.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(Icons.Rounded.Album, contentDescription = null, tint = LunaTextSecondary)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.artist_new_releases),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = LunaTextSecondary,
                maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = release.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subLine,
                style = MaterialTheme.typography.bodySmall,
                color = LunaTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = stringResource(R.string.cd_play),
                tint = LunaObsidian,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun ArtistAboutPeekCard(
    description: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(236.dp)
            .height(88.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.9.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag("artist_about_card"),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.artist_about),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            maxLines = 1,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = LunaTextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ArtistSectionHeader(
    title: String,
    showChevron: Boolean,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = Color.White,
        )
        if (showChevron) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun ArtistTopSongRow(
    track: Track,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onDownloadClick: () -> Unit,
    onAddToPlaylist: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val artworkModel = rememberArtworkModel(mediaId = track.id, rawUrl = track.thumbnailUrl)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 6.dp, top = 7.dp, bottom = 7.dp)
            .testTag("artist_song_row_${track.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(LunaSurfaceElevated),
            contentAlignment = Alignment.Center,
        ) {
            if (artworkModel.isNotBlank()) {
                AsyncImage(
                    model = artworkModel,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = LunaTextSecondary)
            }
        }

        Spacer(Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = if (isCurrent) Color.White else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (track.isExplicit) {
                    ExplicitBadgeBox()
                }
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = LunaTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.testTag("artist_song_more_${track.id}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.cd_more),
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp),
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = LunaSurface,
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.cd_play), color = LunaTextPrimary) },
                    onClick = {
                        menuExpanded = false
                        onClick()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.cd_download), color = LunaTextPrimary) },
                    onClick = {
                        menuExpanded = false
                        onDownloadClick()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Add to playlist", color = LunaTextPrimary) },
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
private fun ArtistReleaseCard(
    item: CardItem,
    onClick: () -> Unit,
) {
    val artModel = rememberArtworkModel(mediaId = null, rawUrl = item.thumbnailUrl, highRes = false)
    val yearText = remember(item.subtitle) {
        Regex("""\b(19|20)\d{2}\b""").find(item.subtitle)?.value ?: item.subtitle.split("•").lastOrNull()?.trim().orEmpty()
    }
    Column(
        modifier = Modifier
            .width(166.dp)
            .clickable(onClick = onClick)
            .testTag("artist_release_card_${item.id}"),
    ) {
        Box(
            modifier = Modifier
                .size(166.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(LunaSurfaceElevated),
        ) {
            if (artModel.isNotBlank()) {
                AsyncImage(
                    model = artModel,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Album,
                    contentDescription = null,
                    tint = LunaTextSecondary,
                    modifier = Modifier
                        .size(44.dp)
                        .align(Alignment.Center),
                )
            }

            // Bottom-right circular dark Play button matching Screenshot 2
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.62f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (item.isExplicit || yearText.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (item.isExplicit) {
                    ExplicitBadgeBox()
                }
                if (yearText.isNotBlank()) {
                    Text(
                        text = yearText,
                        style = MaterialTheme.typography.bodySmall,
                        color = LunaTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ArtistVideoCard(
    track: Track,
    onClick: () -> Unit,
) {
    val thumbModel = rememberArtworkModel(mediaId = track.id, rawUrl = track.thumbnailUrl)
    Column(
        modifier = Modifier
            .width(214.dp)
            .clickable(onClick = onClick)
            .testTag("artist_video_card_${track.id}"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(LunaSurfaceElevated)
                .border(0.8.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp)),
        ) {
            if (thumbModel.isNotBlank()) {
                AsyncImage(
                    model = thumbModel,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.60f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ExplicitBadgeBox() {
    Box(
        modifier = Modifier
            .size(15.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(Color.White.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "E",
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 9.sp,
                lineHeight = 9.sp,
                fontWeight = FontWeight.Bold,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
            color = Color.White,
        )
    }
}
