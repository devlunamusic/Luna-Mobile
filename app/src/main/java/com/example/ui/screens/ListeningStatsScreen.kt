package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.ClearedListeningTimeEntity
import com.example.data.local.HistoryEntryEntity
import com.example.data.model.Track
import com.example.data.network.InnerTubeClient
import com.example.ui.components.StarfieldOverlay
import com.example.ui.components.rememberArtworkModel
import com.example.ui.theme.DotoFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import java.util.Calendar
import kotlin.math.roundToInt

private enum class StatsRange(val label: String, val daysBack: Long?) {
    CONTINUOUS("Continuous", null),
    TODAY("Today", 1L),
    ONE_WEEK("1 week", 7L),
    ONE_MONTH("1 month", 30L),
    THREE_MONTHS("3 months", 90L),
    SIX_MONTHS("6 months", 180L),
    ONE_YEAR("1 year", 365L),
}

private data class ArtistStat(
    val name: String,
    val thumbnailUrl: String,
    val songCount: Int,
    val playCount: Int,
    val totalMs: Long,
)

private data class ComputedStats(
    val entries: List<HistoryEntryEntity>,
    val tracks: List<Track>,
    val totalMs: Long,
    val totalPlays: Int,
    val uniqueSongs: Int,
    val uniqueArtists: Int,
    val favouriteArtist: ArtistStat?,
    val favouriteSong: HistoryEntryEntity?,
    val topArtists: List<ArtistStat>,
    val playsByDayOfWeek: IntArray, // 0=Sun..6=Sat
    val playsByHour: IntArray, // 0..23
    val mostActiveHour: Int?,
)

private val StatsAccentBlue = Color(0xFFA6C8FF)
private val StatsAccentOnBlue = Color(0xFF0E1B30)
private val StatsCardBgDark = Color(0xFF10151E)
private val StatsCardBorderDark = Color(0xFF1E2634)
private val StatsBarBlue = Color(0xFF285EA8)
private val StatsBarPeak = Color(0xFFA9C7FF)
private val DonutSliceColors = listOf(
    Color(0xFF8367C7),
    Color(0xFF4F9EB8),
    Color(0xFF56B847),
    Color(0xFFE09F3E),
    Color(0xFFD9647A),
)

