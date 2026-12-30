package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.FrostedBackdropBlurLayer
import com.example.ui.components.MatteGrainOverlay
import com.example.ui.theme.LunaChromeGlassBottom
import com.example.ui.theme.LunaChromeGlassTop
import com.example.ui.theme.LunaChromeMatteFallbackBottom
import com.example.ui.theme.LunaChromeMatteFallbackTop
import com.example.ui.theme.LunaChromePillDarkBottom
import com.example.ui.theme.LunaChromePillDarkFallbackBottom
import com.example.ui.theme.LunaChromePillDarkFallbackTop
import com.example.ui.theme.LunaChromePillDarkTop
import com.example.ui.theme.LunaIceCyan
import com.example.ui.theme.LunaTextPrimary
import com.example.ui.theme.LunaTextSecondary

@Composable
fun DisplayNameOnboardingDialog(
    onSaveName: (String) -> Unit,
    backdropLayer: GraphicsLayer? = null,
    backdropOriginProvider: () -> Offset = { Offset.Zero },
) {
    var name by remember { mutableStateOf("") }
    val cardShape = RoundedCornerShape(28.dp)
    val hasHardwareBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && backdropLayer != null
    var cardOriginInRoot by remember { mutableStateOf(Offset.Zero) }

    // Block back dismissal while first-launch onboarding name prompt is active
    BackHandler(enabled = true) {}

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.28f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .imePadding()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .shadow(
                    elevation = 10.dp,
                    shape = cardShape,
                    ambientColor = Color.Black.copy(alpha = 0.38f),
                    spotColor = Color.Black.copy(alpha = 0.38f),
                )
                .onGloballyPositioned { coords ->
                    cardOriginInRoot = coords.positionInRoot()
                }
                .clip(cardShape)
                .border(
                    width = 0.6.dp,
                    color = Color.White.copy(alpha = 0.13f),
                    shape = cardShape,
                ),
        ) {
            FrostedBackdropBlurLayer(
                backdropLayer = backdropLayer,
                backdropOriginProvider = backdropOriginProvider,
                pillOriginProvider = { cardOriginInRoot },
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
                    .padding(24.dp),
                horizontalAlignment = Alignment.Start,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.verticalGradient(
                                    if (hasHardwareBlur) {
                                        listOf(LunaChromePillDarkTop, LunaChromePillDarkBottom)
                                    } else {
                                        listOf(LunaChromePillDarkFallbackTop, LunaChromePillDarkFallbackBottom)
                                    },
                                ),
                            )
                            .border(
                                width = 0.6.dp,
                                color = Color.White.copy(alpha = 0.13f),
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        MatteGrainOverlay(
                            modifier = Modifier.matchParentSize(),
                            alpha = 0.30f,
                        )
                        Icon(
                            painter = painterResource(R.drawable.ic_luna_moon),
                            contentDescription = stringResource(R.string.brand_luna),
                            tint = LunaTextPrimary,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.brand_luna),
                        style = MaterialTheme.typography.headlineMedium,
                        color = LunaTextPrimary,
                    )
                }

                Spacer(Modifier.height(18.dp))

                Text(
                    text = stringResource(R.string.onboarding_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = LunaTextPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.onboarding_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f),
                )

                Spacer(Modifier.height(18.dp))

                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 28) name = it },
                    label = { Text(stringResource(R.string.onboarding_name_label)) },
                    placeholder = { Text(stringResource(R.string.onboarding_name_placeholder)) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (name.isNotBlank()) onSaveName(name.trim())
                        },
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.White.copy(alpha = 0.68f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.24f),
                        focusedLabelColor = LunaTextPrimary,
                        unfocusedLabelColor = LunaTextSecondary,
                        focusedContainerColor = Color.Black.copy(alpha = 0.24f),
                        unfocusedContainerColor = Color.Black.copy(alpha = 0.18f),
                        focusedTextColor = LunaTextPrimary,
                        unfocusedTextColor = LunaTextPrimary,
                        cursorColor = LunaIceCyan,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onboarding_name_input"),
                )

                Spacer(Modifier.height(20.dp))

                val canContinue = name.isNotBlank()
                val btnShape = RoundedCornerShape(25.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(btnShape)
                        .background(
                            Brush.verticalGradient(
                                if (canContinue) {
                                    if (hasHardwareBlur) {
                                        listOf(LunaChromePillDarkTop, LunaChromePillDarkBottom)
                                    } else {
                                        listOf(LunaChromePillDarkFallbackTop, LunaChromePillDarkFallbackBottom)
                                    }
                                } else {
                                    listOf(
                                        Color.White.copy(alpha = 0.09f),
                                        Color.White.copy(alpha = 0.05f),
                                    )
                                },
                            ),
                        )
                        .border(
                            width = 0.6.dp,
                            color = Color.White.copy(alpha = if (canContinue) 0.18f else 0.10f),
                            shape = btnShape,
                        )
                        .clickable(enabled = canContinue) {
                            onSaveName(name.trim())
                        }
                        .testTag("onboarding_continue_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    if (canContinue) {
                        MatteGrainOverlay(
                            modifier = Modifier.matchParentSize(),
                            alpha = 0.30f,
                        )
                    }
                    Text(
                        text = stringResource(R.string.onboarding_continue),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = if (canContinue) Color.White else Color.White.copy(alpha = 0.45f),
                    )
                }
            }
        }
    }
}
