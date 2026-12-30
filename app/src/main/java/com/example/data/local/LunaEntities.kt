package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.Track
import com.example.data.network.InnerTubeClient

@Entity(tableName = "liked_songs")
data class LikedSongEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val artistId: String?,
    val album: String?,
    val albumId: String?,
    val thumbnailUrl: String,
    val durationMs: Long,
    val isExplicit: Boolean,
    val likedAt: Long = System.currentTimeMillis(),
) {
    fun toTrack() = Track(
        id = id,
        title = title,
        artist = artist,
        artistId = artistId,
        album = album,
        albumId = albumId,
        thumbnailUrl = InnerTubeClient.resolveRemoteArtworkUrl(id, thumbnailUrl),
        durationMs = durationMs,
        isExplicit = isExplicit,
        sourceLabel = "Liked Songs",
    )
}

@Entity(tableName = "listening_history")
data class HistoryEntryEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val artistId: String?,
    val album: String?,
    val albumId: String?,
    val thumbnailUrl: String,
    val durationMs: Long,
    val listenedDurationMs: Long = 0L,
    val isExplicit: Boolean,
    val playCount: Int = 1,
    val lastPlayedAt: Long = System.currentTimeMillis(),
) {
    fun toTrack() = Track(
        id = id,
        title = title,
        artist = artist,
        artistId = artistId,
        album = album,
        albumId = albumId,
        thumbnailUrl = InnerTubeClient.resolveRemoteArtworkUrl(id, thumbnailUrl),
        durationMs = durationMs,
        isExplicit = isExplicit,
        sourceLabel = "Recently Played",
    )
}

@Entity(tableName = "cleared_listening_time")
data class ClearedListeningTimeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val durationMs: Long,
    val recordedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "local_playlists")
data class LocalPlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String = "",
    val coverUrl: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackId"],
)
data class PlaylistTrackEntity(
    val playlistId: String,
    val trackId: String,
    val title: String,
    val artist: String,
    val artistId: String?,
    val album: String?,
    val albumId: String?,
    val thumbnailUrl: String,
    val durationMs: Long,
    val isExplicit: Boolean,
    val addedAt: Long = System.currentTimeMillis(),
) {
    fun toTrack(playlistName: String = "Playlist") = Track(
        id = trackId,
        title = title,
        artist = artist,
        artistId = artistId,
        album = album,
        albumId = albumId,
        thumbnailUrl = InnerTubeClient.resolveRemoteArtworkUrl(trackId, thumbnailUrl),
        durationMs = durationMs,
        isExplicit = isExplicit,
        sourceLabel = playlistName,
    )
}

@Entity(tableName = "subscribed_artists")
data class SubscribedArtistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val thumbnailUrl: String,
    val subscribedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "downloaded_tracks")
data class DownloadedTrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val artistId: String?,
    val album: String?,
    val albumId: String?,
    val thumbnailUrl: String,
    val durationMs: Long,
    val isExplicit: Boolean,
    val localFilePath: String,
    val fileSizeBytes: Long,
    val downloadedAt: Long = System.currentTimeMillis(),
) {
    fun toTrack() = Track(
        id = id,
        title = title,
        artist = artist,
        artistId = artistId,
        album = album,
        albumId = albumId,
        thumbnailUrl = InnerTubeClient.resolveRemoteArtworkUrl(id, thumbnailUrl),
        durationMs = durationMs,
        isExplicit = isExplicit,
        sourceLabel = "Offline Downloads",
    )
}

@Entity(tableName = "recent_searches")
data class RecentSearchEntity(
    @PrimaryKey val query: String,
    val searchedAt: Long = System.currentTimeMillis(),
)
