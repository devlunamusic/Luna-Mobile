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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.LyricsSettings
import com.example.data.model.LyricsProvider
import com.example.ui.components.StarfieldOverlay
import com.example.ui.theme.LunaIceCyan
import com.example.ui.theme.LunaObsidian
import com.example.ui.theme.LunaOutline
import com.example.ui.theme.LunaSurface
import com.example.ui.theme.LunaSurfaceElevated
import com.example.ui.theme.LunaTextPrimary
import com.example.ui.theme.LunaTextSecondary
import java.util.Locale

private val LYRICS_TEXT_SIZE_OPTIONS_SP = listOf(18, 20, 22, 24, 26, 28, 30, 32, 36)
private val LYRICS_LINE_SPACING_OPTIONS = listOf(1.0f, 1.15f, 1.3f, 1.45f, 1.6f, 1.8f, 2.0f)

@Composable
fun LyricsSettingsScreen(
    lyricsSettings: LyricsSettings,
    bottomContentPadding: Dp,
    onClose: () -> Unit,
    onUpdateSettings: (LyricsSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    val listState = rememberLazyListState()
    var showTextSizePicker by remember { mutableStateOf(false) }
    var showLineSpacingPicker by remember { mutableStateOf(false) }
    var showPreferredProviderPicker by remember { mutableStateOf(false) }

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
        StarfieldOverlay(dotCount = 34, maxAlpha = 0.44f, seed = 727, speedMultiplier = 0.85f)

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("lyrics_settings_list"),
            contentPadding = PaddingValues(
                bottom = bottomContentPadding,
            ),
        ) {
            item(key = "lyrics_settings_title") {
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
                                .testTag("lyrics_settings_back_button"),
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
                        text = stringResource(R.string.lyrics_settings_title),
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

            // Display section
            item(key = "lyrics_display_section") {
                LyricsSectionLabel(text = stringResource(R.string.lyrics_section_display))
                Spacer(Modifier.height(10.dp))
                LyricsToggleCard(
                    icon = Icons.Rounded.FormatQuote,
                    title = stringResource(R.string.lyrics_change_on_click),
                    checked = lyricsSettings.changeLyricsOnClick,
                    onCheckedChange = {
                        onUpdateSettings(lyricsSettings.copy(changeLyricsOnClick = it))
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "lyrics_toggle_click_seek",
                )
                Spacer(Modifier.height(10.dp))
                LyricsToggleCard(
                    icon = Icons.Rounded.FormatQuote,
                    title = stringResource(R.string.lyrics_auto_scroll),
                    checked = lyricsSettings.autoScrollLyrics,
                    onCheckedChange = {
                        onUpdateSettings(lyricsSettings.copy(autoScrollLyrics = it))
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "lyrics_toggle_auto_scroll",
                )
                Spacer(Modifier.height(10.dp))
                LyricsToggleCard(
                    icon = Icons.Rounded.FormatQuote,
                    title = stringResource(R.string.lyrics_blur_lines),
                    checked = lyricsSettings.blurLyricsLines,
                    onCheckedChange = {
                        onUpdateSettings(lyricsSettings.copy(blurLyricsLines = it))
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "lyrics_toggle_blur",
                )
                Spacer(Modifier.height(10.dp))
                LyricsValueCard(
                    icon = Icons.Rounded.TextFields,
                    title = stringResource(R.string.lyrics_text_size),
                    subtitle = "${lyricsSettings.lyricsTextSizeSp} sp",
                    onClick = { showTextSizePicker = true },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "lyrics_text_size_card",
                )
                Spacer(Modifier.height(10.dp))
                LyricsValueCard(
                    icon = Icons.Rounded.TextFields,
                    title = stringResource(R.string.lyrics_line_spacing),
                    subtitle = formatSpacing(lyricsSettings.lyricsLineSpacing),
                    onClick = { showLineSpacingPicker = true },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "lyrics_line_spacing_card",
                )
            }

            // Providers section (BetterLyrics, YouLyPlus, LRCLIB only)
            item(key = "lyrics_providers_section") {
                Spacer(Modifier.height(22.dp))
                LyricsSectionLabel(text = stringResource(R.string.lyrics_section_providers))
                Spacer(Modifier.height(10.dp))
                LyricsToggleCard(
                    icon = Icons.Rounded.FormatQuote,
                    title = stringResource(R.string.lyrics_enable_betterlyrics),
                    checked = lyricsSettings.enableBetterLyrics,
                    onCheckedChange = {
                        onUpdateSettings(lyricsSettings.copy(enableBetterLyrics = it))
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "lyrics_toggle_betterlyrics",
                )
                Spacer(Modifier.height(10.dp))
                LyricsToggleCard(
                    icon = Icons.Rounded.FormatQuote,
                    title = stringResource(R.string.lyrics_enable_youlyplus),
                    checked = lyricsSettings.enableYouLyPlus,
                    onCheckedChange = {
                        onUpdateSettings(lyricsSettings.copy(enableYouLyPlus = it))
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "lyrics_toggle_youlyplus",
                )
                Spacer(Modifier.height(10.dp))
                LyricsToggleCard(
                    icon = Icons.Rounded.FormatQuote,
                    title = stringResource(R.string.lyrics_enable_lrclib),
                    checked = lyricsSettings.enableLrcLib,
                    onCheckedChange = {
                        onUpdateSettings(lyricsSettings.copy(enableLrcLib = it))
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "lyrics_toggle_lrclib",
                )
                Spacer(Modifier.height(10.dp))
                LyricsValueCard(
                    icon = Icons.Rounded.FormatQuote,
                    title = stringResource(R.string.lyrics_preferred_provider),
                    subtitle = lyricsSettings.preferredProvider.label,
                    onClick = { showPreferredProviderPicker = true },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "lyrics_preferred_provider_card",
                )
            }

            // Romanization section
            item(key = "lyrics_romanization_section") {
                Spacer(Modifier.height(22.dp))
                LyricsSectionLabel(text = stringResource(R.string.lyrics_section_romanization))
                Spacer(Modifier.height(10.dp))
                LyricsToggleCard(
                    icon = Icons.Rounded.FormatQuote,
                    title = stringResource(R.string.lyrics_romanize_japanese),
                    checked = lyricsSettings.romanizeJapanese,
                    onCheckedChange = {
                        onUpdateSettings(lyricsSettings.copy(romanizeJapanese = it))
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "lyrics_toggle_romanize_jp",
                )
                Spacer(Modifier.height(10.dp))
                LyricsToggleCard(
                    icon = Icons.Rounded.FormatQuote,
                    title = stringResource(R.string.lyrics_romanize_korean),
                    checked = lyricsSettings.romanizeKorean,
                    onCheckedChange = {
                        onUpdateSettings(lyricsSettings.copy(romanizeKorean = it))
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "lyrics_toggle_romanize_ko",
                )
                Spacer(Modifier.height(10.dp))
                LyricsToggleCard(
                    icon = Icons.Rounded.FormatQuote,
                    title = stringResource(R.string.lyrics_romanize_chinese),
                    checked = lyricsSettings.romanizeChinese,
                    onCheckedChange = {
                        onUpdateSettings(lyricsSettings.copy(romanizeChinese = it))
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "lyrics_toggle_romanize_zh",
                )
                Spacer(Modifier.height(10.dp))
                LyricsToggleCard(
                    icon = Icons.Rounded.FormatQuote,
                    title = stringResource(R.string.lyrics_romanize_hindi),
                    checked = lyricsSettings.romanizeHindi,
                    onCheckedChange = {
                        onUpdateSettings(lyricsSettings.copy(romanizeHindi = it))
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "lyrics_toggle_romanize_hi",
                )
                Spacer(Modifier.height(10.dp))
                LyricsToggleCard(
                    icon = Icons.Rounded.FormatQuote,
                    title = stringResource(R.string.lyrics_romanize_tamil),
                    checked = lyricsSettings.romanizeTamil,
                    onCheckedChange = {
                        onUpdateSettings(lyricsSettings.copy(romanizeTamil = it))
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    testTag = "lyrics_toggle_romanize_ta",
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showTextSizePicker) {
        LyricsOptionPickerDialog(
            title = stringResource(R.string.lyrics_text_size),
            options = LYRICS_TEXT_SIZE_OPTIONS_SP.map { it to "$it sp" },
            selectedValue = lyricsSettings.lyricsTextSizeSp,
            onSelect = { sp ->
                onUpdateSettings(lyricsSettings.copy(lyricsTextSizeSp = sp))
                showTextSizePicker = false
            },
            onDismiss = { showTextSizePicker = false },
        )
    }

    if (showLineSpacingPicker) {
        LyricsOptionPickerDialog(
            title = stringResource(R.string.lyrics_line_spacing),
            options = LYRICS_LINE_SPACING_OPTIONS.map { it to formatSpacing(it) },
            selectedValue = lyricsSettings.lyricsLineSpacing,
            onSelect = { spacing ->
                onUpdateSettings(lyricsSettings.copy(lyricsLineSpacing = spacing))
                showLineSpacingPicker = false
            },
            onDismiss = { showLineSpacingPicker = false },
        )
    }

    if (showPreferredProviderPicker) {
        LyricsOptionPickerDialog(
            title = stringResource(R.string.lyrics_preferred_provider),
            options = LyricsProvider.entries.map { it to it.label },
            selectedValue = lyricsSettings.preferredProvider,
            onSelect = { provider ->
                onUpdateSettings(lyricsSettings.copy(preferredProvider = provider))
                showPreferredProviderPicker = false
            },
            onDismiss = { showPreferredProviderPicker = false },
        )
    }
}

@Composable
private fun LyricsSectionLabel(text: String) {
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
private fun LyricsToggleCard(
    icon: ImageVector,
    title: String,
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
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = LunaTextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFF454952),
                uncheckedThumbColor = LunaTextSecondary,
                uncheckedTrackColor = LunaSurfaceElevated,
                checkedBorderColor = Color.White.copy(alpha = 0.25f),
                uncheckedBorderColor = LunaOutline,
            ),
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun LyricsValueCard(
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
    }
}

@Composable
private fun <T> LyricsOptionPickerDialog(
    title: String,
    options: List<Pair<T, String>>,
    selectedValue: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LunaSurface,
        title = { Text(text = title, color = LunaTextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                options.forEach { (value, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(value) }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = value == selectedValue,
                            onClick = { onSelect(value) },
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
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), color = LunaTextSecondary)
            }
        },
    )
}

private fun formatSpacing(value: Float): String {
    val formatted = if (value % 1f == 0f) {
        String.format(Locale.US, "%.1f", value)
    } else if ((value * 10f) % 1f == 0f) {
        String.format(Locale.US, "%.1f", value)
    } else {
        String.format(Locale.US, "%.2f", value)
    }
    return "${formatted}x"
}
