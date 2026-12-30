package com.example.data.network

import android.util.LruCache
import com.example.data.model.TrackCanvasResult

/**
 * Coordinates Apple Music Motion Artwork Canvas lookups.
 * Strictly RAM-only LruCache (zero song or video data is ever saved to disk).
 * Hits are cached long-term; empty misses expire quickly so transient failures can recover.
 */
class CanvasMetadataRepository(
    private val appleMusicClient: AppleMusicCanvasClient,
) {
    private data class CachedCanvas(
        val result: TrackCanvasResult,
        val cachedAtMs: Long = System.currentTimeMillis(),
    )

    private val cache = LruCache<String, CachedCanvas>(32)

    fun getCached(trackKey: String): TrackCanvasResult? {
        val entry = cache.get(trackKey) ?: return null
        val ttl = if (entry.result.hasAny) HIT_TTL_MS else MISS_TTL_MS
        return if (System.currentTimeMillis() - entry.cachedAtMs < ttl) {
            entry.result
        } else {
            cache.remove(trackKey)
            null
        }
    }

    fun clearAllCaches() {
        cache.evictAll()
        appleMusicClient.clearTokenCache()
    }

    suspend fun resolveCanvas(
        trackKey: String,
        title: String,
        artist: String,
    ): TrackCanvasResult {
        if (trackKey.isBlank() || title.isBlank()) {
            return TrackCanvasResult(trackKey = trackKey)
        }
        getCached(trackKey)?.let { return it }

        val appleMedia = runCatching { appleMusicClient.fetchCanvas(title, artist) }.getOrNull()
        val result = TrackCanvasResult(
            trackKey = trackKey,
            appleMusic = appleMedia,
        )

        cache.put(trackKey, CachedCanvas(result))
        return result
    }

    companion object {
        private const val HIT_TTL_MS = 30L * 60L * 1000L
        private const val MISS_TTL_MS = 30L * 1000L
    }
}
