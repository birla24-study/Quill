package com.yugentech.quill.database.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Removes remote-quota and cloud-sync schema artifacts (`quotas` table and `isSynced` columns
 * on `books` and `user_categories`) for the local-first architecture.
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DROP TABLE IF EXISTS `quotas`")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `user_categories_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, `isSystem` INTEGER NOT NULL)"
        )
        db.execSQL(
            "INSERT INTO `user_categories_new` (`id`, `name`, `sortOrder`, `isSystem`) SELECT `id`, `name`, `sortOrder`, `isSystem` FROM `user_categories`"
        )
        db.execSQL("DROP TABLE `user_categories`")
        db.execSQL("ALTER TABLE `user_categories_new` RENAME TO `user_categories`")

        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `books_new` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `author` TEXT NOT NULL, `coverUrl` TEXT, `downloadStatus` TEXT NOT NULL, `isFavorite` INTEGER NOT NULL, `userCategory` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, `downloadError` TEXT, `progressPercent` REAL NOT NULL, `totalPages` INTEGER NOT NULL, `lastChapterTitle` TEXT, `lastReadTime` INTEGER NOT NULL, `lastChapterIndex` INTEGER NOT NULL, `lastScrollPosition` INTEGER NOT NULL, `lastLocatorJson` TEXT, `spoilerLockEnabled` INTEGER NOT NULL, `fileSizeBytes` INTEGER NOT NULL, `description` TEXT, `subjects` TEXT NOT NULL, `language` TEXT, `downloadUrl` TEXT NOT NULL, `source` TEXT NOT NULL, `localFilePath` TEXT, `chapters` TEXT NOT NULL, PRIMARY KEY(`id`))"""
        )
        db.execSQL(
            """INSERT INTO `books_new` (`id`, `title`, `author`, `coverUrl`, `downloadStatus`, `isFavorite`, `userCategory`, `addedAt`, `downloadError`, `progressPercent`, `totalPages`, `lastChapterTitle`, `lastReadTime`, `lastChapterIndex`, `lastScrollPosition`, `lastLocatorJson`, `spoilerLockEnabled`, `fileSizeBytes`, `description`, `subjects`, `language`, `downloadUrl`, `source`, `localFilePath`, `chapters`) SELECT `id`, `title`, `author`, `coverUrl`, `downloadStatus`, `isFavorite`, `userCategory`, `addedAt`, `downloadError`, `progressPercent`, `totalPages`, `lastChapterTitle`, `lastReadTime`, `lastChapterIndex`, `lastScrollPosition`, `lastLocatorJson`, `spoilerLockEnabled`, `fileSizeBytes`, `description`, `subjects`, `language`, `downloadUrl`, `source`, `localFilePath`, `chapters` FROM `books`"""
        )
        db.execSQL("DROP TABLE `books`")
        db.execSQL("ALTER TABLE `books_new` RENAME TO `books`")
    }
}
