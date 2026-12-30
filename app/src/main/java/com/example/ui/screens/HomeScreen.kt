package com.example.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import kotlin.math.abs
import kotlin.math.floor
import com.example.R
import com.example.data.local.HistoryEntryEntity
import com.example.data.model.CardItem
import com.example.data.model.CardType
import com.example.data.model.HeroSpotlight
import com.example.data.model.Track
import com.example.data.network.InnerTubeClient
import com.example.ui.HomeFeedState
import com.example.ui.components.HeroSpotlightSkeleton
import com.example.ui.components.HomeFeedSkeleton
import com.example.ui.components.LunaSectionHeader
import com.example.ui.components.SoftBlurTransformation
import com.example.ui.components.SquareMediaCard
import com.example.ui.components.StarfieldOverlay
import com.example.ui.components.rememberArtworkModel
import com.example.ui.components.rememberArtworkPalette
import com.example.ui.theme.LunaIceCyan
import com.example.ui.theme.LunaObsidian
import com.example.ui.theme.LunaOnIceCyan
import com.example.ui.theme.LunaOutline
import com.example.ui.theme.LunaSurfaceElevated
import com.example.ui.theme.LunaTextPrimary
import com.example.ui.theme.LunaTextSecondary
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    displayName: String?,
    heroSpotlights: List<HeroSpotlight>,
    history: List<HistoryEntryEntity>,
    homeFeedState: HomeFeedState,
    isOffline: Boolean,
    bottomContentPadding: Dp,
    onProfileClick: () -> Unit,
    onHeroClick: (HeroSpotlight) -> Unit,
    onHistoryTrackClick: (Track) -> Unit,
    onCardClick: (CardItem, List<CardItem>) -> Unit,
    onRetry: () -> Unit,
    onScrollDirectionChange: (hideBottomNav: Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()

    LaunchedEffect(listState) {
        var prevIndex = listState.firstVisibleItemIndex
        var prevOffset = listState.firstVisibleItemScrollOffset
        var currentlyHidden = false
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                if (index == 0 && offset < 24) {
                    if (currentlyHidden) {
                        currentlyHidden = false
                        onScrollDirectionChange(false)
                    }
                } else {
                    val scrollingDown = index > prevIndex || (index == prevIndex && offset > prevOffset + 10)
                    val scrollingUp = index < prevIndex || (index == prevIndex && offset < prevOffset - 10)
                    if (scrollingDown && !currentlyHidden) {
                        currentlyHidden = true
                        onScrollDirectionChange(true)
                    } else if (scrollingUp && currentlyHidden) {
                        currentlyHidden = false
                        onScrollDirectionChange(false)
                    }
                }
                prevIndex = index
                prevOffset = offset
            }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(LunaObsidian),
    ) {
        val heroHeight = (maxHeight * 0.572f).coerceIn(440.dp, 594.dp)

        // Subtle ambient swinging white dots across the entire obsidian Home page
        StarfieldOverlay(dotCount = 42, maxAlpha = 0.55f, seed = 2026, speedMultiplier = 1.15f)

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("home_feed_list"),
            contentPadding = PaddingValues(bottom = bottomContentPadding),
        ) {
            val effectiveOffline = isOffline || homeFeedState is HomeFeedState.Error
            val isLoadingOnline = homeFeedState is HomeFeedState.Loading && !effectiveOffline

            if (isLoadingOnline) {
                item(key = "home_loading") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HeroSpotlightSkeleton(heroHeight = heroHeight)
                        HomeFeedSkeleton()
                    }
                }
            } else {
                // 1. Keep hero spotlight visible in both online and offline modes whenever spotlights exist.
                item(key = "hero_section") {
                    if (heroSpotlights.isNotEmpty()) {
                        HomeHeroBanner(
                            heroHeight = heroHeight,
                            spotlights = heroSpotlights,
                            displayName = displayName,
                            onProfileClick = onProfileClick,
                            onHeroClick = onHeroClick,
                        )
                    } else {
                        HomeTopBar(
                            displayName = displayName,
                            onProfileClick = onProfileClick,
                        )
                    }
                }
            }

            // 2. Remote YouTube Music InnerTube sections (no Keep listening / history playlists on Home)
            when (homeFeedState) {
                is HomeFeedState.Loading -> {
                    if (effectiveOffline) {
                        item(key = "home_loading") {
                            HomeFeedSkeleton()
                        }
                    }
                }

                is HomeFeedState.Error -> {
                    item(key = "home_error") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = LunaSurfaceElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 24.dp)
                                .border(1.dp, LunaOutline, RoundedCornerShape(20.dp)),
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "Couldn't load YouTube Music feed",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = LunaTextPrimary,
                                )
                                Text(
                                    text = homeFeedState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LunaTextSecondary,
                                )
                                Button(
                                    onClick = onRetry,
                                    shape = RoundedCornerShape(20.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = LunaIceCyan,
                                        contentColor = LunaOnIceCyan,
                                    ),
                                    modifier = Modifier.testTag("home_retry_button"),
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Retry")
                                }
                            }
                        }
                    }
                }

                is HomeFeedState.Success -> {
                    val filteredSections = homeFeedState.sections
                        .filterNot { sec -> InnerTubeClient.isBannedHomeSection(sec.title) }
                        .mapNotNull { sec ->
                            val cleanItems = sec.items.filterNot { item ->
                                InnerTubeClient.isBannedHomeItem(item)
                            }
                            if (cleanItems.isEmpty()) null else sec.copy(items = cleanItems)
                        }
                        .distinctBy { InnerTubeClient.canonicalHomeSectionKey(it.title) }
                    itemsIndexed(filteredSections, key = { _, it -> it.id }) { index, section ->
                        Spacer(Modifier.height(if (index == 0) 6.dp else 30.dp))
                        LunaSectionHeader(
                            title = section.title,
                            showChevron = true,
                        )
                        Spacer(Modifier.height(10.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(section.items, key = { "${section.id}_${it.id}" }) { item ->
                                SquareMediaCard(
                                    item = item,
                                    style = section.style,
                                    onClick = { onCardClick(item, section.items) },
                                )
                            }
                        }
                    }
                }
            }

            item(key = "home_bottom_spacer") {
                Spacer(Modifier.height(20.dp))
            }
        }

        val isShowingCachedHome = (homeFeedState as? HomeFeedState.Success)?.isFromCache == true
        AnimatedVisibility(
            visible = isOffline || isShowingCachedHome,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 56.dp, start = 16.dp, end = 16.dp)
                .zIndex(10f),
        ) {
            OfflineModeBanner(
                isOffline = isOffline,
                hasCachedFeed = homeFeedState is HomeFeedState.Success,
                onRetry = onRetry,
            )
        }
    }
}

