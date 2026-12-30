package com.example.ui.screens

import android.content.Intent
import android.media.audiofx.AudioEffect
import android.media.audiofx.Equalizer
import android.os.Build
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.SwipeUp
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.AudioQualityOption
import com.example.data.local.PlayerAudioSettings
import com.example.data.local.VideoQualityOption
import com.example.playback.PlayerAudioRuntimeBridge
import com.example.ui.components.StarfieldOverlay
import com.example.ui.theme.DotoFontFamily
import com.example.ui.theme.LunaObsidian
import com.example.ui.theme.LunaOutline
import com.example.ui.theme.LunaSurface
import com.example.ui.theme.LunaSurfaceElevated
import com.example.ui.theme.PlusJakartaSansFontFamily

private val LunaIconDark = Color(0xFF14151A)
private val TRANSITION_SECONDS_OPTIONS = listOf(0, 2, 4, 6, 8, 10, 12)

@Composable
fun PlayerAudioSettingsScreen(
    settings: PlayerAudioSettings,
    dynamicThemeEnabled: Boolean,
    pureBlack: Boolean,
    bottomContentPadding: Dp,
    onClose: () -> Unit,
    onUpdateSettings: (PlayerAudioSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    val context = LocalContext.current
    var showAudioQualityPicker by remember { mutableStateOf(false) }
    var showVideoQualityPicker by remember { mutableStateOf(false) }
    var showTransitionsPicker by remember { mutableStateOf(false) }
    var showEqualizerFallback by remember { mutableStateOf(false) }
    var selectedEqPreset by remember { mutableIntStateOf(PlayerAudioRuntimeBridge.selectedEqPreset) }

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
        isLight -> LunaIconDark
        else -> Color.White
    }
    val iconTintColor = when {
        useDynamic -> MaterialTheme.colorScheme.onPrimaryContainer
        isLight -> Color.White
        else -> LunaIconDark
    }
    val sectionColor = if (useDynamic) MaterialTheme.colorScheme.primary else primaryText.copy(alpha = 0.90f)
    val pillBg = if (isLight || useDynamic) MaterialTheme.colorScheme.surfaceVariant else LunaSurfaceElevated
    val pillBorder = if (isLight) MaterialTheme.colorScheme.outlineVariant else LunaOutline.copy(alpha = 0.35f)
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
            checkedTrackColor = LunaIconDark,
            checkedBorderColor = LunaIconDark,
            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
            uncheckedBorderColor = MaterialTheme.colorScheme.outline,
        )
        else -> SwitchDefaults.colors(
            checkedThumbColor = LunaIconDark,
            checkedTrackColor = Color.White,
            checkedBorderColor = Color.White,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = LunaSurfaceElevated,
            uncheckedBorderColor = LunaOutline.copy(alpha = 0.48f),
        )
    }

    val transitionSummary = if (settings.transitionSeconds <= 0) {
        stringResource(R.string.player_audio_transitions_off)
    } else {
        "Fade ${settings.transitionSeconds}s"
    }
    val audioSourceSummary = if (settings.audioQuality == AudioQualityOption.HIGH) {
        settings.audioSourceLabel
    } else {
        "${settings.audioSourceLabel} • ${settings.audioQuality.label}"
    }

    fun openEqualizer() {
        val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
            putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            val sessionId = PlayerAudioRuntimeBridge.activeAudioSessionId
            if (sessionId > 0) {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
            }
        }
        val canHandle = intent.resolveActivity(context.packageManager) != null
        if (canHandle) {
            runCatching { context.startActivity(intent) }.onFailure { showEqualizerFallback = true }
        } else {
            showEqualizerFallback = true
        }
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
            StarfieldOverlay(dotCount = 34, maxAlpha = 0.42f, seed = 521, speedMultiplier = 0.8f)
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("player_audio_settings_list"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = bottomContentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "pa_header") {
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
                            testTag = "player_audio_back_button",
                        )
                    }
                    Text(
                        text = stringResource(R.string.player_audio_title),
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

            // Lossless / FLAC
            item(key = "pa_sec_lossless") {
                LunaSettingsSectionTitle(stringResource(R.string.player_audio_section_lossless), sectionColor)
            }
            item(key = "pa_audio_quality") {
                LunaSettingsActionCard(
                    icon = Icons.Rounded.GraphicEq,
                    title = stringResource(R.string.player_audio_quality_sources),
                    subtitle = audioSourceSummary,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    onClick = { showAudioQualityPicker = true },
                    testTag = "player_audio_quality_card",
                )
            }

            // Player and audio
            item(key = "pa_sec_audio") {
                LunaSettingsSectionTitle(stringResource(R.string.player_audio_section_audio), sectionColor, topPadding = 6.dp)
            }
            item(key = "pa_skip_silence") {
                LunaSettingsToggleCard(
                    icon = Icons.Rounded.FastForward,
                    title = stringResource(R.string.player_audio_skip_silence),
                    subtitle = null,
                    checked = settings.skipSilence,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    switchColors = switchColors,
                    onCheckedChange = { onUpdateSettings(settings.copy(skipSilence = it)) },
                    testTag = "player_audio_toggle_skip_silence",
                )
            }
            item(key = "pa_normalization") {
                LunaSettingsToggleCard(
                    icon = Icons.Rounded.VolumeUp,
                    title = stringResource(R.string.player_audio_normalization),
                    subtitle = null,
                    checked = settings.audioNormalization,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    switchColors = switchColors,
                    onCheckedChange = { onUpdateSettings(settings.copy(audioNormalization = it)) },
                    testTag = "player_audio_toggle_normalization",
                )
            }
            item(key = "pa_equalizer") {
                LunaSettingsActionCard(
                    icon = Icons.Rounded.Equalizer,
                    title = stringResource(R.string.player_audio_equalizer),
                    subtitle = null,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    onClick = ::openEqualizer,
                    testTag = "player_audio_equalizer_card",
                )
            }

            // Video Player
            item(key = "pa_sec_video") {
                LunaSettingsSectionTitle(stringResource(R.string.player_audio_section_video), sectionColor, topPadding = 6.dp)
            }
            item(key = "pa_yt_video") {
                LunaSettingsToggleCard(
                    icon = Icons.Rounded.OndemandVideo,
                    title = stringResource(R.string.player_audio_yt_video_player),
                    subtitle = stringResource(R.string.player_audio_yt_video_player_sub),
                    checked = settings.youtubeVideoPlayer,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    switchColors = switchColors,
                    onCheckedChange = { onUpdateSettings(settings.copy(youtubeVideoPlayer = it)) },
                    testTag = "player_audio_toggle_yt_video",
                )
            }
            item(key = "pa_video_quality") {
                LunaSettingsPillCard(
                    icon = Icons.Rounded.SlowMotionVideo,
                    title = stringResource(R.string.player_audio_video_quality),
                    pillLabel = settings.videoQuality.label,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    pillBg = pillBg,
                    pillBorder = pillBorder,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    pillTextColor = if (useDynamic) MaterialTheme.colorScheme.primary else primaryText,
                    onClick = { showVideoQualityPicker = true },
                    testTag = "player_audio_video_quality_card",
                )
            }
            item(key = "pa_start_video_mode") {
                LunaSettingsToggleCard(
                    icon = Icons.Rounded.PlayArrow,
                    title = stringResource(R.string.player_audio_start_video_mode),
                    subtitle = stringResource(R.string.player_audio_start_video_mode_sub),
                    checked = settings.startTracksInVideoMode,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    switchColors = switchColors,
                    onCheckedChange = { onUpdateSettings(settings.copy(startTracksInVideoMode = it)) },
                    testTag = "player_audio_toggle_start_video",
                )
            }
            item(key = "pa_keep_screen_on") {
                LunaSettingsToggleCard(
                    icon = Icons.Rounded.Lock,
                    title = stringResource(R.string.player_audio_keep_screen_on),
                    subtitle = stringResource(R.string.player_audio_keep_screen_on_sub),
                    checked = settings.keepScreenOnDuringVideo,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    switchColors = switchColors,
                    onCheckedChange = { onUpdateSettings(settings.copy(keepScreenOnDuringVideo = it)) },
                    testTag = "player_audio_toggle_keep_screen_on",
                )
            }

            // Transitions
            item(key = "pa_sec_transitions") {
                LunaSettingsSectionTitle(stringResource(R.string.player_audio_section_transitions), sectionColor, topPadding = 6.dp)
            }
            item(key = "pa_transitions") {
                LunaSettingsActionCard(
                    icon = Icons.Rounded.GraphicEq,
                    title = stringResource(R.string.player_audio_transitions),
                    subtitle = transitionSummary,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    onClick = { showTransitionsPicker = true },
                    testTag = "player_audio_transitions_card",
                )
            }

            // SponsorBlock
            item(key = "pa_sec_sponsorblock") {
                LunaSettingsSectionTitle(stringResource(R.string.player_audio_section_sponsorblock), sectionColor, topPadding = 6.dp)
            }
            item(key = "pa_sponsorblock") {
                LunaSettingsToggleCard(
                    icon = Icons.Rounded.Block,
                    title = stringResource(R.string.player_audio_use_sponsorblock),
                    subtitle = null,
                    checked = settings.useSponsorBlock,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    switchColors = switchColors,
                    onCheckedChange = { onUpdateSettings(settings.copy(useSponsorBlock = it)) },
                    testTag = "player_audio_toggle_sponsorblock",
                )
            }

            // Player
            item(key = "pa_sec_player") {
                LunaSettingsSectionTitle(stringResource(R.string.player_audio_section_player), sectionColor, topPadding = 6.dp)
            }
            item(key = "pa_auto_bt") {
                LunaSettingsToggleCard(
                    icon = Icons.Rounded.Bluetooth,
                    title = stringResource(R.string.player_audio_auto_bluetooth),
                    subtitle = null,
                    checked = settings.autoStartOnBluetooth,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    switchColors = switchColors,
                    onCheckedChange = { onUpdateSettings(settings.copy(autoStartOnBluetooth = it)) },
                    testTag = "player_audio_toggle_auto_bt",
                )
            }
            item(key = "pa_pause_zero") {
                LunaSettingsToggleCard(
                    icon = Icons.Rounded.VolumeOff,
                    title = stringResource(R.string.player_audio_pause_zero_volume),
                    subtitle = null,
                    checked = settings.pauseWhenVolumeZero,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    switchColors = switchColors,
                    onCheckedChange = { onUpdateSettings(settings.copy(pauseWhenVolumeZero = it)) },
                    testTag = "player_audio_toggle_pause_zero",
                )
            }
            item(key = "pa_auto_skip_err") {
                LunaSettingsToggleCard(
                    icon = Icons.Rounded.FastForward,
                    title = stringResource(R.string.player_audio_auto_skip_error),
                    subtitle = null,
                    checked = settings.autoSkipOnError,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    switchColors = switchColors,
                    onCheckedChange = { onUpdateSettings(settings.copy(autoSkipOnError = it)) },
                    testTag = "player_audio_toggle_auto_skip_error",
                )
            }
            item(key = "pa_keep_cpu") {
                LunaSettingsToggleCard(
                    icon = Icons.Rounded.Lock,
                    title = stringResource(R.string.player_audio_keep_cpu_awake),
                    subtitle = stringResource(R.string.player_audio_keep_cpu_awake_sub),
                    checked = settings.keepCpuAwake,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    switchColors = switchColors,
                    onCheckedChange = { onUpdateSettings(settings.copy(keepCpuAwake = it)) },
                    testTag = "player_audio_toggle_keep_cpu",
                )
            }
            item(key = "pa_low_data") {
                LunaSettingsToggleCard(
                    icon = Icons.Rounded.SignalCellularAlt,
                    title = stringResource(R.string.player_audio_low_data_mode),
                    subtitle = stringResource(R.string.player_audio_low_data_mode_sub),
                    checked = settings.lowDataMode,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    switchColors = switchColors,
                    onCheckedChange = { onUpdateSettings(settings.copy(lowDataMode = it)) },
                    testTag = "player_audio_toggle_low_data",
                )
            }
            item(key = "pa_stop_task_clear") {
                LunaSettingsToggleCard(
                    icon = Icons.Rounded.SwipeUp,
                    title = stringResource(R.string.player_audio_stop_task_clear),
                    subtitle = null,
                    checked = settings.stopOnTaskClear,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    switchColors = switchColors,
                    onCheckedChange = { onUpdateSettings(settings.copy(stopOnTaskClear = it)) },
                    testTag = "player_audio_toggle_stop_task_clear",
                )
            }
        }
    }

    if (showAudioQualityPicker) {
        LunaRadioPickerDialog(
            title = stringResource(R.string.player_audio_quality_sources),
            options = AudioQualityOption.entries.map { it.label },
            selectedIndex = AudioQualityOption.entries.indexOf(settings.audioQuality),
            dialogBg = dialogBg,
            primaryText = primaryText,
            secondaryText = secondaryText,
            accentColor = if (useDynamic) MaterialTheme.colorScheme.primary else primaryText,
            onSelect = { idx ->
                onUpdateSettings(settings.copy(audioQuality = AudioQualityOption.entries[idx]))
                showAudioQualityPicker = false
            },
            onDismiss = { showAudioQualityPicker = false },
        )
    }

    if (showVideoQualityPicker) {
        LunaRadioPickerDialog(
            title = stringResource(R.string.player_audio_video_quality),
            options = VideoQualityOption.entries.map { it.label },
            selectedIndex = VideoQualityOption.entries.indexOf(settings.videoQuality),
            dialogBg = dialogBg,
            primaryText = primaryText,
            secondaryText = secondaryText,
            accentColor = if (useDynamic) MaterialTheme.colorScheme.primary else primaryText,
            onSelect = { idx ->
                onUpdateSettings(settings.copy(videoQuality = VideoQualityOption.entries[idx]))
                showVideoQualityPicker = false
            },
            onDismiss = { showVideoQualityPicker = false },
        )
    }

    if (showTransitionsPicker) {
        val labels = TRANSITION_SECONDS_OPTIONS.map { sec ->
            if (sec == 0) "Off" else "Fade $sec seconds"
        }
        LunaRadioPickerDialog(
            title = stringResource(R.string.player_audio_transitions),
            options = labels,
            selectedIndex = TRANSITION_SECONDS_OPTIONS.indexOf(settings.transitionSeconds).coerceAtLeast(0),
            dialogBg = dialogBg,
            primaryText = primaryText,
            secondaryText = secondaryText,
            accentColor = if (useDynamic) MaterialTheme.colorScheme.primary else primaryText,
            onSelect = { idx ->
                onUpdateSettings(settings.copy(transitionSeconds = TRANSITION_SECONDS_OPTIONS[idx]))
                showTransitionsPicker = false
            },
            onDismiss = { showTransitionsPicker = false },
        )
    }

    if (showEqualizerFallback) {
        val devicePresets = remember {
            val session = PlayerAudioRuntimeBridge.activeAudioSessionId
            if (session > 0) {
                runCatching {
                    val eq = Equalizer(0, session)
                    val names = (0 until eq.numberOfPresets).map { eq.getPresetName(it.toShort()) }
                    eq.release()
                    names
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
        }
        val presetLabels = listOf("Off") + devicePresets.ifEmpty { listOf("Normal") }
        LunaRadioPickerDialog(
            title = stringResource(R.string.player_audio_equalizer),
            subtitle = if (devicePresets.isEmpty()) stringResource(R.string.player_audio_eq_unavailable) else null,
            options = presetLabels,
            selectedIndex = if (selectedEqPreset < 0) 0 else (selectedEqPreset + 1).coerceIn(0, presetLabels.lastIndex),
            dialogBg = dialogBg,
            primaryText = primaryText,
            secondaryText = secondaryText,
            accentColor = if (useDynamic) MaterialTheme.colorScheme.primary else primaryText,
            onSelect = { idx ->
                val chosen = if (idx == 0) -1 else idx - 1
                selectedEqPreset = chosen
                PlayerAudioRuntimeBridge.applyEqPreset(chosen)
                showEqualizerFallback = false
            },
            onDismiss = { showEqualizerFallback = false },
        )
    }
}

@Composable
internal fun LunaSettingsBackButton(
    isLight: Boolean,
    tint: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(40.dp)
            .clip(CircleShape)
            .background(
                if (isLight) MaterialTheme.colorScheme.surfaceVariant
                else Color.White.copy(alpha = 0.08f),
            )
            .border(
                width = 1.dp,
                color = if (isLight) MaterialTheme.colorScheme.outlineVariant
                else Color.White.copy(alpha = 0.14f),
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.ChevronLeft,
            contentDescription = stringResource(R.string.cd_back),
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
internal fun LunaSettingsSectionTitle(
    title: String,
    color: Color,
    topPadding: Dp = 2.dp,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge.copy(
            fontFamily = DotoFontFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        ),
        color = color,
        modifier = Modifier.padding(start = 4.dp, top = topPadding),
    )
}

@Composable
internal fun LunaSettingsToggleCard(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    checked: Boolean,
    cardBg: Color,
    cardBorder: Color,
    iconTileColor: Color,
    iconTintColor: Color,
    primaryText: Color,
    secondaryText: Color,
    switchColors: androidx.compose.material3.SwitchColors,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(cardBg)
            .border(1.dp, cardBorder, RoundedCornerShape(20.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(iconTileColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTintColor,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = primaryText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 12.5.sp,
                        lineHeight = 16.sp,
                    ),
                    color = secondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = switchColors,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
internal fun LunaSettingsActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    cardBg: Color,
    cardBorder: Color,
    iconTileColor: Color,
    iconTintColor: Color,
    primaryText: Color,
    secondaryText: Color,
    onClick: () -> Unit,
    testTag: String,
    showChevron: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(cardBg)
            .border(1.dp, cardBorder, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(iconTileColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTintColor,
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
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 12.5.sp,
                    ),
                    color = secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (showChevron) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = secondaryText,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
internal fun LunaSettingsPillCard(
    icon: ImageVector,
    title: String,
    pillLabel: String,
    cardBg: Color,
    cardBorder: Color,
    iconTileColor: Color,
    iconTintColor: Color,
    pillBg: Color,
    pillBorder: Color,
    primaryText: Color,
    secondaryText: Color,
    pillTextColor: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(cardBg)
            .border(1.dp, cardBorder, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(iconTileColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTintColor,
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
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(pillBg)
                    .border(1.dp, pillBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(
                    text = pillLabel,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = pillTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = secondaryText,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun LunaRadioPickerDialog(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    dialogBg: Color,
    primaryText: Color,
    secondaryText: Color,
    accentColor: Color,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
    subtitle: String? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = dialogBg,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = DotoFontFamily,
                    fontWeight = FontWeight.Black,
                ),
                color = primaryText,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = PlusJakartaSansFontFamily),
                        color = secondaryText,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
                options.forEachIndexed { idx, label ->
                    val selected = idx == selectedIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(idx) }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onSelect(idx) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = accentColor,
                                unselectedColor = secondaryText,
                            ),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = PlusJakartaSansFontFamily,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            color = primaryText,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), color = secondaryText)
            }
        },
    )
}
