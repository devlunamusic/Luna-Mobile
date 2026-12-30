package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LunaDao {
    // Liked songs
    @Query("SELECT * FROM liked_songs ORDER BY likedAt DESC")
    fun observeLikedSongs(): Flow<List<LikedSongEntity>>

    @Query("SELECT id FROM liked_songs")
    fun observeLikedSongIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLikedSong(entity: LikedSongEntity)

    @Query("DELETE FROM liked_songs WHERE id = :trackId")
    suspend fun deleteLikedSong(trackId: String)

    // History
    @Query("SELECT * FROM listening_history ORDER BY lastPlayedAt DESC LIMIT 50")
    fun observeHistory(): Flow<List<HistoryEntryEntity>>

    @Query("SELECT * FROM listening_history WHERE id = :trackId LIMIT 1")
    suspend fun getHistoryEntry(trackId: String): HistoryEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistoryEntry(entry: HistoryEntryEntity)

    @Query("DELETE FROM listening_history WHERE id = :trackId")
    suspend fun deleteHistoryEntry(trackId: String)

    @Query("SELECT * FROM listening_history")
    suspend fun getAllHistoryEntries(): List<HistoryEntryEntity>

    @Query("DELETE FROM listening_history")
    suspend fun clearHistory()

    // Preserved minutes listened from deleted/cleared history entries (durations only, no track stats)
    @Query("SELECT * FROM cleared_listening_time")
    fun observeClearedListeningTime(): Flow<List<ClearedListeningTimeEntity>>

    @Insert
    suspend fun insertClearedListeningTimes(entries: List<ClearedListeningTimeEntity>)

    @Insert
    suspend fun insertClearedListeningTime(entry: ClearedListeningTimeEntity)

    // Playlists
    @Query("SELECT * FROM local_playlists ORDER BY createdAt DESC")
    fun observePlaylists(): Flow<List<LocalPlaylistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: LocalPlaylistEntity)

    @Query("DELETE FROM local_playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: String)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun deleteTracksForPlaylist(playlistId: String)

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY addedAt DESC")
    fun observePlaylistTracks(playlistId: String): Flow<List<PlaylistTrackEntity>>

    @Query("SELECT * FROM playlist_tracks")
    fun observeAllPlaylistTracks(): Flow<List<PlaylistTrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylistTrack(track: PlaylistTrackEntity)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removePlaylistTrack(playlistId: String, trackId: String)

    // Subscribed artists
    @Query("SELECT * FROM subscribed_artists ORDER BY subscribedAt DESC")
    fun observeSubscribedArtists(): Flow<List<SubscribedArtistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubscribedArtist(artist: SubscribedArtistEntity)

    @Query("DELETE FROM subscribed_artists WHERE id = :artistId")
    suspend fun deleteSubscribedArtist(artistId: String)

    // Offline downloads
    @Query("SELECT * FROM downloaded_tracks ORDER BY downloadedAt DESC")
    fun observeDownloads(): Flow<List<DownloadedTrackEntity>>

    @Query("SELECT * FROM downloaded_tracks WHERE id = :trackId LIMIT 1")
    suspend fun getDownloadById(trackId: String): DownloadedTrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownload(download: DownloadedTrackEntity)

    @Query("DELETE FROM downloaded_tracks WHERE id = :trackId")
    suspend fun deleteDownload(trackId: String)

    @Query("DELETE FROM downloaded_tracks")
    suspend fun deleteAllDownloads()

    // Recent searches
    @Query("SELECT * FROM recent_searches ORDER BY searchedAt DESC LIMIT 12")
    fun observeRecentSearches(): Flow<List<RecentSearchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecentSearch(search: RecentSearchEntity)

    @Query("DELETE FROM recent_searches WHERE query = :query")
    suspend fun deleteRecentSearch(query: String)

    @Query("DELETE FROM recent_searches")
    suspend fun clearRecentSearches()
}
