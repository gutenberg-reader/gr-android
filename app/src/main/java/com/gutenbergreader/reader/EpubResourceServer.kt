package com.gutenbergreader.reader

import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import com.gutenbergreader.epub.EpubBook
import java.io.ByteArrayInputStream

/**
 * Serves an opened EPUB to a WebView under a virtual https origin, so relative links,
 * stylesheets, images and fonts inside the book resolve naturally. Requests for any other
 * host are refused: books are rendered offline and cannot phone home.
 */
class EpubResourceServer(
    private val book: EpubBook,
    private val readerScript: ByteArray,
    initialCss: String,
) {
    /**
     * Stylesheet put into each chapter as it is served. The reader screen sets it, because
     * the layout depends on the window size (two pages only fit on a tablet-sized one).
     * Read on WebView loader threads, hence volatile.
     */
    @Volatile
    var css: String = initialCss

    companion object {
        /** Reserved for app-local content by androidx.webkit; never resolves on the network. */
        const val HOST = "appassets.androidplatform.net"
        private const val BOOK_PREFIX = "/book/"
        private const val READER_SCRIPT_PATH = "/__reader__/reader.js"

        fun urlFor(path: String, fragment: String? = null): String {
            val encodedPath = path.split('/').joinToString("/") { Uri.encode(it) }
            val base = "https://$HOST$BOOK_PREFIX$encodedPath"
            return if (fragment.isNullOrEmpty()) base else base + "#" + Uri.encode(fragment)
        }

        /** The zip path a URL points to, or null if it is not a book URL. */
        fun bookPathOf(url: Uri): String? {
            if (url.host != HOST) return null
            val path = url.path ?: return null
            return if (path.startsWith(BOOK_PREFIX)) path.removePrefix(BOOK_PREFIX) else null
        }

        private val textTypes = setOf(
            "application/xhtml+xml", "text/html", "text/css", "application/javascript",
            "text/javascript", "image/svg+xml", "application/xml", "text/xml", "text/plain",
        )

        fun guessMediaType(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
            "xhtml", "xht", "xml" -> "application/xhtml+xml"
            "html", "htm" -> "text/html"
            "css" -> "text/css"
            "js" -> "application/javascript"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "svg" -> "image/svg+xml"
            "ttf" -> "font/ttf"
            "otf" -> "font/otf"
            "woff" -> "font/woff"
            "woff2" -> "font/woff2"
            "mp3" -> "audio/mpeg"
            "mp4" -> "video/mp4"
            else -> "application/octet-stream"
        }
    }

    fun handle(request: WebResourceRequest): WebResourceResponse {
        val url = request.url
        if (url.host != HOST) return error(403, "Forbidden")
        return try {
            when (val path = url.path.orEmpty()) {
                READER_SCRIPT_PATH -> ok("application/javascript", readerScript)
                else -> {
                    val bookPath = bookPathOf(url) ?: return error(404, "Not Found")
                    serveBookResource(bookPath) ?: error(404, "Not Found: $path")
                }
            }
        } catch (e: Exception) {
            // The book may have been closed while the WebView was still loading.
            error(500, "Error")
        }
    }

    private fun serveBookResource(path: String): WebResourceResponse? {
        val bytes = book.read(path) ?: return null
        val mediaType = book.mediaTypeOf(path)?.takeIf { it.isNotBlank() } ?: guessMediaType(path)
        val isDocument = mediaType == "application/xhtml+xml" || mediaType == "text/html"
        val body = if (isDocument) HtmlInjector.injectIntoHead(bytes, readerMarkup()) else bytes
        return ok(mediaType, body)
    }

    private fun readerMarkup(): String =
        "<style id=\"gr-reader-style\" type=\"text/css\">$css</style>" +
            "<script type=\"text/javascript\" src=\"$READER_SCRIPT_PATH\"></script>"

    private fun ok(mediaType: String, body: ByteArray): WebResourceResponse {
        val encoding = if (mediaType in textTypes) "utf-8" else null
        return WebResourceResponse(mediaType, encoding, 200, "OK", mapOf("Cache-Control" to "no-store"), ByteArrayInputStream(body))
    }

    private fun error(code: Int, reason: String): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", code, reason, emptyMap(), ByteArrayInputStream(ByteArray(0)))
}
