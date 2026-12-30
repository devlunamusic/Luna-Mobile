package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MotionPhotosOn
import androidx.compose.material.icons.rounded.Palette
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.data.model.AppearanceSettings
import com.example.data.model.DarkThemeMode
import com.example.data.model.PlayerCustomization
import com.example.ui.components.StarfieldOverlay
import com.example.ui.theme.DotoFontFamily
import com.example.ui.theme.LunaObsidian
import com.example.ui.theme.LunaOutline
import com.example.ui.theme.LunaSurface
import com.example.ui.theme.LunaSurfaceElevated
import com.example.ui.theme.PlusJakartaSansFontFamily

private val AppearanceIconDark = Color(0xFF14151A)

@Composable
fun AppearanceSettingsScreen(
    appearanceSettings: AppearanceSettings,
    customization: PlayerCustomization,
    bottomContentPadding: Dp,
    onClose: () -> Unit,
    onUpdateAppearance: (AppearanceSettings) -> Unit,
    onUpdateCustomization: (PlayerCustomization) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    var showDarkThemePicker by remember { mutableStateOf(false) }

    val bgColor = MaterialTheme.colorScheme.background
    val isLight = bgColor.red * 0.299f + bgColor.green * 0.587f + bgColor.blue * 0.114f > 0.5f
    val useDynamic = appearanceSettings.dynamicThemeEnabled && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
    val cardBg = when {
        isLight -> MaterialTheme.colorScheme.surface
        appearanceSettings.pureBlack -> MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
        useDynamic -> MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
        else -> LunaSurface.copy(alpha = 0.88f)
    }
    val cardBorder = if (isLight) MaterialTheme.colorScheme.outlineVariant else LunaOutline.copy(alpha = 0.34f)
    val primaryText = MaterialTheme.colorScheme.onBackground
    val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant
    val iconTileColor = when {
        useDynamic -> MaterialTheme.colorScheme.primaryContainer
        isLight -> AppearanceIconDark
        else -> Color.White
    }
    val iconTintColor = when {
        useDynamic -> MaterialTheme.colorScheme.onPrimaryContainer
        isLight -> Color.White
        else -> AppearanceIconDark
    }
    val sectionLabelColor = when {
        useDynamic -> MaterialTheme.colorScheme.primary
        else -> primaryText.copy(alpha = 0.90f)
    }
    val pillBg = when {
        isLight -> MaterialTheme.colorScheme.surfaceVariant
        useDynamic -> MaterialTheme.colorScheme.surfaceVariant
        else -> LunaSurfaceElevated
    }
    val pillBorder = if (isLight) MaterialTheme.colorScheme.outlineVariant else LunaOutline.copy(alpha = 0.35f)
    val pillTextColor = if (useDynamic) MaterialTheme.colorScheme.primary else primaryText
    val dialogBg = when {
        isLight -> MaterialTheme.colorScheme.surface
        appearanceSettings.pureBlack -> MaterialTheme.colorScheme.surface
        useDynamic -> MaterialTheme.colorScheme.surface
        else -> LunaSurface
    }
    val resolvedPageBg = if (!isLight && !appearanceSettings.pureBlack && !useDynamic) LunaObsidian else bgColor

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(resolvedPageBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        if (!isLight) {
            StarfieldOverlay(dotCount = 34, maxAlpha = 0.42f, seed = 419, speedMultiplier = 0.8f)
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("appearance_settings_list"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = bottomContentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "appearance_header") {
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
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isLight) MaterialTheme.colorScheme.surfaceVariant
                                    else Color.White.copy(alpha = 0.10f),
                                )
                                .border(
                                    width = 0.8.dp,
                                    color = if (isLight) MaterialTheme.colorScheme.outlineVariant
                                    else Color.White.copy(alpha = 0.14f),
                                    shape = CircleShape,
                                )
                                .clickable(onClick = onClose)
                                .testTag("appearance_back_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronLeft,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = primaryText,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.appearance_title),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = DotoFontFamily,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Black,
                        ),
                        color = primaryText,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp, start = 2.dp),
                    )
                }
            }

            // THEME SECTION (Only requested items: Dynamic theme, Dark theme, Pure black)
            item(key = "appearance_theme_header") {
                Text(
                    text = stringResource(R.string.appearance_section_theme),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = DotoFontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = sectionLabelColor,
                    modifier = Modifier.padding(start = 4.dp, top = 2.dp),
                )
            }

            item(key = "appearance_dynamic_theme") {
                AppearanceToggleCard(
                    icon = Icons.Rounded.Palette,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    title = stringResource(R.string.appearance_dynamic_theme),
                    subtitle = null,
                    checked = appearanceSettings.dynamicThemeEnabled,
                    isLight = isLight,
                    useDynamic = useDynamic,
                    onCheckedChange = { enabled ->
                        onUpdateAppearance(appearanceSettings.copy(dynamicThemeEnabled = enabled))
                    },
                    testTag = "appearance_toggle_dynamic_theme",
                )
            }

            item(key = "appearance_dark_theme") {
                val modeLabel = when (appearanceSettings.darkThemeMode) {
                    DarkThemeMode.FOLLOW_SYSTEM -> stringResource(R.string.appearance_theme_follow_system)
                    DarkThemeMode.LIGHT -> stringResource(R.string.appearance_theme_light)
                    DarkThemeMode.DARK -> stringResource(R.string.appearance_theme_dark)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(cardBg)
                        .border(0.8.dp, cardBorder, RoundedCornerShape(22.dp))
                        .clickable { showDarkThemePicker = true }
                        .padding(horizontal = 16.dp, vertical = 15.dp)
                        .testTag("appearance_dark_theme_card"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                                imageVector = Icons.Rounded.DarkMode,
                                contentDescription = null,
                                tint = iconTintColor,
                                modifier = Modifier.size(24.dp),
                            )
                        }

                        Spacer(Modifier.width(16.dp))

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.appearance_dark_theme),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = primaryText,
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(pillBg)
                                    .border(1.dp, pillBorder, RoundedCornerShape(18.dp))
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = modeLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = pillTextColor,
                                )
                            }
                        }

                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = secondaryText,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }

            item(key = "appearance_pure_black") {
                AppearanceToggleCard(
                    icon = Icons.Rounded.Contrast,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    title = stringResource(R.string.appearance_pure_black),
                    subtitle = null,
                    checked = appearanceSettings.pureBlack,
                    isLight = isLight,
                    useDynamic = useDynamic,
                    onCheckedChange = { enabled ->
                        onUpdateAppearance(appearanceSettings.copy(pureBlack = enabled))
                    },
                    testTag = "appearance_toggle_pure_black",
                )
            }

            // CUSTOMIZATION SECTION (Player & visual customization settings)
            item(key = "appearance_customization_header") {
                Text(
                    text = stringResource(R.string.appearance_section_customization),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = DotoFontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = sectionLabelColor,
                    modifier = Modifier.padding(start = 4.dp, top = 10.dp),
                )
            }

            item(key = "cust_theme_gradient") {
                AppearanceToggleCard(
                    icon = Icons.Rounded.Gradient,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    title = "Player Theme",
                    subtitle = if (customization.themeGradient) {
                        "Gradient — Clean art gradient background"
                    } else {
                        "Obsidian — Pure deep black background"
                    },
                    checked = customization.themeGradient,
                    isLight = isLight,
                    useDynamic = useDynamic,
                    onCheckedChange = { onUpdateCustomization(customization.copy(themeGradient = it)) },
                    testTag = "appearance_toggle_player_theme",
                )
            }

            item(key = "cust_live_bg") {
                AppearanceToggleCard(
                    icon = Icons.Rounded.MotionPhotosOn,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    title = "Live Background",
                    subtitle = if (customization.liveBackground) {
                        "Fluid animated artwork backdrop"
                    } else {
                        "Static scaled & blurred artwork"
                    },
                    checked = customization.liveBackground,
                    isLight = isLight,
                    useDynamic = useDynamic,
                    onCheckedChange = { onUpdateCustomization(customization.copy(liveBackground = it)) },
                    testTag = "appearance_toggle_live_bg",
                )
            }

            item(key = "cust_artwork_canvas") {
                AppearanceToggleCard(
                    icon = Icons.Rounded.AutoAwesome,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    title = stringResource(R.string.customization_artwork_canvas_title),
                    subtitle = stringResource(
                        if (customization.artworkCanvas) {
                            R.string.customization_artwork_canvas_on_sub
                        } else {
                            R.string.customization_artwork_canvas_off_sub
                        },
                    ),
                    checked = customization.artworkCanvas,
                    isLight = isLight,
                    useDynamic = useDynamic,
                    onCheckedChange = { onUpdateCustomization(customization.copy(artworkCanvas = it)) },
                    testTag = "appearance_toggle_artwork_canvas",
                )
            }

            item(key = "cust_immersive_mode") {
                AppearanceToggleCard(
                    icon = Icons.Rounded.Fullscreen,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    title = "Immersive Mode",
                    subtitle = if (customization.immersiveMode) {
                        "Expanded full-bleed artwork viewport"
                    } else {
                        "Compact standard player card"
                    },
                    checked = customization.immersiveMode,
                    isLight = isLight,
                    useDynamic = useDynamic,
                    onCheckedChange = { onUpdateCustomization(customization.copy(immersiveMode = it)) },
                    testTag = "appearance_toggle_immersive",
                )
            }

            item(key = "cust_codec_info") {
                AppearanceToggleCard(
                    icon = Icons.Rounded.GraphicEq,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    title = "Codec Info",
                    subtitle = "Show audio format and sample rate above seekbar",
                    checked = customization.codecInfo,
                    isLight = isLight,
                    useDynamic = useDynamic,
                    onCheckedChange = { onUpdateCustomization(customization.copy(codecInfo = it)) },
                    testTag = "appearance_toggle_codec",
                )
            }

            item(key = "cust_ambient_glow") {
                AppearanceToggleCard(
                    icon = Icons.Rounded.BlurOn,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    title = "Ambient Glow",
                    subtitle = "Soft neon light around the player card",
                    checked = customization.ambientGlow,
                    isLight = isLight,
                    useDynamic = useDynamic,
                    onCheckedChange = { onUpdateCustomization(customization.copy(ambientGlow = it)) },
                    testTag = "appearance_toggle_ambient_glow",
                )
            }

            item(key = "cust_inline_lyrics") {
                AppearanceToggleCard(
                    icon = Icons.Rounded.FormatQuote,
                    iconTileColor = iconTileColor,
                    iconTintColor = iconTintColor,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    title = "Inline Lyrics",
                    subtitle = "Show current lyric line above seekbar",
                    checked = customization.inlineLyrics,
                    isLight = isLight,
                    useDynamic = useDynamic,
                    onCheckedChange = { onUpdateCustomization(customization.copy(inlineLyrics = it)) },
                    testTag = "appearance_toggle_inline_lyrics",
                )
            }
        }
    }

    if (showDarkThemePicker) {
        AlertDialog(
            onDismissRequest = { showDarkThemePicker = false },
            containerColor = dialogBg,
            title = {
                Text(
                    text = stringResource(R.string.appearance_dark_theme),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = DotoFontFamily,
                        fontWeight = FontWeight.Black,
                    ),
                    color = primaryText,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DarkThemeMode.entries.forEach { mode ->
                        val label = when (mode) {
                            DarkThemeMode.FOLLOW_SYSTEM -> stringResource(R.string.appearance_theme_follow_system)
                            DarkThemeMode.LIGHT -> stringResource(R.string.appearance_theme_light)
                            DarkThemeMode.DARK -> stringResource(R.string.appearance_theme_dark)
                        }
                        val selected = mode == appearanceSettings.darkThemeMode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onUpdateAppearance(appearanceSettings.copy(darkThemeMode = mode))
                                    showDarkThemePicker = false
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp)
                                .testTag("dark_theme_option_${mode.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = {
                                    onUpdateAppearance(appearanceSettings.copy(darkThemeMode = mode))
                                    showDarkThemePicker = false
                                },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = sectionLabelColor,
                                    unselectedColor = secondaryText,
                                ),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge.copy(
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
                TextButton(onClick = { showDarkThemePicker = false }) {
                    Text(
                        text = stringResource(R.string.cancel),
                        color = sectionLabelColor,
                    )
                }
            },
        )
    }
}

@Composable
private fun AppearanceToggleCard(
    icon: ImageVector,
    iconTileColor: Color,
    iconTintColor: Color,
    cardBg: Color,
    cardBorder: Color,
    primaryText: Color,
    secondaryText: Color,
    title: String,
    subtitle: String?,
    checked: Boolean,
    isLight: Boolean,
    useDynamic: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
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
            checkedTrackColor = AppearanceIconDark,
            checkedBorderColor = AppearanceIconDark,
            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
            uncheckedBorderColor = MaterialTheme.colorScheme.outline,
        )
        else -> SwitchDefaults.colors(
            checkedThumbColor = AppearanceIconDark,
            checkedTrackColor = Color.White,
            checkedBorderColor = Color.White,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = LunaSurfaceElevated,
            uncheckedBorderColor = LunaOutline.copy(alpha = 0.48f),
        )
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(cardBg)
            .border(0.8.dp, cardBorder, RoundedCornerShape(22.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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

            Spacer(Modifier.width(16.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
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
}