@Composable
fun ListeningStatsScreen(
    history: List<HistoryEntryEntity>,
    clearedListeningTime: List<ClearedListeningTimeEntity> = emptyList(),
    artistImages: Map<String, String> = emptyMap(),
    onResolveArtists: (List<String>) -> Unit = {},
    bottomContentPadding: Dp,
    hasMiniPlayer: Boolean,
    onClose: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    var selectedRange by remember { mutableStateOf(StatsRange.ONE_WEEK) }
    var continuousLabelMode by remember { mutableStateOf(StatsRange.CONTINUOUS) }
    var showContinuousMenu by remember { mutableStateOf(false) }
    var showRecapDialog by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 90 }
    }

    val stats = remember(history, clearedListeningTime, artistImages, selectedRange) {
        computeStats(history, clearedListeningTime, artistImages, selectedRange)
    }

    androidx.compose.runtime.LaunchedEffect(stats.topArtists) {
        val names = stats.topArtists.take(10).map { it.name }.filter { it.isNotBlank() }
        if (names.isNotEmpty()) {
            onResolveArtists(names)
        }
    }

    val bgColor = MaterialTheme.colorScheme.background
    val isLight = bgColor.red * 0.299f + bgColor.green * 0.587f + bgColor.blue * 0.114f > 0.5f
    val cardBg = if (isLight) MaterialTheme.colorScheme.surface else StatsCardBgDark
    val cardBorder = if (isLight) MaterialTheme.colorScheme.outlineVariant else StatsCardBorderDark
    val primaryText = MaterialTheme.colorScheme.onBackground
    val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant
    val accentBlue = StatsAccentBlue

    val todayWeekdayIndex = remember {
        (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceIn(0, 6)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        if (!isLight) {
            StarfieldOverlay(dotCount = 34, maxAlpha = 0.45f, seed = 609, speedMultiplier = 0.8f)
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("listening_stats_list"),
            contentPadding = PaddingValues(
                top = 0.dp,
                bottom = bottomContentPadding + 68.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header spacer for sticky top bar
            item(key = "stats_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(top = 66.dp, start = 18.dp, end = 18.dp, bottom = 2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.stats_title),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = primaryText,
                    )
                }
            }

            // Time-range chips row
            item(key = "stats_filter_chips") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        val continuousSelected = selectedRange == StatsRange.CONTINUOUS || selectedRange == StatsRange.TODAY
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (continuousSelected) accentBlue
                                    else if (isLight) MaterialTheme.colorScheme.surfaceVariant
                                    else Color(0xFF141A24),
                                )
                                .border(
                                    width = 0.8.dp,
                                    color = if (continuousSelected) Color.Transparent else cardBorder,
                                    shape = RoundedCornerShape(50),
                                )
                                .clickable { showContinuousMenu = true }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("stats_chip_continuous"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = if (continuousSelected) StatsAccentOnBlue else primaryText.copy(alpha = 0.86f),
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = continuousLabelMode.label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = if (continuousSelected) StatsAccentOnBlue else primaryText.copy(alpha = 0.90f),
                            )
                        }

                        DropdownMenu(
                            expanded = showContinuousMenu,
                            onDismissRequest = { showContinuousMenu = false },
                            containerColor = if (isLight) MaterialTheme.colorScheme.surface else Color(0xFF1B222E),
                        ) {
                            listOf(StatsRange.CONTINUOUS, StatsRange.TODAY).forEach { range ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = range.label,
                                            color = primaryText,
                                            fontWeight = if (selectedRange == range) FontWeight.Bold else FontWeight.Normal,
                                        )
                                    },
                                    onClick = {
                                        continuousLabelMode = range
                                        selectedRange = range
                                        showContinuousMenu = false
                                    },
                                )
                            }
                        }
                    }

                    listOf(
                        StatsRange.ONE_WEEK,
                        StatsRange.ONE_MONTH,
                        StatsRange.THREE_MONTHS,
                        StatsRange.SIX_MONTHS,
                        StatsRange.ONE_YEAR,
                    ).forEach { range ->
                        val selected = selectedRange == range
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (selected) accentBlue
                                    else if (isLight) MaterialTheme.colorScheme.surfaceVariant
                                    else Color(0xFF141A24),
                                )
                                .border(
                                    width = 0.8.dp,
                                    color = if (selected) Color.Transparent else cardBorder,
                                    shape = RoundedCornerShape(50),
                                )
                                .clickable { selectedRange = range }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                .testTag("stats_chip_${range.name.lowercase()}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = range.label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = if (selected) StatsAccentOnBlue else primaryText.copy(alpha = 0.86f),
                            )
                        }
                    }
                }
            }

            if (stats.entries.isEmpty() && stats.totalMs <= 0L) {
                item(key = "stats_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = accentBlue.copy(alpha = 0.72f),
                            modifier = Modifier.size(44.dp),
                        )
                        Text(
                            text = stringResource(R.string.stats_empty_title),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = DotoFontFamily,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                            ),
                            color = primaryText,
                        )
                        Text(
                            text = stringResource(R.string.stats_empty_sub),
                            style = MaterialTheme.typography.bodyMedium,
                            color = secondaryText,
                        )
                    }
                }
            } else {
                // 2x2 Summary Metrics Grid
                item(key = "stats_grid_row_1") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        StatMetricCard(
                            value = formatListeningTime(stats.totalMs),
                            label = stringResource(R.string.stats_total_time),
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            modifier = Modifier.weight(1f),
                        )
                        StatMetricCard(
                            value = stats.totalPlays.toString(),
                            label = stringResource(R.string.stats_total_plays),
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                item(key = "stats_grid_row_2") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        StatMetricCard(
                            value = stats.uniqueSongs.toString(),
                            label = stringResource(R.string.stats_unique_songs),
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            modifier = Modifier.weight(1f),
                        )
                        StatMetricCard(
                            value = stats.uniqueArtists.toString(),
                            label = stringResource(R.string.stats_unique_artists),
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                if (stats.entries.isEmpty()) {
                    item(key = "stats_history_cleared_note") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.stats_empty_title),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = DotoFontFamily,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Black,
                                ),
                                color = primaryText,
                            )
                            Text(
                                text = stringResource(R.string.stats_empty_sub),
                                style = MaterialTheme.typography.bodyMedium,
                                color = secondaryText,
                            )
                        }
                    }
                } else {

                // Your Favourite Artist card
                stats.favouriteArtist?.let { favArtist ->
                    item(key = "stats_fav_artist") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(cardBg)
                                .border(0.8.dp, cardBorder, RoundedCornerShape(22.dp))
                                .clickable {
                                    val artistTracks = stats.tracks.filter { it.artist.equals(favArtist.name, ignoreCase = true) }
                                    artistTracks.firstOrNull()?.let { onPlayTrack(it, artistTracks) }
                                }
                                .padding(16.dp)
                                .testTag("stats_favourite_artist_card"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF1F2735)),
                                contentAlignment = Alignment.Center,
                            ) {
                                val favArtistModel = rememberArtworkModel(
                                    mediaId = null,
                                    rawUrl = favArtist.thumbnailUrl,
                                    allowOfflineLookup = false,
                                    highRes = true,
                                )
                                if (favArtistModel.isNotBlank()) {
                                    AsyncImage(
                                        model = favArtistModel,
                                        contentDescription = favArtist.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Person,
                                        contentDescription = null,
                                        tint = accentBlue,
                                        modifier = Modifier.size(32.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.stats_favourite_artist),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = accentBlue,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = favArtist.name,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = DotoFontFamily,
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.Black,
                                    ),
                                    color = primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(3.dp))
                                val songLabel = if (favArtist.songCount == 1) "1 song" else "${favArtist.songCount} songs"
                                Text(
                                    text = "$songLabel • ${formatListeningTime(favArtist.totalMs)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                    color = secondaryText,
                                )
                            }
                        }
                    }
                }

                // Your Favourite Song card
                stats.favouriteSong?.let { favSong ->
                    item(key = "stats_fav_song") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(cardBg)
                                .border(0.8.dp, cardBorder, RoundedCornerShape(22.dp))
                                .clickable { onPlayTrack(favSong.toTrack(), stats.tracks) }
                                .padding(16.dp)
                                .testTag("stats_favourite_song_card"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFF1F2735)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (favSong.thumbnailUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = favSong.thumbnailUrl,
                                        contentDescription = favSong.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = accentBlue,
                                        modifier = Modifier.size(30.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.stats_favourite_song),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = accentBlue,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = favSong.title,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = DotoFontFamily,
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.Black,
                                    ),
                                    color = primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(3.dp))
                                val timesLabel = if (favSong.playCount == 1) "1 time" else "${favSong.playCount} times"
                                val songTotalMs = favSong.listenedDurationMs.coerceAtLeast(0L)
                                Text(
                                    text = "$timesLabel • ${formatListeningTime(songTotalMs)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                    color = secondaryText,
                                )
                            }
                        }
                    }
                }

                // Donut Chart + Legend card
                if (stats.topArtists.isNotEmpty()) {
                    item(key = "stats_donut_chart") {
                        DonutArtistsCard(
                            artists = stats.topArtists.take(5),
                            totalMs = stats.totalMs,
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                        )
                    }
                }

                // Listening by Day bar chart card
                item(key = "stats_by_day") {
                    ListeningByDayCard(
                        playsByDay = stats.playsByDayOfWeek,
                        todayIndex = todayWeekdayIndex,
                        cardBg = cardBg,
                        cardBorder = cardBorder,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                    )
                }

                // Listening by Hour bar chart card
                item(key = "stats_by_hour") {
                    ListeningByHourCard(
                        playsByHour = stats.playsByHour,
                        mostActiveHour = stats.mostActiveHour,
                        cardBg = cardBg,
                        cardBorder = cardBorder,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                    )
                }

                // Bottom Songs header + list
                item(key = "stats_songs_header") {
                    Text(
                        text = if (stats.uniqueSongs == 1) "1 song" else "${stats.uniqueSongs} songs",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = DotoFontFamily,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black,
                        ),
                        color = primaryText,
                        modifier = Modifier.padding(start = 18.dp, top = 6.dp),
                    )
                }

                items(
                    stats.entries.sortedWith(
                        compareByDescending<HistoryEntryEntity> { it.playCount }
                            .thenByDescending { it.listenedDurationMs },
                    ),
                    key = { "stat_song_${it.id}" },
                ) { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlayTrack(entry.toTrack(), stats.tracks) }
                            .padding(horizontal = 18.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1F2735)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (entry.thumbnailUrl.isNotBlank()) {
                                AsyncImage(
                                    model = entry.thumbnailUrl,
                                    contentDescription = entry.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = accentBlue,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = entry.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = "${entry.playCount}×",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = DotoFontFamily,
                                fontWeight = FontWeight.Black,
                            ),
                            color = accentBlue,
                        )
                    }
                }
                }
            }
        }

        // Top sticky bar (back button, fading docked title, sparkles recap button)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(if (isScrolled) bgColor.copy(alpha = 0.88f) else Color.Transparent)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(42.dp)
                    .align(Alignment.CenterStart)
                    .clip(CircleShape)
                    .background(
                        if (isLight) MaterialTheme.colorScheme.surfaceVariant
                        else Color.White.copy(alpha = 0.12f),
                    )
                    .border(
                        width = 0.8.dp,
                        color = if (isLight) MaterialTheme.colorScheme.outlineVariant
                        else Color.White.copy(alpha = 0.14f),
                        shape = CircleShape,
                    )
                    .clickable(onClick = onClose)
                    .testTag("stats_back_button"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronLeft,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = primaryText,
                    modifier = Modifier.size(24.dp),
                )
            }

            AnimatedVisibility(
                visible = isScrolled,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 54.dp),
            ) {
                Text(
                    text = stringResource(R.string.stats_title),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = primaryText,
                )
            }

            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(42.dp)
                    .align(Alignment.CenterEnd)
                    .clip(CircleShape)
                    .clickable { showRecapDialog = true }
                    .testTag("stats_recap_button"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = stringResource(R.string.stats_recap_title),
                    tint = primaryText,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        // Floating Shuffle Pill anchored bottom-right above the MiniPlayer
        if (stats.tracks.isNotEmpty()) {
            val navInsetBottom = if (hasMiniPlayer) 86.dp else 20.dp
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(end = 16.dp, bottom = navInsetBottom)
                    .clip(RoundedCornerShape(50))
                    .background(if (isLight) MaterialTheme.colorScheme.surface else Color(0xFF1C2330))
                    .border(
                        width = 0.8.dp,
                        color = if (isLight) MaterialTheme.colorScheme.outlineVariant else Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50),
                    )
                    .clickable {
                        val shuffled = stats.tracks.shuffled()
                        shuffled.firstOrNull()?.let { onPlayTrack(it, shuffled) }
                    }
                    .padding(horizontal = 20.dp, vertical = 14.dp)
                    .testTag("stats_shuffle_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = null,
                    tint = primaryText,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(R.string.stats_shuffle),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = primaryText,
                )
            }
        }
    }

    if (showRecapDialog) {
        AlertDialog(
            onDismissRequest = { showRecapDialog = false },
            containerColor = if (isLight) MaterialTheme.colorScheme.surface else Color(0xFF171D28),
            title = {
                Text(
                    text = stringResource(R.string.stats_recap_title),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = DotoFontFamily,
                        fontWeight = FontWeight.Black,
                    ),
                    color = primaryText,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Period: ${selectedRange.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = accentBlue,
                    )
                    Text(
                        text = "You listened for ${formatListeningTime(stats.totalMs)} across ${stats.totalPlays} plays and ${stats.uniqueArtists} artists.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = primaryText,
                    )
                    stats.favouriteArtist?.let {
                        Text(
                            text = "Top artist: ${it.name} (${it.songCount} songs)",
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryText,
                        )
                    }
                    stats.favouriteSong?.let {
                        Text(
                            text = "Top song: ${it.title} (${it.playCount} plays)",
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryText,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRecapDialog = false }) {
                    Text("Close", color = accentBlue)
                }
            },
        )
    }
}

