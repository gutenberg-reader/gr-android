package com.gutenbergreader.epub

import java.io.ByteArrayOutputStream

/**
 * Path helpers for resources inside an EPUB container.
 *
 * EPUB hrefs are URL-encoded and relative to the document that contains them; zip entry
 * names are plain, decoded, slash-separated paths. Everything here converts the former
 * into the latter.
 */
object EpubPaths {

    /** Directory part of a zip path, without a trailing slash ("" for the root). */
    fun directoryOf(path: String): String = path.substringBeforeLast('/', "")

    /**
     * Resolves [href] (as written in an OPF, nav, NCX or XHTML document located in
     * [baseDir]) to a normalized zip entry path. The fragment and query are dropped.
     */
    fun resolve(baseDir: String, href: String): String {
        val withoutFragment = href.substringBefore('#').substringBefore('?')
        val decoded = percentDecode(withoutFragment)
        val joined = when {
            decoded.startsWith("/") -> decoded
            baseDir.isEmpty() -> decoded
            else -> "$baseDir/$decoded"
        }
        return normalize(joined)
    }

    /** The fragment of [href] (without '#'), or null if it has none. */
    fun fragmentOf(href: String): String? =
        href.substringAfter('#', "").takeIf { it.isNotEmpty() }?.let(::percentDecode)

    /** Collapses "." and ".." segments and duplicate slashes. */
    fun normalize(path: String): String {
        val segments = ArrayDeque<String>()
        for (segment in path.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> segments.removeLastOrNull()
                else -> segments.addLast(segment)
            }
        }
        return segments.joinToString("/")
    }

    /**
     * Decodes %XX escapes as UTF-8. Unlike [java.net.URLDecoder], '+' is left alone
     * because it is a literal character in a URL path.
     */
    fun percentDecode(value: String): String {
        if ('%' !in value) return value
        val out = ByteArrayOutputStream(value.length)
        var i = 0
        while (i < value.length) {
            if (value[i] == '%' && i + 2 < value.length) {
                val hi = Character.digit(value[i + 1], 16)
                val lo = Character.digit(value[i + 2], 16)
                if (hi >= 0 && lo >= 0) {
                    out.write(hi * 16 + lo)
                    i += 3
                    continue
                }
            }
            val codePoint = value.codePointAt(i)
            out.write(String(Character.toChars(codePoint)).toByteArray(Charsets.UTF_8))
            i += Character.charCount(codePoint)
        }
        return out.toString(Charsets.UTF_8.name())
    }
}
