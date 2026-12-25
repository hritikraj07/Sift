package com.sift.gallery.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        MediaDecisionEntity::class,
        SortingSessionEntity::class,
        ActionLogEntity::class,
        SafFolderEntity::class,
        KeptFileEntity::class,
        PendingFileDeleteEntity::class,
        MediaHashCacheEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class SiftDatabase : RoomDatabase() {
    abstract fun siftDao(): SiftDao

    companion object {
        @Volatile
        private var instance: SiftDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saf_folders` (
                        `treeUri` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `addedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`treeUri`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `kept_files` (
                        `fileKey` TEXT NOT NULL,
                        `uri` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `keptAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`fileKey`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `media_hash_cache` (
                        `mediaId` INTEGER NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `dateModifiedSec` INTEGER NOT NULL,
                        `sha256` TEXT,
                        `pHash` INTEGER,
                        `dHash` INTEGER,
                        `meanColorRgb` INTEGER,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`mediaId`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pending_file_deletions` (
                        `fileKey` TEXT NOT NULL,
                        `uri` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `extension` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `folderName` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `mediaStoreId` INTEGER,
                        `treeUri` TEXT,
                        `decidedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`fileKey`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): SiftDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SiftDatabase::class.java,
                    "sift_gallery.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
