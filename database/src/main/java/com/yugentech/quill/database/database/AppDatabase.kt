package com.yugentech.quill.database.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.yugentech.quill.database.converter.RoomConverters
import com.yugentech.quill.database.dao.BookDao
import com.yugentech.quill.database.dao.CatalogDao
import com.yugentech.quill.database.dao.CategoryCacheDao
import com.yugentech.quill.database.dao.CategoryDao
import com.yugentech.quill.database.dao.HighlightDao
import com.yugentech.quill.database.dao.ReadingSessionDao
import com.yugentech.quill.database.entity.BookEntity
import com.yugentech.quill.database.entity.CatalogCacheEntity
import com.yugentech.quill.database.entity.CategoryCacheEntity
import com.yugentech.quill.database.entity.CategoryEntity
import com.yugentech.quill.database.entity.ReadingSessionEntity
import com.yugentech.quill.database.entity.UserEntity
import com.yugentech.quill.database.view.LibraryBookView
import com.yugentech.quill.database.dao.UserDao
import com.yugentech.quill.database.entity.HighlightEntity

@Database(
    entities = [
        UserEntity::class,
        BookEntity::class,
        CategoryEntity::class,
        CatalogCacheEntity::class,
        CategoryCacheEntity::class,
        ReadingSessionEntity::class,
        HighlightEntity::class
    ],
    views = [
        LibraryBookView::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(RoomConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun bookDao(): BookDao
    abstract fun categoryDao(): CategoryDao
    abstract fun catalogDao(): CatalogDao
    abstract fun categoryCacheDao(): CategoryCacheDao
    abstract fun readingSessionDao(): ReadingSessionDao
    abstract fun highlightDao(): HighlightDao
}