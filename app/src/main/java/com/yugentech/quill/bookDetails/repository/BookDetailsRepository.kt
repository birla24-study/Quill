package com.yugentech.quill.bookDetails.repository

import android.net.Uri
import com.yugentech.quill.database.entity.BookEntity
import com.yugentech.quill.database.entity.CategoryEntity
import com.yugentech.quill.database.model.Book
import kotlinx.coroutines.flow.Flow

interface BookDetailsRepository {
    fun getBook(bookId: String): Flow<BookEntity?>
    fun getAllCategories(): Flow<List<CategoryEntity>>
    suspend fun isBookInLibrary(bookId: String): Boolean
    suspend fun getBookOnce(bookId: String): BookEntity?
    suspend fun startDownload(book: Book)

    /**
     * How far the book's download has got, 0..1, while its file is coming in and its size is
     * known; null otherwise (not started reporting yet, size unknown, or the file is in and
     * being unpacked).
     */
    fun observeDownloadProgress(bookId: String): Flow<Float?>
    suspend fun removeDownload(bookId: String)
    suspend fun deleteBook(bookId: String)
    suspend fun updateCategory(book: Book, newCategory: String)
    suspend fun updateFavorite(book: Book, isFavorite: Boolean)
    suspend fun updateProgress(bookId: String, progressPercent: Float, chapterIndex: Int)
    suspend fun resetReadingProgress(bookId: String)
    suspend fun removeFromRecent(bookId: String)
    suspend fun updateBookDisplay(
        bookId: String,
        title: String,
        coverUri: Uri?,
        removeCover: Boolean
    ): Boolean
}