private val HeroBottomSoftBlur = SoftBlurTransformation(radius = 1, passes = 1, targetSize = 256)

@Composable
private fun HomeHeroBanner(
    heroHeight: Dp,
    spotlights: List<HeroSpotlight>,
    displayName: String?,
    onProfileClick: () -> Unit,
    onHeroClick: (HeroSpotlight) -> Unit,
) {
    val pageCount = spotlights.size.coerceAtLeast(1)
    val virtualCount = if (pageCount > 1) pageCount * 200 else 1
    val initialVirtualPage = if (pageCount > 1) pageCount * 100 else 0
    val pagerState = rememberPagerState(
        initialPage = initialVirtualPage,
        pageCount = { virtualCount },
    )
    val context = LocalContext.current

    // Reset pager position cleanly when spotlight count or active Now Playing track changes
    val firstSpotlightId = spotlights.firstOrNull()?.id
    LaunchedEffect(pageCount, firstSpotlightId) {
        val target = if (pageCount > 1) pageCount * 100 else 0
        if (pagerState.currentPage != target) {
            pagerState.scrollToPage(target)
        }
    }

    // Smooth auto-scroll animation that always advances forward without wrap-around flicker
    LaunchedEffect(pageCount) {
        if (pageCount > 1) {
            while (true) {
                delay(5200L)
                val next = if (pagerState.currentPage + 1 < virtualCount) {
                    pagerState.currentPage + 1
                } else {
                    pageCount * 100
                }
                pagerState.animateScrollToPage(
                    page = next,
                    animationSpec = tween(
                        durationMillis = 1300,
                        easing = FastOutSlowInEasing,
                    ),
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heroHeight)
            .clipToBounds(),
    ) {
        if (spotlights.isNotEmpty()) {
            val pagePosition = pagerState.currentPage + pagerState.currentPageOffsetFraction
            val floorPage = floor(pagePosition).toInt()
            val baseIndex = ((floorPage % pageCount) + pageCount) % pageCount
            val nextIndex = (baseIndex + 1) % pageCount
            val rawFrac = (pagePosition - floorPage).coerceIn(0f, 1f)
            val easedBlend = rawFrac * rawFrac * (3f - 2f * rawFrac)

            // Extract and smoothly animate the active hero artwork's palette so the bottom fade mixes its colors into the background
            val activeSpotlightIndex = ((pagerState.currentPage % pageCount) + pageCount) % pageCount
            val activeSpotlight = spotlights[activeSpotlightIndex]
            val activeIsArtist = activeSpotlight.type == CardType.ARTIST ||
                activeSpotlight.id.startsWith("last_artist_")
            val activeHeroArtwork = rememberArtworkModel(
                mediaId = if (activeIsArtist) null else activeSpotlight.track?.id,
                rawUrl = activeSpotlight.imageUrl,
                allowOfflineLookup = false,
                highRes = activeIsArtist,
            )
            val activeHeroPalette = rememberArtworkPalette(activeHeroArtwork)
            val animatedMid by animateColorAsState(
                targetValue = activeHeroPalette.mid,
                animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
                label = "hero_fade_mid",
            )
            val animatedSecondary by animateColorAsState(
                targetValue = activeHeroPalette.secondary,
                animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
                label = "hero_fade_secondary",
            )
            val animatedBottom by animateColorAsState(
                targetValue = activeHeroPalette.bottom,
                animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
                label = "hero_fade_bottom",
            )

            val tintSoft = lerp(animatedSecondary, LunaObsidian, 0.58f)

            // Layer 0: Very subtle atmospheric tint inside the dissolve zone, fading to transparent before the edge
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.52f to Color.Transparent,
                                0.66f to tintSoft.copy(alpha = 0.06f),
                                0.78f to tintSoft.copy(alpha = 0.04f),
                                0.88f to tintSoft.copy(alpha = 0.01f),
                                0.95f to Color.Transparent,
                                1.0f to Color.Transparent,
                            ),
                        ),
                    ),
            )

            // Unified hero media layer (blurred tail + crisp upper hero) dissolved smoothly via one quintic smootherstep mask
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
                                    0.00f to Color.Black,
                                    0.42f to Color.Black,
                                    0.48f to Color.Black.copy(alpha = 0.99f),
                                    0.54f to Color.Black.copy(alpha = 0.935f),
                                    0.60f to Color.Black.copy(alpha = 0.818f),
                                    0.66f to Color.Black.copy(alpha = 0.654f),
                                    0.72f to Color.Black.copy(alpha = 0.466f),
                                    0.78f to Color.Black.copy(alpha = 0.285f),
                                    0.84f to Color.Black.copy(alpha = 0.140f),
                                    0.89f to Color.Black.copy(alpha = 0.062f),
                                    0.93f to Color.Black.copy(alpha = 0.022f),
                                    0.96f to Color.Black.copy(alpha = 0.005f),
                                    0.985f to Color.Transparent,
                                    1.00f to Color.Transparent,
                                ),
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            ) {
            // Layer 1A: Soft blurred artwork gently fading in behind the lower hero dissolve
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
                                    0.00f to Color.Transparent,
                                    0.32f to Color.Transparent,
                                    0.42f to Color.Black.copy(alpha = 0.35f),
                                    0.52f to Color.Black.copy(alpha = 0.82f),
                                    0.60f to Color.Black,
                                    1.00f to Color.Black,
                                ),
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            ) {
                val heroBlurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Modifier.blur(radius = 2.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                } else {
                    Modifier
                }
                Box(modifier = Modifier.fillMaxSize().then(heroBlurModifier)) {
                    spotlights.forEachIndexed { idx, item ->
                        key("blur_${item.id}") {
                            val isBase = idx == baseIndex
                            val isNext = idx == nextIndex && nextIndex != baseIndex
                            val layerAlpha = when {
                                isBase -> 1f
                                isNext -> easedBlend
                                else -> 0f
                            }
                            val layerScale = when {
                                isBase -> 1.0f + easedBlend * 0.03f
                                isNext -> 1.03f - easedBlend * 0.03f
                                else -> 1.0f
                            }
                            val layerZ = when {
                                isNext -> 2f
                                isBase -> 1f
                                else -> 0f
                            }
                            val itemIsArtist = item.type == CardType.ARTIST ||
                                item.id.startsWith("last_artist_")
                            val upgradedUrl = rememberArtworkModel(
                                mediaId = if (itemIsArtist) null else item.track?.id,
                                rawUrl = item.imageUrl,
                                allowOfflineLookup = false,
                                highRes = itemIsArtist,
                            )
                            val blurRequest = remember(upgradedUrl) {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    ImageRequest.Builder(context)
                                        .data(upgradedUrl)
                                        .crossfade(false)
                                        .build()
                                } else {
                                    ImageRequest.Builder(context)
                                        .data(upgradedUrl)
                                        .memoryCacheKey("luna_hero_blur_v7_$upgradedUrl")
                                        .size(160, 160)
                                        .precision(Precision.EXACT)
                                        .allowHardware(false)
                                        .transformations(HeroBottomSoftBlur)
                                        .crossfade(false)
                                        .build()
                                }
                            }
                            AsyncImage(
                                model = blurRequest,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(layerZ)
                                    .graphicsLayer {
                                        alpha = layerAlpha
                                        scaleX = layerScale
                                        scaleY = layerScale
                                    },
                            )
                        }
                    }
                }
            }

            // Layer 1B: Crisp artwork across upper hero smoothly cross-fading into the blurred lower cushion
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
                                    0.00f to Color.Black,
                                    0.38f to Color.Black,
                                    0.48f to Color.Black.copy(alpha = 0.72f),
                                    0.58f to Color.Black.copy(alpha = 0.28f),
                                    0.68f to Color.Transparent,
                                    1.00f to Color.Transparent,
                                ),
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            ) {
                spotlights.forEachIndexed { idx, item ->
                    key(item.id) {
                        val isBase = idx == baseIndex
                        val isNext = idx == nextIndex && nextIndex != baseIndex
                        val layerAlpha = when {
                            isBase -> 1f
                            isNext -> easedBlend
                            else -> 0f
                        }
                        val layerScale = when {
                            isBase -> 1.0f + easedBlend * 0.03f
                            isNext -> 1.03f - easedBlend * 0.03f
                            else -> 1.0f
                        }
                        val layerZ = when {
                            isNext -> 2f
                            isBase -> 1f
                            else -> 0f
                        }
                        val itemIsArtist = item.type == CardType.ARTIST ||
                            item.id.startsWith("last_artist_")
                        val upgradedUrl = rememberArtworkModel(
                            mediaId = if (itemIsArtist) null else item.track?.id,
                            rawUrl = item.imageUrl,
                            allowOfflineLookup = false,
                            highRes = itemIsArtist,
                        )
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(upgradedUrl)
                                .crossfade(false)
                                .build(),
                            contentDescription = if (isBase) item.title else null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(layerZ)
                                .graphicsLayer {
                                    alpha = layerAlpha
                                    scaleX = layerScale
                                    scaleY = layerScale
                                },
                        )
                    }
                }
            }

            }

            // Layer 2: Soft top scrim for status bar & brand legibility (no lower horizontal dark belt)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.00f to LunaObsidian.copy(alpha = 0.42f),
                                0.10f to LunaObsidian.copy(alpha = 0.22f),
                                0.18f to LunaObsidian.copy(alpha = 0.06f),
                                0.26f to Color.Transparent,
                                1.00f to Color.Transparent,
                            ),
                        ),
                    ),
            )

            // Subtle lower-left legibility veil behind title/eyebrow constrained strictly inside the hero bounds
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        drawContent()
                        val safeRadius = minOf(size.width * 0.56f, size.height * 0.21f)
                        drawRect(
                            brush = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0.00f to LunaObsidian.copy(alpha = 0.26f),
                                    0.45f to LunaObsidian.copy(alpha = 0.14f),
                                    0.78f to LunaObsidian.copy(alpha = 0.04f),
                                    1.00f to Color.Transparent,
                                ),
                                center = Offset(size.width * 0.22f, size.height * 0.78f),
                                radius = safeRadius,
                            ),
                        )
                    },
            )

            // 3. Invisible swipeable HorizontalPager to preserve natural touch gestures while rendering crossfade text
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { virtualPage ->
                val actualIdx = ((virtualPage % pageCount) + pageCount) % pageCount
                val spotlight = spotlights[actualIdx]
                val distance = abs(pagePosition - virtualPage).coerceIn(0f, 1f)
                val textAlpha = (1f - distance * 1.35f).coerceIn(0f, 1f)

                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 22.dp, end = 22.dp, bottom = 22.dp)
                            .graphicsLayer {
                                alpha = textAlpha
                                translationY = distance * 18f
                            },
                    ) {
                        Text(
                            text = spotlight.eyebrow,
                            style = MaterialTheme.typography.bodyMedium,
                            color = LunaTextPrimary.copy(alpha = 0.85f),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = spotlight.title,
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontSize = 28.sp,
                                lineHeight = 32.sp,
                            ),
                            color = LunaTextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(14.dp))
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(24.dp))
                                .clickable { onHeroClick(spotlight) }
                                .testTag("hero_view_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.home_view_action),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = LunaObsidian,
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = LunaObsidian,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            // 4. Smoothly animated pager dots on bottom-right
            if (spotlights.size > 1) {
                val activeActualIndex = ((pagerState.currentPage % pageCount) + pageCount) % pageCount
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(start = 22.dp, end = 22.dp, bottom = 46.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    repeat(spotlights.size) { index ->
                        val active = activeActualIndex == index
                        val dotWidth by animateDpAsState(
                            targetValue = if (active) 18.dp else 5.dp,
                            animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
                            label = "hero_dot_width",
                        )
                        Box(
                            modifier = Modifier
                                .height(5.dp)
                                .width(dotWidth)
                                .clip(CircleShape)
                                .background(
                                    if (active) LunaIceCyan else Color.White.copy(alpha = 0.35f),
                                ),
                        )
                    }
                }
            }
        } else {
            // Subtle dark obsidian atmosphere while initial InnerTube request loads
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFF1B1B20),
                                Color(0xFF141418),
                                LunaObsidian,
                            ),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 22.dp, vertical = 28.dp),
            ) {
                Text(
                    text = if (!displayName.isNullOrBlank()) "Welcome back, $displayName" else "Your music space",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LunaTextSecondary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.brand_luna),
                    style = MaterialTheme.typography.displayLarge,
                    color = LunaTextPrimary,
                )
            }
        }

        // Top overlay bar: crescent moon + "Luna" (Doto font) + Profile button with dot
        HomeTopBar(
            displayName = displayName,
            onProfileClick = onProfileClick,
        )
    }
}

@Composable
private fun HomeTopBar(
    displayName: String?,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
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
                .testTag("home_profile_button"),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.35f))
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
}

@Composable
private fun OfflineModeBanner(
    isOffline: Boolean,
    hasCachedFeed: Boolean,
    onRetry: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Surface(
        shape = shape,
        color = LunaSurfaceElevated.copy(alpha = 0.94f),
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(0.75.dp, Color.White.copy(alpha = 0.14f), shape)
            .testTag("home_offline_indicator"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudOff,
                    contentDescription = stringResource(R.string.home_offline_mode),
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_offline_mode),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = LunaTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!hasCachedFeed) {
                    Text(
                        text = stringResource(R.string.home_offline_connect_sub),
                        style = MaterialTheme.typography.labelSmall,
                        color = LunaTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onRetry)
                    .testTag("offline_refresh_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(R.string.offline_refresh),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.Black,
                    )
                }
            }
        }
    }
}