@Composable
private fun StatMetricCard(
    value: String,
    label: String,
    cardBg: Color,
    cardBorder: Color,
    primaryText: Color,
    secondaryText: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(cardBg)
            .border(0.8.dp, cardBorder, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = DotoFontFamily,
                fontSize = 24.sp,
                fontWeight = FontWeight.Black,
            ),
            color = primaryText,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 12.sp,
            ),
            color = secondaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DonutArtistsCard(
    artists: List<ArtistStat>,
    totalMs: Long,
    cardBg: Color,
    cardBorder: Color,
    primaryText: Color,
    secondaryText: Color,
) {
    val totalArtistMs = artists.sumOf { it.totalMs }.coerceAtLeast(1L)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(cardBg)
            .border(0.8.dp, cardBorder, RoundedCornerShape(22.dp))
            .padding(horizontal = 18.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Box(
            modifier = Modifier.size(138.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = 28.dp.toPx()
                val diameter = size.minDimension - strokeWidth
                val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                val arcSize = Size(diameter, diameter)
                var startAngle = -90f
                val gapDegrees = if (artists.size > 1) 2.2f else 0f

                artists.forEachIndexed { idx, artist ->
                    val sweep = (artist.totalMs.toFloat() / totalArtistMs.toFloat()) * 360f
                    val drawnSweep = (sweep - gapDegrees).coerceAtLeast(1.5f)
                    drawArc(
                        color = DonutSliceColors[idx % DonutSliceColors.size],
                        startAngle = startAngle + gapDegrees * 0.5f,
                        sweepAngle = drawnSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
                    )
                    startAngle += sweep
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            artists.forEachIndexed { idx, artist ->
                val pct = ((artist.totalMs.toFloat() / totalArtistMs.toFloat()) * 100f).roundToInt()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(DonutSliceColors[idx % DonutSliceColors.size]),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = artist.name,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 12.sp,
                        ),
                        color = secondaryText,
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            Text(
                text = formatListeningTime(totalMs),
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = DotoFontFamily,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                ),
                color = primaryText,
            )
            Text(
                text = stringResource(R.string.stats_total_time),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                color = secondaryText,
            )
        }
    }
}

@Composable
private fun ListeningByDayCard(
    playsByDay: IntArray,
    todayIndex: Int,
    cardBg: Color,
    cardBorder: Color,
    primaryText: Color,
    secondaryText: Color,
) {
    val labels = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    val maxVal = playsByDay.maxOrNull()?.coerceAtLeast(1) ?: 1

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(cardBg)
            .border(0.8.dp, cardBorder, RoundedCornerShape(22.dp))
            .padding(horizontal = 18.dp, vertical = 18.dp),
    ) {
        Text(
            text = stringResource(R.string.stats_by_day),
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = primaryText,
        )
        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom,
        ) {
            labels.forEachIndexed { idx, day ->
                val count = playsByDay[idx]
                val fraction = if (count > 0) (count.toFloat() / maxVal.toFloat()).coerceIn(0.18f, 1f) else 0f
                val isToday = idx == todayIndex
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        if (fraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .width(24.dp)
                                    .fillMaxHeight(fraction)
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(if (isToday) StatsBarPeak else StatsBarBlue),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .width(22.dp)
                                    .height(2.5.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (isToday) Color.White.copy(alpha = 0.8f) else StatsBarBlue.copy(alpha = 0.45f)),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = day,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 11.sp,
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                        ),
                        color = if (isToday) primaryText else secondaryText,
                    )
                }
            }
        }
    }
}

