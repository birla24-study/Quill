package com.yugentech.quill.utils

import android.content.Context
import com.yugentech.quill.database.model.Chapter
import com.yugentech.theme.tokens.AppConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.positions
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
import java.io.File
import java.util.Locale

data class ParsedEpub(
    val totalPages: Int,
    val chapters: List<Chapter>
)

class EpubParser(context: Context) {

    private val appContext = context.applicationContext

    companion object {
        private val PART_REGEX = Regex("^part([\\s\\p{Z}]+|:|$)")
        private val BOOK_VOLUME_REGEX = Regex("^(book|volume)([\\s\\p{Z}]+|:|$)")

        private val ignoredTitles = setOf(
            "titlepage", "imprint", "colophon", "uncopyright",
            "dedication", "epigraph", "endnotes", "bibliography",
            "index", "list of illustrations", "cover", "table of contents",
            "preface", "acknowledgments", "introduction", "loi"
        )

        @Volatile
        private var cachedToolkit: Pair<AssetRetriever, PublicationOpener>? = null

        fun getToolkit(context: Context): Pair<AssetRetriever, PublicationOpener> {
            cachedToolkit?.let { return it }
            return synchronized(this) {
                cachedToolkit?.let { return@synchronized it }
                val appContext = context.applicationContext
                val httpClient = DefaultHttpClient()
                val assetRetriever = AssetRetriever(appContext.contentResolver, httpClient)
                val parser = DefaultPublicationParser(appContext, httpClient, assetRetriever, null)
                val publicationOpener = PublicationOpener(parser, emptyList(), onCreatePublication = {})
                (assetRetriever to publicationOpener).also { cachedToolkit = it }
            }
        }

        suspend fun parsePublication(publication: Publication, bookTitle: String): ParsedEpub {
            val positions: List<Locator> = publication.positions()
            val totalPages = positions.size.coerceAtLeast(1)
            val pageCountsByHref = positions
                .groupingBy { it.href.toString().substringBefore("#") }
                .eachCount()

            val allLinks = flattenLinks(publication.tableOfContents, 0)

            var globalIndex = 0
            val rawEntities = allLinks.mapNotNull { (link, depth) ->
                val title = link.title?.trim() ?: AppConstants.EMPTY
                val lowerTitle = title.lowercase(Locale.ROOT)

                val isJunk = ignoredTitles.contains(lowerTitle)
                val isBookTitle = title.equals(bookTitle, ignoreCase = true)

                if (title.isNotBlank() && !isJunk && !isBookTitle) {
                    val cleanHref = link.href.toString().substringBefore("#")
                    val chapterPageCount = pageCountsByHref[cleanHref] ?: 0

                    Chapter(
                        title = title,
                        href = link.href.toString(),
                        index = globalIndex++,
                        depth = depth,
                        pageCount = chapterPageCount
                    )
                } else {
                    null
                }
            }

            val refinedChapters = rawEntities.map { entity ->
                val lower = entity.title.trim().lowercase(Locale.ROOT)
                val newDepth = when {
                    PART_REGEX.containsMatchIn(lower) -> 0
                    BOOK_VOLUME_REGEX.containsMatchIn(lower) -> 1
                    else -> 2
                }
                entity.copy(depth = newDepth)
            }

            return ParsedEpub(totalPages, refinedChapters)
        }

        private fun flattenLinks(links: List<Link>, depth: Int): List<Pair<Link, Int>> {
            val flatList = mutableListOf<Pair<Link, Int>>()
            for (link in links) {
                flatList.add(link to depth)
                if (link.children.isNotEmpty()) {
                    flatList.addAll(flattenLinks(link.children, depth + 1))
                }
            }
            return flatList
        }
    }

    suspend fun parse(filePath: String, bookTitle: String): ParsedEpub =
        withContext(Dispatchers.IO) {
            val file = File(filePath)
            if (!file.exists()) {
                throw IllegalStateException("EPUB file does not exist: $filePath")
            }

            val (assetRetriever, publicationOpener) = getToolkit(appContext)
            val asset = assetRetriever.retrieve(file).getOrElse { throw Exception("$it") }
            val publication = publicationOpener.open(asset, allowUserInteraction = false)
                .getOrElse { throw Exception("$it") }

            try {
                return@withContext parsePublication(publication, bookTitle)
            } finally {
                publication.close()
            }
        }
}