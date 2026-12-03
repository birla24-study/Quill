package com.yugentech.quill.bookDetails.worker

import com.yugentech.quill.bookDetails.model.DownloadError
import com.yugentech.quill.sources.standard.service.StandardApiService
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.yugentech.quill.utils.EpubParser
import com.yugentech.quill.database.dao.BookDao
import com.yugentech.quill.database.model.DownloadStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException
import java.net.ConnectException

class BookDownloadWorker(
    context: Context,
    params: WorkerParameters,
    private val bookDao: BookDao
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val bookId = inputData.getString("BOOK_ID") ?: return@withContext Result.failure()
        val downloadUrl = inputData.getString("DOWNLOAD_URL") ?: return@withContext Result.failure()
        val bookTitle = inputData.getString("BOOK_TITLE") ?: "Unknown"

        val fileName = "$bookId.epub"
        val booksDir = File(applicationContext.filesDir, "books")
        if (!booksDir.exists()) booksDir.mkdirs()
        val file = File(booksDir, fileName)

        var connection: HttpURLConnection? = null
        try {
            bookDao.updateDownloadStatus(bookId, DownloadStatus.DOWNLOADING, null)

            connection = openEpubConnection(downloadUrl)

            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                val errorMsg = when (connection.responseCode) {
                    HttpURLConnection.HTTP_NOT_FOUND -> DownloadError.NOT_FOUND
                    HttpURLConnection.HTTP_FORBIDDEN -> DownloadError.FORBIDDEN
                    HttpURLConnection.HTTP_UNAVAILABLE -> DownloadError.UNAVAILABLE
                    else -> DownloadError.http(connection.responseCode)
                }
                bookDao.updateDownloadStatus(bookId, DownloadStatus.FAILED, errorMsg)
                return@withContext Result.failure()
            }

            val contentType = connection.contentType?.lowercase()
            if (contentType != null && (contentType.startsWith("text/") || contentType.startsWith("application/xhtml"))) {
                Timber.e("Unexpected content type for EPUB download: %s", contentType)
                bookDao.updateDownloadStatus(bookId, DownloadStatus.FAILED, DownloadError.UNEXPECTED)
                return@withContext Result.failure()
            }

            val totalBytes = connection.contentLength.toLong()
            var bytesDownloaded = 0L

            connection.inputStream.use { input ->
                FileOutputStream(file).use { output ->
                    val buffer = ByteArray(8 * 1024)
                    var bytesRead: Int
                    var lastProgressUpdate = 0L

                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        bytesDownloaded += bytesRead

                        val currentTime = System.currentTimeMillis()
                        if (currentTime - lastProgressUpdate > 500) {
                            val progressPercent = if (totalBytes > 0) {
                                (bytesDownloaded.toFloat() / totalBytes.toFloat()) * 100f
                            } else {
                                0f
                            }

                            setProgress(
                                workDataOf(
                                    KEY_PROGRESS_PERCENT to progressPercent,
                                    KEY_BYTES_DOWNLOADED to bytesDownloaded,
                                    KEY_TOTAL_BYTES to totalBytes
                                )
                            )
                            lastProgressUpdate = currentTime
                        }
                    }
                }
            }

            if (!isValidZipArchive(file)) {
                Timber.e("Downloaded file is not a valid EPUB/ZIP archive (size=%d)", file.length())
                if (file.exists()) file.delete()
                bookDao.updateDownloadStatus(bookId, DownloadStatus.FAILED, DownloadError.UNEXPECTED)
                return@withContext Result.failure()
            }

            val parser = EpubParser(applicationContext)
            val parsedData = parser.parse(file.absolutePath, bookTitle)

            val existingBook = bookDao.getBookEntity(bookId)
            if (existingBook != null) {
                val updatedBook = existingBook.copy(
                    localFilePath = file.absolutePath,
                    downloadStatus = DownloadStatus.DOWNLOADED,
                    downloadError = null,
                    fileSizeBytes = file.length(),
                    chapters = parsedData.chapters,
                    totalPages = parsedData.totalPages
                )

                bookDao.insertBook(updatedBook)

                Result.success()
            } else {
                if (file.exists()) file.delete()
                Result.failure()
            }

        } catch (e: Exception) {
            Timber.e(e, "Book download failed")

            if (file.exists()) file.delete()

            return@withContext when (e) {
                is UnknownHostException, is ConnectException -> {
                    // Network issue, let WorkManager retry
                    bookDao.updateDownloadStatus(bookId, DownloadStatus.FAILED, DownloadError.OFFLINE)
                    Result.retry()
                }
                is IOException -> {
                    if (e.message?.contains("ENOSPC", ignoreCase = true) == true) {
                        bookDao.updateDownloadStatus(bookId, DownloadStatus.FAILED, DownloadError.STORAGE)
                    } else {
                        bookDao.updateDownloadStatus(bookId, DownloadStatus.FAILED, DownloadError.NETWORK)
                    }
                    Result.failure()
                }
                else -> {
                    bookDao.updateDownloadStatus(bookId, DownloadStatus.FAILED, DownloadError.UNEXPECTED)
                    Result.failure()
                }
            }
        } finally {
            connection?.disconnect()
        }
    }

    private fun openEpubConnection(initialUrl: String): HttpURLConnection {
        var currentUrl = URL(initialUrl)
        var cookies: String? = null
        repeat(MAX_REDIRECTS + 1) { hop ->
            val connection = openConnectionFollowingRedirects(currentUrl, cookies)
            val contentType = connection.contentType?.lowercase()
            if (connection.responseCode != HttpURLConnection.HTTP_OK || !isHtmlContentType(contentType)) {
                return connection
            }

            val body = connection.inputStream.use { input ->
                val buffer = ByteArray(4096)
                val out = java.io.ByteArrayOutputStream()
                var total = 0
                while (total < MAX_HTML_SNIFF_BYTES) {
                    val read = input.read(buffer, 0, minOf(buffer.size, MAX_HTML_SNIFF_BYTES - total))
                    if (read == -1) break
                    out.write(buffer, 0, read)
                    total += read
                }
                out.toString(Charsets.UTF_8.name())
            }
            val setCookies = connection.headerFields["Set-Cookie"]
                ?.mapNotNull { it.substringBefore(";").takeIf(String::isNotBlank) }
                ?.takeIf { it.isNotEmpty() }
                ?.joinToString("; ")
            if (setCookies != null) cookies = setCookies

            val finalUrl = connection.url
            connection.disconnect()

            val refreshUrl = extractMetaRefreshUrl(body)
                ?: throw IOException("Server returned HTML without a download redirect for $finalUrl")
            if (hop == MAX_REDIRECTS) {
                throw IOException("Exceeded $MAX_REDIRECTS redirects for $initialUrl")
            }
            currentUrl = URL(finalUrl, refreshUrl)
        }
        throw IOException("Exceeded $MAX_REDIRECTS redirects for $initialUrl")
    }

    private fun openConnectionFollowingRedirects(
        initialUrl: URL,
        cookies: String? = null
    ): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECTS + 1) { hop ->
            val connection = (currentUrl.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 15_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", StandardApiService.USER_AGENT)
                setRequestProperty("Accept", "application/epub+zip, application/octet-stream, */*")
                if (!cookies.isNullOrBlank()) {
                    setRequestProperty("Cookie", cookies)
                }
            }
            connection.connect()

            val code = connection.responseCode
            val isRedirect = code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 ||
                code == 308

            if (!isRedirect) return connection

            val location = connection.getHeaderField("Location")
            connection.disconnect()
            if (location.isNullOrBlank() || hop == MAX_REDIRECTS) {
                throw IOException("Invalid or excessive redirects ($code) for $currentUrl")
            }
            currentUrl = URL(currentUrl, location)
        }
        throw IOException("Exceeded $MAX_REDIRECTS redirects for $initialUrl")
    }

    private fun isHtmlContentType(contentType: String?): Boolean =
        contentType != null && (contentType.startsWith("text/html") || contentType.startsWith("application/xhtml"))

    private fun extractMetaRefreshUrl(html: String): String? {
        val metaRegex = Regex("<meta\\b[^>]*>", RegexOption.IGNORE_CASE)
        val httpEquivRegex = Regex("http-equiv\\s*=\\s*[\"']?refresh[\"']?", RegexOption.IGNORE_CASE)
        val contentRegex = Regex("content\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
        val urlRegex = Regex("^\\d+\\s*;\\s*url\\s*=\\s*(.+)$", RegexOption.IGNORE_CASE)

        for (match in metaRegex.findAll(html)) {
            val tag = match.value
            if (!httpEquivRegex.containsMatchIn(tag)) continue
            val content = contentRegex.find(tag)?.groupValues?.getOrNull(1)?.trim() ?: continue
            val rawUrl = urlRegex.find(content)?.groupValues?.getOrNull(1)?.trim() ?: continue
            return rawUrl.trim('"', '\'').replace("&amp;", "&")
        }
        return null
    }

    private fun isValidZipArchive(file: File): Boolean {
        if (!file.exists() || file.length() < 4) return false
        return file.inputStream().use { input ->
            val header = ByteArray(2)
            input.read(header) == 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
        }
    }

    companion object {
        private const val MAX_REDIRECTS = 5
        private const val MAX_HTML_SNIFF_BYTES = 64 * 1024

        /** The progress it reports while the file comes in, read by the book's page. */
        const val KEY_PROGRESS_PERCENT = "PROGRESS_PERCENT"
        const val KEY_BYTES_DOWNLOADED = "BYTES_DOWNLOADED"
        const val KEY_TOTAL_BYTES = "TOTAL_BYTES"
    }
}
