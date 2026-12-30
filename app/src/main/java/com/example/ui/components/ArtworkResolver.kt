package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.local.OfflineMediaStore
import com.example.data.network.InnerTubeClient

val LocalIsOffline = staticCompositionLocalOf { false }
val LocalOfflineMediaStore = staticCompositionLocalOf<OfflineMediaStore?> { null }

/**
 * Resolves artwork strictly according to connectivity mode:
 * - Online mode: NEVER reads offline downloaded artwork from local storage; uses remote HTTPS URLs only.
 * - Offline mode: Prefers locally saved download artwork sidecars when present, falling back to URL.
 */
@Composable
fun rememberArtworkModel(
    mediaId: String?,
    rawUrl: String?,
    allowOfflineLookup: Boolean = true,
    highRes: Boolean = false,
): String {
    val isOffline = LocalIsOffline.current
    val mediaStore = LocalOfflineMediaStore.current
    return remember(mediaId, rawUrl, isOffline, mediaStore, allowOfflineLookup, highRes) {
        if (isOffline && allowOfflineLookup) {
            val offlineFile = mediaId?.takeIf { it.isNotBlank() }?.let { mediaStore?.findArtworkFile(it) }
            if (offlineFile != null) {
                "file://${offlineFile.absolutePath}"
            } else {
                InnerTubeClient.upgradeArtworkUrl(rawUrl.orEmpty(), highRes = highRes)
            }
        } else {
            InnerTubeClient.resolveRemoteArtworkUrl(mediaId, rawUrl, highRes = highRes)
        }
    }
}

/**
 * Builds a Coil [ImageRequest] that shows an already-cached standard-res image immediately
 * via [placeholderMemoryCacheKey] when upgrading to high-res artwork, eliminating blank flashes.
 */
@Composable
fun rememberFastArtworkRequest(
    mediaId: String?,
    rawUrl: String?,
    allowOfflineLookup: Boolean = true,
    highRes: Boolean = false,
): ImageRequest? {
    val context = LocalContext.current
    val primaryUrl = rememberArtworkModel(
        mediaId = mediaId,
        rawUrl = rawUrl,
        allowOfflineLookup = allowOfflineLookup,
        highRes = highRes,
    )
    val stdUrl = if (highRes) {
        rememberArtworkModel(
            mediaId = mediaId,
            rawUrl = rawUrl,
            allowOfflineLookup = allowOfflineLookup,
            highRes = false,
        )
    } else {
        ""
    }
    return remember(context, primaryUrl, stdUrl) {
        if (primaryUrl.isBlank()) return@remember null
        ImageRequest.Builder(context)
            .data(primaryUrl)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(false)
            .apply {
                if (stdUrl.isNotBlank() && stdUrl != primaryUrl) {
                    placeholderMemoryCacheKey(stdUrl)
                }
            }
            .build()
    }
}
