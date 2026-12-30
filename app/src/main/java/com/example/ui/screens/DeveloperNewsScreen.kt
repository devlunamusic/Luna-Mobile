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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.ui.components.StarfieldOverlay
import com.example.ui.theme.LunaObsidian
import com.example.ui.theme.LunaOutline
import com.example.ui.theme.LunaSurface
import com.example.ui.theme.LunaSurfaceElevated
import com.example.ui.theme.LunaTextPrimary
import com.example.ui.theme.LunaTextSecondary

@Composable
fun DeveloperNewsScreen(
    bottomContentPadding: Dp,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    val listState = rememberLazyListState()

    val whatsNewItems = remember {
        listOf(
            "Full-Screen Playlist Page" to "Dedicated playlist page with dynamic artwork-tinted backdrop, dissolving hero banner, inline song search, save, shuffle, and offline download controls.",
            "Playlist 3-Dot Options Sheet" to "Clean bottom sheet menu with Shuffle, Start radio, Play next, Add to queue, Pin to speed dial, Import playlist, Download, and Share.",
            "Tuned Matte Frosted Glass" to "Refined matte frosted texture across the MiniPlayer, Bottom Navigation Bar, active tab pill, Profile menu, onboarding dialog, and Full Player dock.",
            "Full-page Artist Profiles" to "View top songs (with Show all), albums, singles & EPs, videos, and artist stats powered by NewPipe and InnerTube.",
            "Full-Page Listening History" to "Dedicated day-grouped History page (Today, Yesterday, and dates) with per-track delete and clear-all controls.",
            "High-Resolution Artwork Engine" to "Upgraded artist portrait fetching to maximum quality with balanced color extraction on bright covers.",
        )
    }

    val bugFixItems = remember {
        listOf(
            "Smoother Hero Spotlight Dissolve" to "Rebuilt the Home hero spotlight fade with a seamless multi-stop dissolve into the background and eliminated the dark seam.",
            "Static Skeleton Loading" to "Removed the moving shimmer glow from skeleton placeholders across the app for cleaner, calmer loading states.",
            "Full Player Tap Pass-Through" to "Fixed taps on the Full Player, Lyrics, Artist Profile, and Settings backgrounds leaking through to underlying cards.",
            "Player Spacing & Contrast" to "Tightened the gap between song title and artist name and switched artist, subtitle, and timestamps to crisp white.",
            "Home & Library Cleanup" to "Filtered out user-created Top hits and Video charts collections from Home and removed the duplicate History tab from Library.",
        )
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
        StarfieldOverlay(dotCount = 34, maxAlpha = 0.44f, seed = 829, speedMultiplier = 0.85f)

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("developer_news_list"),
            contentPadding = PaddingValues(
                bottom = bottomContentPadding,
            ),
        ) {
            // Non-sticky back button and big page title
            item(key = "news_big_title") {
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
                                .testTag("developer_news_back_button"),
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
                        text = stringResource(R.string.developer_news_title),
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 31.sp),
                        color = LunaTextPrimary,
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .padding(top = 8.dp, bottom = 14.dp),
                    )
                }
            }

            // Unified card containing Version Details, What's New, and Bugs Fixed
            item(key = "news_combined_card") {
                NewsSectionCard(
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) {
                    // Version details header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.news_version_details),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = LunaTextPrimary,
                                )
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LunaTextSecondary,
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = LunaOutline.copy(alpha = 0.35f))
                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        VersionDetailPill(
                            label = stringResource(R.string.news_installed_version),
                            value = "v${BuildConfig.VERSION_NAME}",
                            modifier = Modifier.weight(1f),
                        )
                        VersionDetailPill(
                            label = stringResource(R.string.news_build_number),
                            value = "#${BuildConfig.VERSION_CODE}",
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(Modifier.height(18.dp))
                    HorizontalDivider(color = LunaOutline.copy(alpha = 0.35f))
                    Spacer(Modifier.height(18.dp))

                    // What's new section
                    NewsCategoryHeader(
                        icon = Icons.Rounded.AutoAwesome,
                        title = stringResource(R.string.news_whats_new),
                    )
                    Spacer(Modifier.height(12.dp))
                    whatsNewItems.forEachIndexed { idx, (heading, detail) ->
                        NewsChangeRow(heading = heading, detail = detail)
                        if (idx < whatsNewItems.lastIndex) {
                            Spacer(Modifier.height(12.dp))
                        }
                    }

                    Spacer(Modifier.height(18.dp))
                    HorizontalDivider(color = LunaOutline.copy(alpha = 0.35f))
                    Spacer(Modifier.height(18.dp))

                    // Bugs fixed section
                    NewsCategoryHeader(
                        icon = Icons.Rounded.BugReport,
                        title = stringResource(R.string.news_bugs_fixed),
                    )
                    Spacer(Modifier.height(12.dp))
                    bugFixItems.forEachIndexed { idx, (heading, detail) ->
                        NewsChangeRow(heading = heading, detail = detail)
                        if (idx < bugFixItems.lastIndex) {
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun NewsSectionCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(LunaSurface.copy(alpha = 0.88f))
            .border(1.dp, LunaOutline.copy(alpha = 0.36f), RoundedCornerShape(22.dp))
            .padding(18.dp),
    ) {
        content()
    }
}

@Composable
private fun VersionDetailPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(LunaSurfaceElevated.copy(alpha = 0.85f))
            .border(0.8.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
            color = LunaTextSecondary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = LunaTextPrimary,
        )
    }
}

@Composable
private fun NewsCategoryHeader(
    icon: ImageVector,
    title: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.11f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = LunaTextPrimary,
        )
    }
}

@Composable
private fun NewsChangeRow(
    heading: String,
    detail: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 7.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.85f)),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = heading,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = LunaTextPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = LunaTextSecondary,
            )
        }
    }
}
