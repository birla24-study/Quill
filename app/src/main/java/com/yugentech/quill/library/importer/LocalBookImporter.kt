package com.yugentech.quill.library.importer

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.yugentech.quill.database.dao.BookDao
import com.yugentech.quill.database.entity.BookEntity
import com.yugentech.quill.database.model.BookSource
import com.yugentech.quill.database.model.DownloadStatus
import com.yugentech.quill.utils.EpubParser
import com.yugentech.theme.tokens.AppConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.readium.r2.shared.publication.services.cover
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import com.yugentech.quill.R
import com.yugentech.quill.localization.AppStrings

object LocalBookImporter {

    suspend fun importFiles(
        context: Context,
        bookDao: BookDao,
        uris: List<Uri>
    ): List<ImportResult> = withContext(Dispatchers.IO) {
        uris.map { uri -> importSingle(context, bookDao, uri) }
    }

    /** Recursively scans a SAF tree URI for `.epub` files and imports any new ones. */
    suspend fun scanFolder(
        context: Context,
        bookDao: BookDao,
        treeUri: Uri
    ): List<ImportResult> = withContext(Dispatchers.IO) {
        val epubUris = collectEpubUris(context, treeUri)
        if (epubUris.isEmpty()) return@withContext emptyList()
        epubUris.map { uri -> importSingle(context, bookDao, uri) }
    }

    private fun collectEpubUris(context: Context, treeUri: Uri): List<Uri> {
        val epubUris = mutableListOf<Uri>()
        val queue = ArrayDeque<String>()
        queue.add(DocumentsContract.getTreeDocumentId(treeUri))
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )

        while (queue.isNotEmpty()) {
            val parentId = queue.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
            try {
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    while (cursor.moveToNext()) {
                        val docId = cursor.getString(idCol)
                        val name = cursor.getString(nameCol).orEmpty()
                        val mime = cursor.getString(mimeCol).orEmpty()
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            queue.addLast(docId)
                        } else if (mime == "application/epub+zip" || name.endsWith(".epub", ignoreCase = true)) {
                            epubUris.add(DocumentsContract.buildDocumentUriUsingTree(treeUri, docId))
                        }
                    }
                }
            } catch (e: Exception) {
                Timber.w(e, "Failed to scan folder %s", parentId)
            }
        }
        return epubUris
    }

    private suspend fun importSingle(
        context: Context,
        bookDao: BookDao,
        uri: Uri
    ): ImportResult {
        val fileName = resolveFileName(context, uri) ?: "unknown.epub"
        val bookId = "local_${uri.hashCode()}"

        // The same file picked again: stop before copying anything, so the book's file and
        // reading progress stay exactly as they are
        bookDao.getBookEntity(bookId)?.takeIf { it.hasFile() }?.let {
            return ImportResult.AlreadyExists(it.title)
        }

        val importsDir = File(context.filesDir, "imports").also { it.mkdirs() }
        // Copied under a temporary name until it's known not to be a book already in the library
        val tempFile = File(importsDir, "$bookId.importing")

        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output -> input.copyTo(output) }
            } ?: return ImportResult.Failure(fileName, AppStrings.get(R.string.import_error_open_file))

            val httpClient = DefaultHttpClient()
            val assetRetriever = AssetRetriever(context.contentResolver, httpClient)
            val parser = DefaultPublicationParser(context, httpClient, assetRetriever, null)
            val opener = PublicationOpener(parser, emptyList(), onCreatePublication = {})

            val asset = assetRetriever.retrieve(tempFile)
                .getOrElse { return ImportResult.Failure(fileName, AppStrings.get(R.string.import_error_not_epub)) }

            val publication = opener.open(asset, allowUserInteraction = false)
                .getOrElse { return ImportResult.Failure(fileName, AppStrings.get(R.string.import_error_open_epub)) }

            val metadata = publication.metadata
            val title: String
            val author: String
            val existing: BookEntity?
            val description: String?
            val language: String
            val subjects: List<String>
            val cover: Bitmap?
            try {
                title = metadata.title?.trim()
                    ?.ifBlank { null }
                    ?: fileName.removeSuffix(".epub")

                author = metadata.authors
                    .joinToString(" & ") { it.name.trim() }
                    .ifBlank { AppStrings.get(R.string.unknown_author) }

                // Already in the library: this file's own record, or the same book imported from
                // another file. Blocked, unless that book has no file on this device (it came from
                // another device through sync); then this file is attached and its progress kept.
                existing = bookDao.getBookEntity(bookId) ?: bookDao.findImportedBook(title, author)
                if (existing?.hasFile() == true) {
                    return ImportResult.AlreadyExists(existing.title)
                }

                description = metadata.description?.trim()?.ifBlank { null }
                language = metadata.languages.firstOrNull() ?: "en"
                subjects = metadata.subjects.map { it.name.trim() }.filter { it.isNotBlank() }
                cover = publication.cover()
            } finally {
                publication.close()
            }

            val id = existing?.id ?: bookId

            val destFile = File(importsDir, "$id.epub")
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
            }
            val coverUrl = saveCover(context, cover, id)

            val entity = existing?.copy(
                coverUrl = coverUrl ?: existing.coverUrl,
                localFilePath = destFile.absolutePath,
                downloadStatus = DownloadStatus.DOWNLOADED,
                downloadError = null
            ) ?: BookEntity(
                id = id,
                title = title,
                author = author,
                description = description,
                coverUrl = coverUrl,
                downloadUrl = AppConstants.EMPTY,
                source = BookSource.USER_IMPORTED,
                subjects = subjects,
                language = language,
                localFilePath = destFile.absolutePath,
                downloadStatus = DownloadStatus.DOWNLOADED,
                addedAt = System.currentTimeMillis()
            )

            // The chapter list and page count; a book Readium opened is still added without them
            val parsed = runCatching { EpubParser(context).parse(destFile.absolutePath, title) }
                .onFailure { Timber.w(it, "Failed to parse imported book chapters") }
                .getOrNull()

            bookDao.insertBook(
                if (parsed == null) {
                    entity.copy(fileSizeBytes = destFile.length())
                } else {
                    entity.copy(
                        chapters = parsed.chapters,
                        totalPages = parsed.totalPages,
                        fileSizeBytes = destFile.length()
                    )
                }
            )

            ImportResult.Success(id, entity.title)

        } catch (e: Exception) {
            Timber.e(e, "Book import failed")
            ImportResult.Failure(fileName, e.localizedMessage ?: AppStrings.get(R.string.unknown_error))
        } finally {
            // Left behind only when the import stopped before the file was moved into place
            tempFile.delete()
        }
    }

    /** Whether this book's file is on this device. */
    private fun BookEntity.hasFile(): Boolean =
        downloadStatus == DownloadStatus.DOWNLOADED &&
            localFilePath?.let { File(it).exists() } == true

    private fun saveCover(context: Context, bitmap: Bitmap?, bookId: String): String? {
        bitmap ?: return null
        return try {
            val scaled = downscaleCover(bitmap, maxWidth = 600, maxHeight = 900)
            val coversDir = File(context.filesDir, "covers").also { it.mkdirs() }
            val coverFile = File(coversDir, "$bookId.jpg")
            FileOutputStream(coverFile).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }
            if (scaled !== bitmap) scaled.recycle()
            coverFile.absolutePath
        } catch (e: Exception) {
            Timber.w(e, "Failed to save imported book cover")
            null
        }
    }

    private fun downscaleCover(bitmap: Bitmap, maxWidth: Int, maxHeight: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxWidth && height <= maxHeight) return bitmap
        val scale = minOf(maxWidth.toFloat() / width, maxHeight.toFloat() / height)
        val targetWidth = (width * scale).toInt().coerceAtLeast(1)
        val targetHeight = (height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
    }

    private fun resolveFileName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                cursor.moveToFirst()
                cursor.getString(nameIndex)
            }
        } catch (_: Exception) {
            null
        }
    }
}