@Composable
private fun ListeningByHourCard(
    playsByHour: IntArray,
    mostActiveHour: Int?,
    cardBg: Color,
    cardBorder: Color,
    primaryText: Color,
    secondaryText: Color,
) {
    val maxVal = playsByHour.maxOrNull()?.coerceAtLeast(1) ?: 1

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(cardBg)
            .border(0.8.dp, cardBorder, RoundedCornerShape(22.dp))
            .padding(horizontal = 18.dp, vertical = 18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.stats_by_hour),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = primaryText,
            )
            mostActiveHour?.let { hour ->
                Text(
                    text = stringResource(R.string.stats_most_active, formatHourLabel(hour)),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = DotoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                    ),
                    color = StatsAccentBlue,
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            for (h in 0..23) {
                val count = playsByHour[h]
                val fraction = if (count > 0) (count.toFloat() / maxVal.toFloat()).coerceIn(0.22f, 1f) else 0f
                val isPeak = mostActiveHour != null && h == mostActiveHour && count > 0
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    if (fraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.76f)
                                .fillMaxHeight(fraction)
                                .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                                .background(if (isPeak) StatsBarPeak else StatsBarBlue),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.72f)
                                .height(2.dp)
                                .background(StatsBarBlue.copy(alpha = 0.25f)),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            listOf("12AM", "6AM", "12PM", "6PM", "12AM").forEach { tick ->
                Text(
                    text = tick,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                    color = secondaryText,
                )
            }
        }
    }
}

