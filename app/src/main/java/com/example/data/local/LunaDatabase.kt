package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        LikedSongEntity::class,
        HistoryEntryEntity::class,
        ClearedListeningTimeEntity::class,
        LocalPlaylistEntity::class,
        PlaylistTrackEntity::class,
        SubscribedArtistEntity::class,
        DownloadedTrackEntity::class,
        RecentSearchEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class LunaDatabase : RoomDatabase() {
    abstract fun lunaDao(): LunaDao

    companion object {
        @Volatile
        private var instance: LunaDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE listening_history ADD COLUMN listenedDurationMs INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "UPDATE listening_history SET listenedDurationMs = CASE WHEN durationMs > 0 THEN durationMs * MAX(playCount, 1) ELSE 0 END",
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `listening_stats` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `artistId` TEXT,
                        `album` TEXT,
                        `albumId` TEXT,
                        `thumbnailUrl` TEXT NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `listenedDurationMs` INTEGER NOT NULL,
                        `isExplicit` INTEGER NOT NULL,
                        `playCount` INTEGER NOT NULL,
                        `lastPlayedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `listening_stats`
                    SELECT `id`, `title`, `artist`, `artistId`, `album`, `albumId`, `thumbnailUrl`,
                           `durationMs`, `listenedDurationMs`, `isExplicit`, `playCount`, `lastPlayedAt`
                    FROM `listening_history`
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cleared_listening_time` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `recordedAt` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT INTO `cleared_listening_time` (`durationMs`, `recordedAt`)
                    SELECT s.`listenedDurationMs`, s.`lastPlayedAt`
                    FROM `listening_stats` s
                    LEFT JOIN `listening_history` h ON s.`id` = h.`id`
                    WHERE h.`id` IS NULL AND s.`listenedDurationMs` > 0
                    """.trimIndent(),
                )
                db.execSQL("DROP TABLE IF EXISTS `listening_stats`")
            }
        }

        fun getInstance(context: Context): LunaDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    LunaDatabase::class.java,
                    "luna_music.db",
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build().also { instance = it }
            }
        }
    }
}
