package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.SearchFilter
import com.example.ui.theme.LunaObsidian

private val SkeletonBaseColor = Color(0xFF26262E)

/**
 * Returns a flat solid skeleton brush that gently fades in and out without any moving glow or shimmer streak.
 */
@Composable
fun rememberShimmerBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "skeleton_fade_pulse")
    val pulseAlpha by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = 0.42f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeleton_alpha",
    )
    return SolidColor(SkeletonBaseColor.copy(alpha = pulseAlpha))
}

@Composable
fun SkeletonBlock(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
    brush: Brush = rememberShimmerBrush(),
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush),
    )
}

@Composable
fun SkeletonCircle(
    size: Dp,
    modifier: Modifier = Modifier,
    brush: Brush = rememberShimmerBrush(),
) {
    SkeletonBlock(
        modifier = modifier.size(size),
        shape = CircleShape,
        brush = brush,
    )
}

@Composable
fun SkeletonTrackRow(
    modifier: Modifier = Modifier,
    brush: Brush = rememberShimmerBrush(),
    titleFraction: Float = 0.68f,
    subtitleFraction: Float = 0.44f,
    alpha: Float = 1f,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { this.alpha = alpha }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SkeletonBlock(
            modifier = Modifier.size(54.dp),
            shape = RoundedCornerShape(10.dp),
            brush = brush,
        )
        Spacer(Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            SkeletonBlock(
                modifier = Modifier
                    .fillMaxWidth(titleFraction)
                    .height(14.dp),
                shape = RoundedCornerShape(5.dp),
                brush = brush,
            )
            SkeletonBlock(
                modifier = Modifier
                    .fillMaxWidth(subtitleFraction)
                    .height(11.dp),
                shape = RoundedCornerShape(4.dp),
                brush = brush,
            )
        }
    }
}

@Composable
fun SkeletonTrackList(
    rowCount: Int = 6,
    showHeader: Boolean = false,
    headerWidth: Dp = 84.dp,
    modifier: Modifier = Modifier,
    brush: Brush = rememberShimmerBrush(),
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (showHeader) {
            SkeletonBlock(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .width(headerWidth)
                    .height(19.dp),
                shape = RoundedCornerShape(6.dp),
                brush = brush,
            )
            Spacer(Modifier.height(4.dp))
        }
        repeat(rowCount) { idx ->
            val rowAlpha = when {
                rowCount <= 4 || idx < rowCount - 3 -> 1f
                idx == rowCount - 3 -> 0.80f
                idx == rowCount - 2 -> 0.56f
                else -> 0.34f
            }
            val titleFraction = when (idx % 4) {
                0 -> 0.72f
                1 -> 0.54f
                2 -> 0.80f
                else -> 0.62f
            }
            val subtitleFraction = when (idx % 3) {
                0 -> 0.46f
                1 -> 0.36f
                else -> 0.52f
            }
            SkeletonTrackRow(
                brush = brush,
                titleFraction = titleFraction,
                subtitleFraction = subtitleFraction,
                alpha = rowAlpha,
            )
        }
    }
}

@Composable
fun SkeletonMediaCard(
    cardSize: Dp = 162.dp,
    isCircular: Boolean = false,
    cardIndex: Int = 0,
    brush: Brush = rememberShimmerBrush(),
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.width(cardSize)) {
        SkeletonBlock(
            modifier = Modifier.size(cardSize),
            shape = if (isCircular) CircleShape else RoundedCornerShape(18.dp),
            brush = brush,
        )
        Spacer(Modifier.height(9.dp))
        SkeletonBlock(
            modifier = Modifier
                .fillMaxWidth(if (cardIndex % 2 == 0) 0.78f else 0.62f)
                .height(14.dp),
            shape = RoundedCornerShape(5.dp),
            brush = brush,
        )
        Spacer(Modifier.height(6.dp))
        SkeletonBlock(
            modifier = Modifier
                .fillMaxWidth(if (cardIndex % 2 == 0) 0.48f else 0.56f)
                .height(11.dp),
            shape = RoundedCornerShape(4.dp),
            brush = brush,
        )
    }
}