private fun computeStats(
    history: List<HistoryEntryEntity>,
    clearedListeningTime: List<ClearedListeningTimeEntity>,
    artistImages: Map<String, String>,
    range: StatsRange,
): ComputedStats {
    val now = System.currentTimeMillis()
    val cutoff = range.daysBack?.let { now - it * 24L * 60L * 60L * 1000L }
    val filtered = if (cutoff != null) {
        history.filter { it.lastPlayedAt >= cutoff }
    } else {
        history
    }
    val preservedClearedMs = clearedListeningTime
        .asSequence()
        .filter { cutoff == null || it.recordedAt >= cutoff }
        .sumOf { it.durationMs.coerceAtLeast(0L) }

    val playsByDay = IntArray(7)
    val playsByHour = IntArray(24)
    val cal = Calendar.getInstance()

    var totalMs = preservedClearedMs
    var totalPlays = 0
    val artistGroups = linkedMapOf<String, MutableList<HistoryEntryEntity>>()

    filtered.forEach { entry ->
        val plays = entry.playCount.coerceAtLeast(1)
        val listenedMs = entry.listenedDurationMs.coerceAtLeast(0L)
        totalPlays += plays
        totalMs += listenedMs

        cal.timeInMillis = entry.lastPlayedAt
        val dayIdx = (cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceIn(0, 6)
        val hourIdx = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
        playsByDay[dayIdx] += plays
        playsByHour[hourIdx] += plays

        val primaryArtist = InnerTubeClient.parseArtistNamesFallback(entry.artist)
            .firstOrNull()
            ?.trim()
            .orEmpty()
            .ifBlank { entry.artist.ifBlank { "Unknown Artist" } }
        artistGroups.getOrPut(primaryArtist) { mutableListOf() }.add(entry)
    }

    val artistStats = artistGroups.map { (name, items) ->
        val artistPlays = items.sumOf { it.playCount.coerceAtLeast(1) }
        val artistMs = items.sumOf { it.listenedDurationMs.coerceAtLeast(0L) }
        val lowerKey = name.trim().lowercase()
        val normKey = InnerTubeClient.normalizeArtistMatchKey(name)
        val artistProfileArt = artistImages[lowerKey]
            ?: artistImages[normKey]
            ?: ""
        ArtistStat(
            name = name,
            thumbnailUrl = artistProfileArt,
            songCount = items.size,
            playCount = artistPlays,
            totalMs = artistMs,
        )
    }.sortedByDescending { it.totalMs }

    val peakHourIndex = playsByHour.indices.maxByOrNull { playsByHour[it] }
        ?.takeIf { playsByHour[it] > 0 }

    return ComputedStats(
        entries = filtered,
        tracks = filtered.map { it.toTrack() },
        totalMs = totalMs,
        totalPlays = totalPlays,
        uniqueSongs = filtered.size,
        uniqueArtists = artistStats.size,
        favouriteArtist = artistStats.firstOrNull(),
        favouriteSong = filtered.maxByOrNull { it.playCount.coerceAtLeast(1) * 10_000L + (it.listenedDurationMs / 1000L) },
        topArtists = artistStats,
        playsByDayOfWeek = playsByDay,
        playsByHour = playsByHour,
        mostActiveHour = peakHourIndex,
    )
}

private fun formatListeningTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "${hours}h ${minutes}m"
    } else {
        String.format(java.util.Locale.US, "%d:%02d", minutes, seconds)
    }
}

private fun formatHourLabel(hour24: Int): String {
    val normalized = hour24 % 24
    return when {
        normalized == 0 -> "12AM"
        normalized < 12 -> "${normalized}AM"
        normalized == 12 -> "12PM"
        else -> "${normalized - 12}PM"
    }
}
