package com.gutenbergreader.gutenberg

import com.gutenbergreader.epub.Xml
import com.gutenbergreader.epub.attr
import com.gutenbergreader.epub.collapseWhitespace
import com.gutenbergreader.epub.localName
import com.gutenbergreader.epub.readText
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.net.URI

data class GutenbergBook(
    val id: Int,
    val title: String,
    val author: String?,
) {
    val coverUrl: String get() = "${GutenbergClient.BASE_URL}/cache/epub/$id/pg$id.cover.medium.jpg"
}

data class SearchPage(
    val books: List<GutenbergBook>,
    /** Absolute URL of the next page of results, or null on the last page. */
    val nextPageUrl: String?,
)

data class AcquisitionLink(val href: String, val type: String, val title: String?)

/** Parses the Atom/OPDS 1.x feeds served at gutenberg.org/ebooks/…opds. */
object OpdsParser {

    private const val ACQUISITION_REL = "http://opds-spec.org/acquisition"
    private val bookIdPattern = Regex("""/ebooks/(\d+)(?:\.opds)?/?$""")
    private val downloadCountPattern = Regex("""^[\d,]+ downloads?$""", RegexOption.IGNORE_CASE)

    /** Search and listing feeds: one entry per book plus a rel="next" link for paging. */
    fun parseSearchFeed(input: InputStream, baseUrl: String): SearchPage {
        val parser = Xml.parser(input)
        val books = mutableListOf<GutenbergBook>()
        var nextPage: String? = null

        var inEntry = false
        var inAuthor = false
        var entryId: String? = null
        var entryTitle: String? = null
        var entryContent: String? = null
        var entryAuthor: String? = null

        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> when (parser.localName) {
                    "entry" -> {
                        inEntry = true
                        entryId = null; entryTitle = null; entryContent = null; entryAuthor = null
                    }
                    "id" -> if (inEntry) entryId = parser.readText().trim()
                    "title" -> if (inEntry) entryTitle = parser.readText().collapseWhitespace()
                    "content" -> if (inEntry) entryContent = parser.readText().collapseWhitespace()
                    "author" -> if (inEntry) inAuthor = true
                    "name" -> if (inAuthor) entryAuthor = parser.readText().collapseWhitespace()
                    "link" -> if (!inEntry && parser.attr("rel") == "next") {
                        nextPage = parser.attr("href")?.let { resolve(baseUrl, it) }
                    }
                }
                XmlPullParser.END_TAG -> when (parser.localName) {
                    "author" -> inAuthor = false
                    "entry" -> {
                        inEntry = false
                        val id = entryId?.let { bookIdPattern.find(it)?.groupValues?.get(1)?.toIntOrNull() }
                        val title = entryTitle
                        if (id != null && !title.isNullOrEmpty()) {
                            val author = entryAuthor
                                ?: entryContent?.takeUnless { it.isEmpty() || downloadCountPattern.matches(it) }
                            books += GutenbergBook(id, title, author)
                        }
                    }
                }
            }
        }
        return SearchPage(books.distinctBy { it.id }, nextPage)
    }

    /** Every acquisition link in a book's detail feed (gutenberg.org/ebooks/<id>.opds). */
    fun parseAcquisitionLinks(input: InputStream, baseUrl: String): List<AcquisitionLink> {
        val parser = Xml.parser(input)
        val links = mutableListOf<AcquisitionLink>()
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG && parser.localName == "link" &&
                parser.attr("rel") == ACQUISITION_REL
            ) {
                val href = parser.attr("href") ?: continue
                links += AcquisitionLink(resolve(baseUrl, href), parser.attr("type").orEmpty(), parser.attr("title"))
            }
        }
        return links.distinctBy { it.href }
    }

    /** Prefers EPUB 3 with images, then EPUB 2 with images, then the no-images edition. */
    fun pickBestEpub(links: List<AcquisitionLink>): String? {
        val epubs = links.filter { it.type.startsWith("application/epub+zip") }
        val preferredSuffixes = listOf(".epub3.images", ".epub.images", ".epub.noimages")
        for (suffix in preferredSuffixes) {
            epubs.firstOrNull { it.href.endsWith(suffix) }?.let { return it.href }
        }
        return epubs.firstOrNull()?.href
    }

    private fun resolve(baseUrl: String, href: String): String =
        runCatching { URI(baseUrl).resolve(href).toString() }.getOrDefault(href)
}
