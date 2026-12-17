package com.linkdrop.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [DownloadEntity::class, StickerPackEntity::class, StickerItemEntity::class],
    version = 5,
    exportSchema = false
)
abstract class LinkDropDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun stickerDao(): StickerDao

    companion object {
        @Volatile
        private var instance: LinkDropDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sticker_packs` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `publisher` TEXT NOT NULL,
                        `isAnimated` INTEGER NOT NULL,
                        `trayIconFile` TEXT NOT NULL,
                        `imageDataVersion` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sticker_items` (
                        `id` TEXT NOT NULL,
                        `packId` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `emojis` TEXT NOT NULL,
                        `fileSizeBytes` INTEGER NOT NULL,
                        `isAnimated` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`packId`) REFERENCES `sticker_packs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sticker_items_packId` ON `sticker_items` (`packId`)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `priority` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `thumbnailUrl` TEXT")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sticker_packs` ADD COLUMN `hasSound` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `sticker_items` ADD COLUMN `soundFileName` TEXT")
                db.execSQL("ALTER TABLE `sticker_items` ADD COLUMN `soundFileSizeBytes` INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): LinkDropDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    LinkDropDatabase::class.java,
                    "linkdrop.db"
                ).addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5
                ).build().also { instance = it }
            }
        }
    }
}