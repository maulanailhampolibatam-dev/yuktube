package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ChannelEntity::class, VideoItemEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class TubeBoxDatabase : RoomDatabase() {
    abstract fun dao(): TubeBoxDao

    companion object {
        @Volatile
        private var INSTANCE: TubeBoxDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE channels ADD COLUMN youtubeChannelId TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE channels ADD COLUMN sourceUrl TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE channels ADD COLUMN defaultTag TEXT NOT NULL DEFAULT 'Belajar'")
                db.execSQL("ALTER TABLE channels ADD COLUMN lastSyncedAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE video_items ADD COLUMN isHiddenInVault INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): TubeBoxDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TubeBoxDatabase::class.java,
                    "yuktube_local.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
