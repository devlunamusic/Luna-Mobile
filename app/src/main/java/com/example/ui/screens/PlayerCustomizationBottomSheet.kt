package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.PlayerCustomization
import com.example.ui.theme.LunaIceCyan
import com.example.ui.theme.LunaOnIceCyan
import com.example.ui.theme.LunaOutline
import com.example.ui.theme.LunaSurface
import com.example.ui.theme.LunaSurfaceElevated
import com.example.ui.theme.LunaTextPrimary
import com.example.ui.theme.LunaTextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerCustomizationBottomSheet(
    customization: PlayerCustomization,
    onUpdateCustomization: (PlayerCustomization) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LunaSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .width(44.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.35f)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .windowInsetsPadding(WindowInsets.navigationBars),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Customization",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 24.sp,
                    letterSpacing = 0.5.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = LunaTextPrimary,
                modifier = Modifier.padding(bottom = 6.dp),
            )

            // 1. Theme
            CustomizationToggleCard(
                title = "Theme",
                subtitle = if (customization.themeGradient) {
                    "Current: Gradient\nClean art gradient background."
                } else {
                    "Current: Obsidian\nPure deep black background."
                },
                checked = customization.themeGradient,
                onCheckedChange = { onUpdateCustomization(customization.copy(themeGradient = it)) },
                tag = "customization_toggle_theme",
            )

            // 2. Live Background (artwork rotates like Apple Music live background)
            CustomizationToggleCard(
                title = "Live Background",
                subtitle = if (customization.liveBackground) {
                    "Fluid animated artwork backdrop"
                } else {
                    "Static scaled & blurred artwork with solid color"
                },
                checked = customization.liveBackground,
                onCheckedChange = { onUpdateCustomization(customization.copy(liveBackground = it)) },
                tag = "customization_toggle_live_bg",
            )

            // 3. Artwork Canvas (live motion inside square cover frame)
            CustomizationToggleCard(
                title = stringResource(R.string.customization_artwork_canvas_title),
                subtitle = stringResource(
                    if (customization.artworkCanvas) {
                        R.string.customization_artwork_canvas_on_sub
                    } else {
                        R.string.customization_artwork_canvas_off_sub
                    },
                ),
                checked = customization.artworkCanvas,
                onCheckedChange = { onUpdateCustomization(customization.copy(artworkCanvas = it)) },
                tag = "customization_toggle_artwork_canvas",
            )

            // 3. Immersive Mode
            CustomizationToggleCard(
                title = "Immersive Mode",
                subtitle = if (customization.immersiveMode) {
                    "Current: Immersive\nExpanded full-bleed artwork viewport."
                } else {
                    "Current: Standard\nCompact player card."
                },
                checked = customization.immersiveMode,
                onCheckedChange = { onUpdateCustomization(customization.copy(immersiveMode = it)) },
                tag = "customization_toggle_immersive",
            )

            // 4. Codec Info
            CustomizationToggleCard(
                title = "Codec Info",
                subtitle = "Show audio format and sample rate above seekbar",
                checked = customization.codecInfo,
                onCheckedChange = { onUpdateCustomization(customization.copy(codecInfo = it)) },
                tag = "customization_toggle_codec",
            )

            // 5. Ambient Glow
            CustomizationToggleCard(
                title = "Ambient Glow",
                subtitle = "Soft neon light around the player card",
                checked = customization.ambientGlow,
                onCheckedChange = { onUpdateCustomization(customization.copy(ambientGlow = it)) },
                tag = "customization_toggle_glow",
            )

            // 6. Inline Lyrics
            CustomizationToggleCard(
                title = "Inline Lyrics",
                subtitle = "Show current lyric line above seekbar",
                checked = customization.inlineLyrics,
                onCheckedChange = { onUpdateCustomization(customization.copy(inlineLyrics = it)) },
                tag = "customization_toggle_lyrics",
            )

            Text(
                text = "More visual effects coming soon…",
                style = MaterialTheme.typography.bodySmall,
                color = LunaTextSecondary.copy(alpha = 0.65f),
                modifier = Modifier.padding(top = 8.dp, bottom = 22.dp, start = 4.dp),
            )
        }
    }
}

@Composable
private fun CustomizationToggleCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(LunaSurfaceElevated)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = LunaTextPrimary,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                    ),
                    color = LunaTextSecondary,
                )
            }

            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = LunaOnIceCyan,
                    checkedTrackColor = LunaIceCyan,
                    uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
                    uncheckedTrackColor = Color.White.copy(alpha = 0.18f),
                    uncheckedBorderColor = Color.Transparent,
                ),
                modifier = Modifier.testTag(tag),
            )
        }
    }
}