@Composable
fun SkeletonSectionRow(
    titleWidth: Dp = 148.dp,
    isCircular: Boolean = false,
    showChevron: Boolean = true,
    cardSize: Dp = 162.dp,
    horizontalPadding: Dp = 20.dp,
    headerToRowSpacing: Dp = 12.dp,
    brush: Brush = rememberShimmerBrush(),
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SkeletonBlock(
                modifier = Modifier
                    .width(titleWidth)
                    .height(19.dp),
                shape = RoundedCornerShape(6.dp),
                brush = brush,
            )
            if (showChevron) {
                SkeletonBlock(
                    modifier = Modifier.size(18.dp),
                    shape = RoundedCornerShape(5.dp),
                    brush = brush,
                )
            }
        }
        Spacer(Modifier.height(headerToRowSpacing))
        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            userScrollEnabled = false,
        ) {
            items(3) { cardIdx ->
                SkeletonMediaCard(
                    cardSize = cardSize,
                    isCircular = isCircular,
                    cardIndex = cardIdx,
                    brush = brush,
                )
            }
        }
    }
}

@Composable
fun HeroSpotlightSkeleton(
    heroHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val brush = rememberShimmerBrush()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight)
            .background(LunaObsidian),
    ) {
        // Placeholder top bar brand + profile button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SkeletonBlock(
                modifier = Modifier
                    .width(96.dp)
                    .height(26.dp),
                shape = RoundedCornerShape(8.dp),
                brush = brush,
            )
            SkeletonCircle(size = 38.dp, brush = brush)
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 22.dp, end = 22.dp, bottom = 36.dp),
        ) {
            SkeletonBlock(
                modifier = Modifier
                    .width(88.dp)
                    .height(14.dp),
                shape = RoundedCornerShape(6.dp),
                brush = brush,
            )
            Spacer(Modifier.height(10.dp))
            SkeletonBlock(
                modifier = Modifier
                    .fillMaxWidth(0.62f)
                    .height(28.dp),
                shape = RoundedCornerShape(8.dp),
                brush = brush,
            )
            Spacer(Modifier.height(14.dp))
            SkeletonBlock(
                modifier = Modifier
                    .width(92.dp)
                    .height(38.dp),
                shape = RoundedCornerShape(24.dp),
                brush = brush,
            )
        }
    }
}

@Composable
fun HomeFeedSkeleton(
    sectionCount: Int = 3,
    modifier: Modifier = Modifier,
) {
    val brush = rememberShimmerBrush()
    Column(modifier = modifier.fillMaxWidth()) {
        repeat(sectionCount) { sectionIndex ->
            Spacer(Modifier.height(28.dp))
            SkeletonSectionRow(
                titleWidth = when (sectionIndex % 3) {
                    0 -> 168.dp
                    1 -> 136.dp
                    else -> 152.dp
                },
                headerToRowSpacing = 12.dp,
                brush = brush,
            )
        }
    }
}

@Composable
fun SearchResultsSkeleton(
    filter: SearchFilter = SearchFilter.SONGS,
    rowCount: Int = 8,
    modifier: Modifier = Modifier,
) {
    val brush = rememberShimmerBrush()
    when (filter) {
        SearchFilter.SONGS, SearchFilter.VIDEOS -> {
            SkeletonTrackList(
                rowCount = rowCount,
                showHeader = true,
                headerWidth = if (filter == SearchFilter.VIDEOS) 78.dp else 72.dp,
                brush = brush,
                modifier = modifier.padding(top = 8.dp),
            )
        }

        SearchFilter.ARTISTS, SearchFilter.ALBUMS, SearchFilter.PLAYLISTS -> {
            val isArtist = filter == SearchFilter.ARTISTS
            SkeletonSectionRow(
                titleWidth = when (filter) {
                    SearchFilter.ARTISTS -> 82.dp
                    SearchFilter.ALBUMS -> 86.dp
                    else -> 96.dp
                },
                isCircular = isArtist,
                showChevron = false,
                headerToRowSpacing = 12.dp,
                brush = brush,
                modifier = modifier.padding(top = if (isArtist) 18.dp else 22.dp),
            )
        }
    }
}

