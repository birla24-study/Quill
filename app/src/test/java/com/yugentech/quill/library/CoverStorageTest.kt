package com.yugentech.quill.library

import android.content.Context
import com.yugentech.quill.database.dao.BookDao
import com.yugentech.quill.database.entity.BookEntity
import com.yugentech.quill.database.model.BookSource
import com.yugentech.quill.library.cover.CoverStorage
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class CoverStorageTest {

    private lateinit var tempDir: File
    private lateinit var context: Context
    private lateinit var bookDao: BookDao

    @Before
    fun setup() {
        tempDir = Files.createTempDirectory("quill-cover-test").toFile()
        context = mockk(relaxed = true)
        every { context.filesDir } returns tempDir
        bookDao = mockk(relaxed = true)
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `deleteManagedCover deletes files inside covers dir only`() {
        val coversDir = File(tempDir, "covers").apply { mkdirs() }
        val managedCover = File(coversDir, "book_1_custom.jpg").apply { writeText("img") }
        val outsideFile = File(tempDir, "keep_me.epub").apply { writeText("epub") }

        CoverStorage.deleteManagedCover(context, managedCover.absolutePath)
        CoverStorage.deleteManagedCover(context, outsideFile.absolutePath)
        CoverStorage.deleteManagedCover(context, "https://standardebooks.org/ebooks/test/cover.jpg")

        assertFalse(managedCover.exists())
        assertTrue(outsideFile.exists())
    }

    @Test
    fun `updateBookDisplay updates title without changing cover when cover unchanged`() = runTest {
        val existing = BookEntity(
            id = "local_1",
            title = "Old Title",
            author = "Author",
            coverUrl = "https://example.com/cover.jpg",
            downloadUrl = "",
            source = BookSource.USER_IMPORTED
        )
        coEvery { bookDao.getBookEntity("local_1") } returns existing

        val result = CoverStorage.updateBookDisplay(
            context = context,
            bookDao = bookDao,
            bookId = "local_1",
            newTitle = "  New Shelf Title  ",
            newCoverUri = null,
            removeCover = false
        )

        assertTrue(result)
        coVerify {
            bookDao.updateBookDisplay(
                bookId = "local_1",
                title = "New Shelf Title",
                coverUrl = "https://example.com/cover.jpg"
            )
        }
    }

    @Test
    fun `updateBookDisplay clears cover and deletes managed file when removeCover is true`() = runTest {
        val coversDir = File(tempDir, "covers").apply { mkdirs() }
        val managedCover = File(coversDir, "local_1.jpg").apply { writeText("img") }
        val existing = BookEntity(
            id = "local_1",
            title = "My Book",
            author = "Author",
            coverUrl = managedCover.absolutePath,
            downloadUrl = "",
            source = BookSource.USER_IMPORTED
        )
        coEvery { bookDao.getBookEntity("local_1") } returns existing

        val result = CoverStorage.updateBookDisplay(
            context = context,
            bookDao = bookDao,
            bookId = "local_1",
            newTitle = "My Book",
            newCoverUri = null,
            removeCover = true
        )

        assertTrue(result)
        assertFalse(managedCover.exists())
        coVerify {
            bookDao.updateBookDisplay(
                bookId = "local_1",
                title = "My Book",
                coverUrl = null
            )
        }
    }

    @Test
    fun `updateBookDisplay returns false when book does not exist`() = runTest {
        coEvery { bookDao.getBookEntity("missing") } returns null

        val result = CoverStorage.updateBookDisplay(
            context = context,
            bookDao = bookDao,
            bookId = "missing",
            newTitle = "Title",
            newCoverUri = null,
            removeCover = false
        )

        assertFalse(result)
        coVerify(exactly = 0) { bookDao.updateBookDisplay(any(), any(), any()) }
    }
}
