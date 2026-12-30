package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.HistoryToggleOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.BehaviorPrivacySettings
import com.example.ui.components.StarfieldOverlay
import com.example.ui.theme.DotoFontFamily
import com.example.ui.theme.LunaObsidian
import com.example.ui.theme.LunaOutline
import com.example.ui.theme.LunaSurface
import com.example.ui.theme.LunaSurfaceElevated
import com.example.ui.theme.PlusJakartaSansFontFamily

private val BehaviorIconDark = Color(0xFF14151A)

@Composable
fun BehaviorSettingsScreen(
    settings: BehaviorPrivacySettings,
    dynamicThemeEnabled: Boolean,
    pureBlack: Boolean,
    bottomContentPadding: Dp,
    onClose: () -> Unit,
    onUpdateSettings: (BehaviorPrivacySettings) -> Unit,
    onClearListenHistory: () -> Unit,
    onClearSearchHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    var showClearListenConfirm by remember { mutableStateOf(false) }
    var showClearSearchConfirm by remember { mutableStateOf(false) }

    val bgColor = MaterialTheme.colorScheme.background
    val isLight = bgColor.red * 0.299f + bgColor.green * 0.587f + bgColor.blue * 0.114f > 0.5f
    val useDynamic = dynamicThemeEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val resolvedBg = if (!isLight && !pureBlack && !useDynamic) LunaObsidian else bgColor
    val cardBg = if (isLight || pureBlack || useDynamic) {
        MaterialTheme.colorScheme.surface.copy(alpha = if (isLight) 1f else 0.88f)
    } else {
        LunaSurface.copy(alpha = 0.88f)
    }
    val cardBorder = if (isLight) MaterialTheme.colorScheme.outlineVariant else LunaOutline.copy(alpha = 0.34f)
    val primaryText = MaterialTheme.colorScheme.onBackground
    val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant
    val iconTileColor = when {
        useDynamic -> MaterialTheme.colorScheme.primaryContainer
        isLight -> BehaviorIconDark
        else -> Color.White
    }
    val iconTintColor = when {
        useDynamic -> MaterialTheme.colorScheme.onPrimaryContainer
        isLight -> Color.White
        else -> BehaviorIconDark
    }
    val sectionColor = if (useDynamic) MaterialTheme.colorScheme.primary else primaryText.copy(alpha = 0.90f)
    val dialogBg = if (isLight || pureBlack || useDynamic) MaterialTheme.colorScheme.surface else LunaSurface

    val switchColors = when {
        useDynamic -> SwitchDefaults.colors(
            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            checkedBorderColor = MaterialTheme.colorScheme.primary,
            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
            uncheckedBorderColor = MaterialTheme.colorScheme.outline,
        )
        isLight -> SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = BehaviorIconDark,
            checkedBorderColor = BehaviorIconDark,
            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
            uncheckedBorderColor = MaterialTheme.colorScheme.outline,
        )
        else -> SwitchDefaults.colors(
            checkedThumbColor = BehaviorIconDark,
            checkedTrackColor = Color.White,
            checkedBorderColor = Color.White,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = LunaSurfaceElevated,
            uncheckedBorderColor = LunaOutline.copy(alpha = 0.48f),
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(resolvedBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        if (!isLight) {
            StarfieldOverlay(dotCount = 34, maxAlpha = 0.42f, seed = 613, speedMultiplier = 0.8f)
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("behavior_settings_list"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = bottomContentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "bh_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LunaSettingsBackButton(
                            isLight = isLight,
                            tint = primaryText,
                            onClick = onClose,
                            testTag = "behavior_back_button",
                        )
                    }
                    Text(
                        text = stringResource(R.string.behavior_title),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = DotoFontFamily,
                            fontSize = 31.sp,
                            fontWeight = FontWeight.Black,
                        ),
                        color = primaryText,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp, start = 2.dp),
                    )
                }
            }

            // Listen history
            item(key = "bh_sec_listen") {
                LunaSettingsSectionTitle(stringResource(R.string.behavior_section_listen_history), sectionColor)
            }
            item(key = "bh_pause_listen") {
                LunaSettingsToggleCard(
                    icon = Icons.Rounded.Schedule,
                    title = stringResource(R.string.behavior_pause_listen_history),
                    subtitle = null,
                    checked = settings.pauseListenHistory,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    switchColors = switchColors,
                    onCheckedChange = { onUpdateSettings(settings.copy(pauseListenHistory = it)) },
                    testTag = "behavior_toggle_pause_listen",
                )
            }
            item(key = "bh_clear_listen") {
                LunaSettingsActionCard(
                    icon = Icons.Rounded.HistoryToggleOff,
                    title = stringResource(R.string.behavior_clear_listen_history),
                    subtitle = null,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    showChevron = false,
                    onClick = { showClearListenConfirm = true },
                    testTag = "behavior_clear_listen_card",
                )
            }

            // Search history
            item(key = "bh_sec_search") {
                LunaSettingsSectionTitle(stringResource(R.string.behavior_section_search_history), sectionColor, topPadding = 6.dp)
            }
            item(key = "bh_pause_search") {
                LunaSettingsToggleCard(
                    icon = Icons.Rounded.SearchOff,
                    title = stringResource(R.string.behavior_pause_search_history),
                    subtitle = null,
                    checked = settings.pauseSearchHistory,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    switchColors = switchColors,
                    onCheckedChange = { onUpdateSettings(settings.copy(pauseSearchHistory = it)) },
                    testTag = "behavior_toggle_pause_search",
                )
            }
            item(key = "bh_clear_search") {
                LunaSettingsActionCard(
                    icon = Icons.AutoMirrored.Rounded.Sort,
                    title = stringResource(R.string.behavior_clear_search_history),
                    subtitle = null,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    showChevron = false,
                    onClick = { showClearSearchConfirm = true },
                    testTag = "behavior_clear_search_card",
                )
            }

            // Misc
            item(key = "bh_sec_misc") {
                LunaSettingsSectionTitle(stringResource(R.string.behavior_section_misc), sectionColor, topPadding = 6.dp)
            }
            item(key = "bh_vibration") {
                LunaSettingsToggleCard(
                    icon = Icons.Rounded.Vibration,
                    title = stringResource(R.string.behavior_vibration),
                    subtitle = stringResource(R.string.behavior_vibration_sub),
                    checked = settings.vibrationEnabled,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    switchColors = switchColors,
                    onCheckedChange = { onUpdateSettings(settings.copy(vibrationEnabled = it)) },
                    testTag = "behavior_toggle_vibration",
                )
            }
            item(key = "bh_disable_screenshot") {
                LunaSettingsToggleCard(
                    icon = Icons.Rounded.ScreenLockPortrait,
                    title = stringResource(R.string.behavior_disable_screenshot),
                    subtitle = stringResource(R.string.behavior_disable_screenshot_sub),
                    checked = settings.disableScreenshots,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    switchColors = switchColors,
                    onCheckedChange = { onUpdateSettings(settings.copy(disableScreenshots = it)) },
                    testTag = "behavior_toggle_disable_screenshot",
                )
            }
        }
    }

    if (showClearListenConfirm) {
        AlertDialog(
            onDismissRequest = { showClearListenConfirm = false },
            containerColor = dialogBg,
            title = {
                Text(
                    text = stringResource(R.string.behavior_clear_listen_title),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = DotoFontFamily,
                        fontWeight = FontWeight.Black,
                    ),
                    color = primaryText,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.behavior_clear_listen_message),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = PlusJakartaSansFontFamily),
                    color = secondaryText,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearListenHistory()
                        showClearListenConfirm = false
                    },
                ) {
                    Text(stringResource(R.string.storage_clear_confirm), color = primaryText)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearListenConfirm = false }) {
                    Text(stringResource(R.string.cancel), color = secondaryText)
                }
            },
        )
    }

    if (showClearSearchConfirm) {
        AlertDialog(
            onDismissRequest = { showClearSearchConfirm = false },
            containerColor = dialogBg,
            title = {
                Text(
                    text = stringResource(R.string.behavior_clear_search_title),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = DotoFontFamily,
                        fontWeight = FontWeight.Black,
                    ),
                    color = primaryText,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.behavior_clear_search_message),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = PlusJakartaSansFontFamily),
                    color = secondaryText,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearSearchHistory()
                        showClearSearchConfirm = false
                    },
                ) {
                    Text(stringResource(R.string.storage_clear_confirm), color = primaryText)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearSearchConfirm = false }) {
                    Text(stringResource(R.string.cancel), color = secondaryText)
                }
            },
        )
    }
}
