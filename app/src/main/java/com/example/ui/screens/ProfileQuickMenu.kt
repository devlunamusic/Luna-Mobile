package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.FrostedBackdropBlurLayer
import com.example.ui.components.MatteGrainOverlay
import com.example.ui.theme.LunaAccentDot
import com.example.ui.theme.LunaChromeGlassBottom
import com.example.ui.theme.LunaChromeGlassTop
import com.example.ui.theme.LunaChromeMatteFallbackBottom
import com.example.ui.theme.LunaChromeMatteFallbackTop
import com.example.ui.theme.LunaChromePillDarkBottom
import com.example.ui.theme.LunaChromePillDarkFallbackBottom
import com.example.ui.theme.LunaChromePillDarkFallbackTop
import com.example.ui.theme.LunaChromePillDarkTop
import com.example.ui.theme.LunaTextPrimary
import com.example.ui.theme.LunaTextSecondary

@Composable
fun ProfileQuickMenuOverlay(
    visible: Boolean,
    accentTint: Color,
    hasDeveloperNewsBadge: Boolean,
    backdropLayer: GraphicsLayer? = null,
    backdropOriginProvider: () -> Offset = { Offset.Zero },
    onDismiss: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDeveloperNews: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    BackHandler(enabled = visible) {
        onDismiss()
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(160)),
        exit = fadeOut(animationSpec = tween(140)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.16f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars),
        contentAlignment = Alignment.TopEnd,
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = tween(180)) + scaleIn(
                initialScale = 0.90f,
                transformOrigin = TransformOrigin(0.92f, 0.04f),
                animationSpec = tween(180),
            ),
            exit = fadeOut(animationSpec = tween(140)) + scaleOut(
                targetScale = 0.92f,
                transformOrigin = TransformOrigin(0.92f, 0.04f),
                animationSpec = tween(140),
            ),
            modifier = Modifier.padding(top = 64.dp, end = 16.dp),
        ) {
            val _unusedTint = accentTint
            val cardShape = RoundedCornerShape(28.dp)
            val hasHardwareBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && backdropLayer != null
            var menuOriginInRoot by remember { mutableStateOf(Offset.Zero) }

            Box(
                modifier = Modifier
                    .width(276.dp)
                    .shadow(
                        elevation = 10.dp,
                        shape = cardShape,
                        ambientColor = Color.Black.copy(alpha = 0.38f),
                        spotColor = Color.Black.copy(alpha = 0.38f),
                    )
                    .onGloballyPositioned { coords ->
                        menuOriginInRoot = coords.positionInRoot()
                    }
                    .clip(cardShape)
                    .border(
                        width = 0.6.dp,
                        color = Color.White.copy(alpha = 0.13f),
                        shape = cardShape,
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .testTag("profile_quick_menu"),
            ) {
                FrostedBackdropBlurLayer(
                    backdropLayer = backdropLayer,
                    backdropOriginProvider = backdropOriginProvider,
                    pillOriginProvider = { menuOriginInRoot },
                    modifier = Modifier.matchParentSize(),
                )

                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                colors = if (hasHardwareBlur) {
                                    listOf(LunaChromeGlassTop, LunaChromeGlassBottom)
                                } else {
                                    listOf(LunaChromeMatteFallbackTop, LunaChromeMatteFallbackBottom)
                                },
                            ),
                        ),
                )

                MatteGrainOverlay(
                    modifier = Modifier.matchParentSize(),
                    alpha = 0.41f,
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                ) {

                ProfileQuickMenuItem(
                    icon = Icons.Rounded.History,
                    label = stringResource(R.string.profile_menu_history),
                    showBadgeDot = false,
                    testTag = "profile_menu_history",
                    onClick = {
                        onDismiss()
                        onOpenHistory()
                    },
                )

                ProfileQuickMenuItem(
                    icon = Icons.Rounded.Newspaper,
                    label = stringResource(R.string.profile_menu_news),
                    showBadgeDot = hasDeveloperNewsBadge,
                    testTag = "profile_menu_news",
                    onClick = {
                        onDismiss()
                        onOpenDeveloperNews()
                    },
                )

                    ProfileQuickMenuItem(
                        icon = Icons.Rounded.Settings,
                        label = stringResource(R.string.profile_menu_settings),
                        showBadgeDot = false,
                        testTag = "profile_menu_settings",
                        onClick = {
                            onDismiss()
                            onOpenSettings()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileQuickMenuItem(
    icon: ImageVector,
    label: String,
    showBadgeDot: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = LunaTextPrimary.copy(alpha = 0.88f),
            modifier = Modifier.size(21.dp),
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = LunaTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (showBadgeDot) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(LunaAccentDot),
            )
            Spacer(Modifier.width(10.dp))
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = LunaTextSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}
