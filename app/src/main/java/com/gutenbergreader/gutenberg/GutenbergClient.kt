package com.gutenbergreader.gutenberg

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Talks to Project Gutenberg's official OPDS catalog. Only user-initiated requests are
 * made (one search page or one book at a time), as the site asks of client apps.
 */
class GutenbergClient(private val baseUrl: String = BASE_URL) {

    companion object {
        const val BASE_URL = "https://www.gutenberg.org"
        private const val USER_AGENT = "GutenbergReader/1.0 (Android e-book reader)"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val MAX_EPUB_BYTES = 200L * 1024 * 1024
    }

    /** Search by title/author/subject, or the most popular books when [query] is blank. */
    fun searchUrl(query: String?): String =
        if (query.isNullOrBlank()) {
            "$baseUrl/ebooks/search.opds/?sort_order=downloads"
        } else {
            "$baseUrl/ebooks/search.opds/?query=" + URLEncoder.encode(query.trim(), "UTF-8")
        }

    suspend fun search(query: String?): SearchPage = loadPage(searchUrl(query))

    suspend fun loadPage(url: String): SearchPage = withContext(Dispatchers.IO) {
        get(url).useStream { OpdsParser.parseSearchFeed(it, baseUrl) }
    }

    /**
     * Best EPUB download URL for a book, read from its catalog entry.
     *
     * @throws NoEpubEditionException when the catalog lists no EPUB (audio books, for example).
     */
    suspend fun resolveEpubUrl(bookId: Int): String = withContext(Dispatchers.IO) {
        val links = try {
            get("$baseUrl/ebooks/$bookId.opds").useStream { OpdsParser.parseAcquisitionLinks(it, baseUrl) }
        } catch (e: Exception) {
            null
        }
        when (links) {
            // Catalog entry unavailable: try the conventional download address.
            null -> "$baseUrl/ebooks/$bookId.epub3.images"
            else -> OpdsParser.pickBestEpub(links) ?: throw NoEpubEditionException()
        }
    }

    /** The book's page on gutenberg.org, parsed: summary plus every bibliographic field. */
    suspend fun fetchDetails(bookId: Int): GutenbergDetails = withContext(Dispatchers.IO) {
        val html = get("$baseUrl/ebooks/$bookId").useStream { it.readBytes().toString(Charsets.UTF_8) }
        GutenbergPageParser.parse(html, bookId, baseUrl)
    }

    /** Streams [url] into [destination], reporting progress in 0..1 when the size is known. */
    suspend fun download(url: String, destination: File, onProgress: (Float?) -> Unit) {
        withContext(Dispatchers.IO) {
            val connection = get(url)
            try {
                val total = connection.contentLengthLong.takeIf { it > 0 }
                if (total != null && total > MAX_EPUB_BYTES) throw IOException("The book is too large to download")
                destination.parentFile?.mkdirs()
                connection.inputStream.use { input ->
                    destination.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var copied = 0L
                        var lastReported = -1
                        onProgress(if (total != null) 0f else null)
                        while (true) {
                            ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            copied += read
                            if (copied > MAX_EPUB_BYTES) throw IOException("The book is too large to download")
                            if (total != null) {
                                val percent = (copied * 100 / total).toInt()
                                if (percent != lastReported) {
                                    lastReported = percent
                                    onProgress((copied.toFloat() / total).coerceIn(0f, 1f))
                                }
                            }
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
        }
    }

    private fun get(url: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", USER_AGENT)
        val code = try {
            connection.responseCode
        } catch (e: IOException) {
            connection.disconnect()
            throw IOException("Could not reach gutenberg.org. Check your internet connection.", e)
        }
        if (code !in 200..299) {
            connection.disconnect()
            throw IOException(
                when (code) {
                    404 -> "Not found on gutenberg.org"
                    429, 503 -> "gutenberg.org is busy right now. Try again in a moment."
                    else -> "gutenberg.org returned HTTP $code"
                },
            )
        }
        return connection
    }

    private inline fun <T> HttpURLConnection.useStream(block: (java.io.InputStream) -> T): T =
        try {
            inputStream.use(block)
        } finally {
            disconnect()
        }
}

class NoEpubEditionException :
    IOException("This title has no EPUB edition on Project Gutenberg (it may be an audio book).")
