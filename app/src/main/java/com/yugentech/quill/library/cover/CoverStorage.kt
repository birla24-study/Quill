package com.yugentech.quill.library.cover

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import com.yugentech.quill.database.dao.BookDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Manages locally stored book cover images in `filesDir/covers/`.
 * Used for both EPUB-extracted covers during import and user-selected shelf covers.
 */
object CoverStorage {

    private const val COVERS_DIR_NAME = "covers"
    private const val MAX_COVER_WIDTH = 600
    private const val MAX_COVER_HEIGHT = 900
    private const val JPEG_QUALITY = 85

    /** Saves an extracted EPUB cover bitmap for [bookId] and returns its absolute file path. */
    fun saveCoverBitmap(context: Context, bitmap: Bitmap?, bookId: String): String? {
        bitmap ?: return null
        val file = File(coversDir(context), "${safeFileName(bookId)}.jpg")
        return writeDownscaledJpeg(bitmap, file, recycleInput = false)
    }

    /**
     * Decodes an image from [uri], rotates/downscales it to cover dimensions, writes a unique
     * JPEG file in `filesDir/covers/`, and returns its absolute path or null on failure.
     */
    fun saveCoverFromUri(context: Context, uri: Uri, bookId: String): String? {
        val bitmap = decodeBitmapFromUri(context, uri) ?: return null
        // A unique filename per edit ensures Coil's cache key changes and reloads immediately.
        val uniqueSuffix = "${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
        val file = File(coversDir(context), "${safeFileName(bookId)}_custom_$uniqueSuffix.jpg")
        return writeDownscaledJpeg(bitmap, file, recycleInput = true)
    }

    /** Deletes [coverPath] only if it is a file inside the app-managed `covers/` directory. */
    fun deleteManagedCover(context: Context, coverPath: String?) {
        if (coverPath.isNullOrBlank()) return
        runCatching {
            val file = File(coverPath)
            val managedRoot = coversDir(context).canonicalFile
            val canonicalTarget = file.canonicalFile
            if (canonicalTarget.parentFile == managedRoot && canonicalTarget.isFile) {
                canonicalTarget.delete()
            }
        }.onFailure {
            Timber.w(it, "Failed to delete managed cover: %s", coverPath)
        }
    }

    /**
     * Updates the shelf title and/or cover for [bookId] in Room without touching the EPUB file.
     * Returns true if the update succeeded, or false if the book wasn't found or saving the new
     * cover image failed.
     */
    suspend fun updateBookDisplay(
        context: Context,
        bookDao: BookDao,
        bookId: String,
        newTitle: String,
        newCoverUri: Uri?,
        removeCover: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        val existing = bookDao.getBookEntity(bookId) ?: return@withContext false
        val resolvedTitle = newTitle.trim().ifEmpty { existing.title }

        val resolvedCoverUrl: String? = when {
            removeCover -> null
            newCoverUri != null -> saveCoverFromUri(context, newCoverUri, bookId)
                ?: return@withContext false
            else -> existing.coverUrl
        }

        bookDao.updateBookDisplay(
            bookId = bookId,
            title = resolvedTitle,
            coverUrl = resolvedCoverUrl
        )

        if (existing.coverUrl != resolvedCoverUrl) {
            deleteManagedCover(context, existing.coverUrl)
        }
        true
    }

    private fun coversDir(context: Context): File =
        File(context.filesDir, COVERS_DIR_NAME).also { it.mkdirs() }

    private fun safeFileName(bookId: String): String =
        bookId.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "book" }

    private fun writeDownscaledJpeg(
        bitmap: Bitmap,
        destFile: File,
        recycleInput: Boolean
    ): String? {
        return try {
            val scaled = downscaleCover(bitmap, MAX_COVER_WIDTH, MAX_COVER_HEIGHT)
            FileOutputStream(destFile).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            }
            if (scaled !== bitmap) {
                scaled.recycle()
            }
            if (recycleInput && !bitmap.isRecycled) {
                bitmap.recycle()
            }
            destFile.absolutePath
        } catch (e: Exception) {
            Timber.w(e, "Failed to save book cover to %s", destFile.name)
            destFile.delete()
            if (recycleInput && !bitmap.isRecycled) {
                bitmap.recycle()
            }
            null
        }
    }

    private fun decodeBitmapFromUri(context: Context, uri: Uri): Bitmap? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    // Software allocator is required so downscaling and JPEG compression work reliably.
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val (w, h) = info.size.width to info.size.height
                    if (w > MAX_COVER_WIDTH || h > MAX_COVER_HEIGHT) {
                        val scale = minOf(
                            MAX_COVER_WIDTH.toFloat() / w,
                            MAX_COVER_HEIGHT.toFloat() / h
                        )
                        decoder.setTargetSize(
                            (w * scale).toInt().coerceAtLeast(1),
                            (h * scale).toInt().coerceAtLeast(1)
                        )
                    }
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
                val sampleSize = calculateInSampleSize(
                    bounds.outWidth,
                    bounds.outHeight,
                    MAX_COVER_WIDTH,
                    MAX_COVER_HEIGHT
                )
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: return null

                val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL

                applyExifOrientation(raw, orientation)
            }
        } catch (e: Exception) {
            Timber.w(e, "Failed to decode cover image from URI")
            null
        }
    }

    private fun calculateInSampleSize(
        width: Int,
        height: Int,
        reqWidth: Int,
        reqHeight: Int
    ): Int {
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }
            else -> return bitmap
        }
        val transformed = Bitmap.createBitmap(
            bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true
        )
        if (transformed !== bitmap) bitmap.recycle()
        return transformed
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
}