@Composable
fun ArtistProfileSkeleton(
    bottomContentPadding: Dp,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val brush = rememberShimmerBrush()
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
        val heroHeight = (maxHeight * 0.43f)
            .coerceAtMost(maxWidth * 0.94f)
            .coerceIn(320.dp, 390.dp)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("artist_profile_skeleton"),
            userScrollEnabled = false,
            contentPadding = PaddingValues(bottom = bottomContentPadding),
        ) {
            item(key = "artist_skeleton_hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(heroHeight + 74.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(heroHeight),
                    ) {
                        SkeletonBlock(
                            modifier = Modifier.fillMaxSize(),
                            shape = RoundedCornerShape(0.dp),
                            brush = brush,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.0f to Color.Transparent,
                                            0.55f to Color.Transparent,
                                            0.82f to LunaObsidian.copy(alpha = 0.65f),
                                            1.0f to LunaObsidian,
                                        ),
                                    ),
                                ),
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        SkeletonBlock(
                            modifier = Modifier
                                .width(196.dp)
                                .height(32.dp),
                            shape = RoundedCornerShape(10.dp),
                            brush = brush,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SkeletonBlock(
                                modifier = Modifier
                                    .width(108.dp)
                                    .height(24.dp),
                                shape = RoundedCornerShape(18.dp),
                                brush = brush,
                            )
                            SkeletonBlock(
                                modifier = Modifier
                                    .width(88.dp)
                                    .height(24.dp),
                                shape = RoundedCornerShape(18.dp),
                                brush = brush,
                            )
                        }
                        Spacer(Modifier.height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SkeletonCircle(size = 54.dp, brush = brush)
                            SkeletonBlock(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp),
                                shape = RoundedCornerShape(27.dp),
                                brush = brush,
                            )
                            SkeletonCircle(size = 54.dp, brush = brush)
                            SkeletonCircle(size = 54.dp, brush = brush)
                        }
                    }
                }
            }

            item(key = "artist_skeleton_highlights") {
                Spacer(Modifier.height(22.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    userScrollEnabled = false,
                ) {
                    item {
                        SkeletonBlock(
                            modifier = Modifier
                                .width(308.dp)
                                .height(88.dp),
                            shape = RoundedCornerShape(18.dp),
                            brush = brush,
                        )
                    }
                    item {
                        SkeletonBlock(
                            modifier = Modifier
                                .width(236.dp)
                                .height(88.dp),
                            shape = RoundedCornerShape(18.dp),
                            brush = brush,
                        )
                    }
                }
            }

            item(key = "artist_skeleton_top_songs") {
                Spacer(Modifier.height(26.dp))
                SkeletonTrackList(
                    rowCount = 5,
                    showHeader = true,
                    headerWidth = 128.dp,
                    brush = brush,
                )
            }

            item(key = "artist_skeleton_albums") {
                Spacer(Modifier.height(26.dp))
                SkeletonSectionRow(
                    titleWidth = 112.dp,
                    cardSize = 166.dp,
                    brush = brush,
                )
            }
        }

        Box(
            modifier = Modifier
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

@Composable
fun DetailSheetSkeleton(
    modifier: Modifier = Modifier,
) {
    val brush = rememberShimmerBrush()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 24.dp)
            .testTag("detail_sheet_skeleton"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SkeletonBlock(
                modifier = Modifier.size(78.dp),
                shape = RoundedCornerShape(14.dp),
                brush = brush,
            )
            Spacer(Modifier.width(14.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SkeletonBlock(
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(18.dp),
                    shape = RoundedCornerShape(6.dp),
                    brush = brush,
                )
                SkeletonBlock(
                    modifier = Modifier
                        .fillMaxWidth(0.45f)
                        .height(13.dp),
                    shape = RoundedCornerShape(5.dp),
                    brush = brush,
                )
                SkeletonBlock(
                    modifier = Modifier
                        .width(96.dp)
                        .height(32.dp),
                    shape = RoundedCornerShape(16.dp),
                    brush = brush,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        SkeletonTrackList(
            rowCount = 5,
            showHeader = false,
            brush = brush,
        )
    }
}
