package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.HistoryEntryEntity
import com.example.data.model.Track
import com.example.ui.components.StarfieldOverlay
import com.example.ui.components.TrackListRow
import com.example.ui.theme.LunaIceCyan
import com.example.ui.theme.LunaObsidian
import com.example.ui.theme.LunaOutline
import com.example.ui.theme.LunaSurface
import com.example.ui.theme.LunaTextPrimary
import com.example.ui.theme.LunaTextSecondary
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class HistoryDayGroup(
    val key: Long,
    val label: String,
    val entries: List<HistoryEntryEntity>,
)

private fun groupHistoryByDay(
    history: List<HistoryEntryEntity>,
    todayLabel: String,
    yesterdayLabel: String,
): List<HistoryDayGroup> {
    if (history.isEmpty()) return emptyList()

    val nowCal = Calendar.getInstance()
    val currentYear = nowCal.get(Calendar.YEAR)
    val todayDayKey = calendarDayKey(nowCal)

    val yesterdayCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    val yesterdayDayKey = calendarDayKey(yesterdayCal)

    val sameYearFormatter = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
    val otherYearFormatter = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
    val cal = Calendar.getInstance()

    return history
        .sortedByDescending { it.lastPlayedAt }
        .groupBy { entry ->
            cal.timeInMillis = entry.lastPlayedAt
            calendarDayKey(cal)
        }
        .entries
        .sortedByDescending { it.key }
        .map { (dayKey, dayEntries) ->
            val sampleTime = dayEntries.first().lastPlayedAt
            cal.timeInMillis = sampleTime
            val label = when (dayKey) {
                todayDayKey -> todayLabel
                yesterdayDayKey -> yesterdayLabel
                else -> if (cal.get(Calendar.YEAR) == currentYear) {
                    sameYearFormatter.format(Date(sampleTime))
                } else {
                    otherYearFormatter.format(Date(sampleTime))
                }
            }
            HistoryDayGroup(
                key = dayKey,
                label = label,
                entries = dayEntries,
            )
        }
}

private fun calendarDayKey(cal: Calendar): Long =
    cal.get(Calendar.YEAR) * 1000L + cal.get(Calendar.DAY_OF_YEAR)

@Composable
fun HistoryScreen(
    history: List<HistoryEntryEntity>,
    currentTrackId: String?,
    bottomContentPadding: Dp,
    onClose: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onDeleteTrack: (HistoryEntryEntity) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    val listState = rememberLazyListState()
    var showClearConfirmDialog by remember { mutableStateOf(false) }

    val todayLabel = stringResource(R.string.history_today)
    val yesterdayLabel = stringResource(R.string.history_yesterday)

    val groupedHistory = remember(history, todayLabel, yesterdayLabel) {
        groupHistoryByDay(history, todayLabel, yesterdayLabel)
    }
    val allTracks = remember(groupedHistory) {
        groupedHistory.flatMap { group -> group.entries.map { it.toTrack() } }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(LunaObsidian)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        StarfieldOverlay(dotCount = 32, maxAlpha = 0.44f, seed = 617, speedMultiplier = 0.85f)

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("history_scroll_list"),
            contentPadding = PaddingValues(
                bottom = bottomContentPadding,
            ),
        ) {
            item(key = "history_big_title") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                                .clickable(onClick = onClose)
                                .testTag("history_back_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronLeft,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = LunaTextPrimary,
                                modifier = Modifier.size(24.dp),
                            )
                        }

                        if (history.isNotEmpty()) {
                            TextButton(
                                onClick = { showClearConfirmDialog = true },
                                shape = RoundedCornerShape(20.dp),
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = LunaTextSecondary,
                                ),
                                modifier = Modifier
                                    .background(Color.White.copy(alpha = 0.07f), RoundedCornerShape(20.dp))
                                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
                                    .testTag("clear_history_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = LunaTextSecondary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.history_clear_all),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = LunaTextPrimary,
                                )
                            }
                        }
                    }

                    Text(
                        text = stringResource(R.string.library_history),
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 31.sp),
                        color = LunaTextPrimary,
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .padding(top = 8.dp, bottom = 12.dp),
                    )
                }
            }

            if (groupedHistory.isEmpty()) {
                item(key = "history_empty_state") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 32.dp, vertical = 72.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.06f))
                                .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = LunaTextSecondary,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Text(
                            text = stringResource(R.string.suggestions_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = LunaTextPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = stringResource(R.string.history_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = LunaTextSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                groupedHistory.forEach { group ->
                    item(key = "day_header_${group.key}") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .padding(top = 18.dp, bottom = 6.dp),
                        ) {
                            Text(
                                text = group.label,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.4.sp,
                                ),
                                color = LunaIceCyan,
                                modifier = Modifier.testTag("history_day_header_${group.key}"),
                            )
                            Spacer(Modifier.height(6.dp))
                            HorizontalDivider(color = LunaOutline.copy(alpha = 0.35f))
                        }
                    }

                    items(
                        items = group.entries,
                        key = { "history_${group.key}_${it.id}" },
                    ) { entry ->
                        val track = remember(entry) { entry.toTrack() }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem()
                                .padding(end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TrackListRow(
                                track = track,
                                isCurrent = track.id == currentTrackId,
                                onClick = { onPlayTrack(track, allTracks) },
                                onDownloadClick = null,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = { onDeleteTrack(entry) },
                                modifier = Modifier.testTag("delete_history_btn_${entry.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_delete_history_item),
                                    tint = LunaTextSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            containerColor = LunaSurface,
            title = {
                Text(
                    text = stringResource(R.string.history_clear_confirm_title),
                    color = LunaTextPrimary,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.history_clear_confirm_message),
                    color = LunaTextSecondary,
                )
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text(
                        text = stringResource(R.string.cancel),
                        color = LunaTextSecondary,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirmDialog = false
                        onClearHistory()
                    },
                    modifier = Modifier.testTag("confirm_clear_history_button"),
                ) {
                    Text(
                        text = stringResource(R.string.history_clear),
                        color = LunaIceCyan,
                    )
                }
            },
        )
    }
}
