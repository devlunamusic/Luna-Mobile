package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        LikedSongEntity::class,
        HistoryEntryEntity::class,
        LocalPlaylistEntity::class,
        PlaylistTrackEntity::class,
        SubscribedArtistEntity::class,
        DownloadedTrackEntity::class,
        RecentSearchEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class LunaDatabase : RoomDatabase() {
    abstract fun lunaDao(): LunaDao

    companion object {
        @Volatile
        private var instance: LunaDatabase? = null

        fun getInstance(context: Context): LunaDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    LunaDatabase::class.java,
                    "luna_music.db",
                ).build().also { instance = it }
            }
        }
    }
}
