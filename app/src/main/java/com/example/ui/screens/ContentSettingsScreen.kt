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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Explicit
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.data.local.ContentSettings
import com.example.data.local.MarkedAiTrack
import com.example.ui.components.StarfieldOverlay
import com.example.ui.components.rememberFastArtworkRequest
import com.example.ui.theme.LunaIceCyan
import com.example.ui.theme.LunaObsidian
import com.example.ui.theme.LunaOutline
import com.example.ui.theme.LunaSurface
import com.example.ui.theme.LunaSurfaceElevated
import com.example.ui.theme.LunaTextPrimary
import com.example.ui.theme.LunaTextSecondary

private val APP_LANGUAGE_OPTIONS = listOf(
    "system" to "System default",
    "en" to "English",
    "es" to "Español",
    "fr" to "Français",
    "de" to "Deutsch",
    "pt" to "Português",
    "ja" to "日本語",
    "ko" to "한국어",
    "zh" to "中文",
    "hi" to "हिन्दी",
    "ta" to "தமிழ்",
    "id" to "Bahasa Indonesia",
    "ar" to "العربية",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContentSettingsScreen(
    contentSettings: ContentSettings,
    markedAiTracks: List<MarkedAiTrack>,
    bottomContentPadding: Dp,
    onClose: () -> Unit,
    onUpdateSettings: (ContentSettings) -> Unit,
    onUnmarkAiTrack: (String) -> Unit,
    onClearMarkedAiTracks: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    val listState = rememberLazyListState()
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showMarkedAiSheet by remember { mutableStateOf(false) }

    val currentLanguageLabel = remember(contentSettings.appLanguage) {
        APP_LANGUAGE_OPTIONS.firstOrNull { it.first == contentSettings.appLanguage }?.second
            ?: "System default"
    }

    val markedSubtitle = if (markedAiTracks.isEmpty()) {
        stringResource(R.string.content_marked_ai_none)
    } else {
        stringResource(R.string.content_marked_ai_count, markedAiTracks.size)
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
        StarfieldOverlay(dotCount = 34, maxAlpha = 0.44f, seed = 733, speedMultiplier = 0.85f)

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("content_settings_list"),
            contentPadding = PaddingValues(
                bottom = bottomContentPadding,
            ),
        ) {
            item(key = "content_settings_title") {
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
                    ) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                                .clickable(onClick = onClose)
                                .testTag("content_settings_back_button"),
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

                    Text(
                        text = stringResource(R.string.content_settings_title),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 31.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = LunaTextPrimary,
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .padding(top = 6.dp, bottom = 14.dp),
                    )
                }
            }

            // General section
            item(key = "content_general_section") {
                ContentSectionLabel(text = stringResource(R.string.content_section_general))
                Spacer(Modifier.height(10.dp))

                ContentSelectorCard(
                    icon = Icons.Rounded.Language,
                    title = stringResource(R.string.content_default_app_language),
                    pillText = currentLanguageLabel,
                    onClick = { showLanguageDialog = true },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "content_default_app_language",
                )
                Spacer(Modifier.height(10.dp))

                ContentToggleCard(
                    icon = Icons.Rounded.Explicit,
                    title = stringResource(R.string.content_hide_explicit),
                    checked = contentSettings.hideExplicitContent,
                    onCheckedChange = {
                        onUpdateSettings(contentSettings.copy(hideExplicitContent = it))
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "content_toggle_hide_explicit",
                )
                Spacer(Modifier.height(10.dp))

                ContentToggleCard(
                    icon = Icons.Rounded.PlayCircleOutline,
                    title = stringResource(R.string.content_hide_music_videos),
                    checked = contentSettings.hideMusicVideos,
                    onCheckedChange = {
                        onUpdateSettings(contentSettings.copy(hideMusicVideos = it))
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "content_toggle_hide_videos",
                )
            }

            // AI content filter section
            item(key = "content_ai_filter_section") {
                Spacer(Modifier.height(22.dp))
                ContentSectionLabel(text = stringResource(R.string.content_section_ai_filter))
                Spacer(Modifier.height(10.dp))

                ContentToggleCard(
                    icon = Icons.Rounded.AutoAwesome,
                    title = stringResource(R.string.content_hide_ai),
                    subtitle = stringResource(R.string.content_hide_ai_desc),
                    checked = contentSettings.hideAiContent,
                    onCheckedChange = {
                        onUpdateSettings(contentSettings.copy(hideAiContent = it))
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "content_toggle_hide_ai",
                )
                Spacer(Modifier.height(10.dp))

                ContentActionCard(
                    icon = Icons.Rounded.Block,
                    title = stringResource(R.string.content_manually_marked_ai),
                    subtitle = markedSubtitle,
                    onClick = { showMarkedAiSheet = true },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "content_manually_marked_ai",
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            containerColor = LunaSurface,
            title = {
                Text(
                    text = stringResource(R.string.content_default_app_language),
                    color = LunaTextPrimary,
                )
            },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(APP_LANGUAGE_OPTIONS, key = { it.first }) { (code, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onUpdateSettings(contentSettings.copy(appLanguage = code))
                                    showLanguageDialog = false
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = code == contentSettings.appLanguage,
                                onClick = {
                                    onUpdateSettings(contentSettings.copy(appLanguage = code))
                                    showLanguageDialog = false
                                },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = LunaIceCyan,
                                    unselectedColor = LunaTextSecondary,
                                ),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = LunaTextPrimary,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text(stringResource(R.string.cancel), color = LunaTextSecondary)
                }
            },
        )
    }

    if (showMarkedAiSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showMarkedAiSheet = false },
            sheetState = sheetState,
            containerColor = LunaSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.content_manually_marked_ai),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = LunaTextPrimary,
                    )
                    if (markedAiTracks.isNotEmpty()) {
                        TextButton(onClick = onClearMarkedAiTracks) {
                            Text(
                                text = stringResource(R.string.content_marked_ai_clear_all),
                                color = LunaIceCyan,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))

                if (markedAiTracks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.content_marked_ai_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = LunaTextSecondary,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(markedAiTracks, key = { it.id }) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(LunaSurfaceElevated)
                                    .border(1.dp, LunaOutline.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AsyncImage(
                                    model = rememberFastArtworkRequest(item.id, item.thumbnailUrl),
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.White.copy(alpha = 0.06f)),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = LunaTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = item.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LunaTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                TextButton(
                                    onClick = { onUnmarkAiTrack(item.id) },
                                    modifier = Modifier.testTag("unmark_ai_${item.id}"),
                                ) {
                                    Text(
                                        text = stringResource(R.string.content_marked_ai_unmark),
                                        color = LunaIceCyan,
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

@Composable
private fun ContentSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall.copy(
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        ),
        color = LunaTextPrimary.copy(alpha = 0.90f),
        modifier = Modifier.padding(horizontal = 20.dp),
    )
}

@Composable
private fun ContentSelectorCard(
    icon: ImageVector,
    title: String,
    pillText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(LunaSurface.copy(alpha = 0.88f))
            .border(1.dp, LunaOutline.copy(alpha = 0.34f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color(0xFF14151A),
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = LunaTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(LunaSurfaceElevated)
                    .border(1.dp, LunaOutline.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(
                    text = pillText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = LunaTextPrimary,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = LunaTextSecondary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun ContentToggleCard(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(LunaSurface.copy(alpha = 0.88f))
            .border(1.dp, LunaOutline.copy(alpha = 0.34f), RoundedCornerShape(20.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color(0xFF14151A),
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = LunaTextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = LunaTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF14151A),
                checkedTrackColor = Color.White,
                checkedBorderColor = Color.White,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = LunaSurfaceElevated,
                uncheckedBorderColor = LunaOutline.copy(alpha = 0.48f),
            ),
        )
    }
}

@Composable
private fun ContentActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(LunaSurface.copy(alpha = 0.88f))
            .border(1.dp, LunaOutline.copy(alpha = 0.34f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color(0xFF14151A),
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = LunaTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = LunaTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = LunaTextSecondary,
            modifier = Modifier.size(20.dp),
        )
    }
}
