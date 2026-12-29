package com.gutenbergreader.reader

/**
 * Inserts markup into a chapter document at the byte level, so the document's own
 * encoding is never decoded and re-encoded. Works for UTF-8 and other ASCII-compatible
 * encodings; UTF-16 documents are returned unchanged.
 */
object HtmlInjector {

    fun injectIntoHead(document: ByteArray, markup: String): ByteArray {
        if (isUtf16(document)) return document
        val snippet = markup.toByteArray(Charsets.UTF_8)

        indexOfIgnoreCase(document, "</head")?.let { return insert(document, it, snippet) }

        // No </head>: put it right after the opening <body ...> tag.
        indexOfIgnoreCase(document, "<body")?.let { bodyStart ->
            val tagEnd = indexOf(document, '>'.code.toByte(), bodyStart)
            if (tagEnd != null) return insert(document, tagEnd + 1, snippet)
        }
        return document
    }

    private fun isUtf16(bytes: ByteArray): Boolean =
        bytes.size >= 2 && (
            (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) ||
                (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte())
            )

    private fun insert(bytes: ByteArray, at: Int, snippet: ByteArray): ByteArray {
        val out = ByteArray(bytes.size + snippet.size)
        System.arraycopy(bytes, 0, out, 0, at)
        System.arraycopy(snippet, 0, out, at, snippet.size)
        System.arraycopy(bytes, at, out, at + snippet.size, bytes.size - at)
        return out
    }

    private fun indexOf(bytes: ByteArray, target: Byte, from: Int): Int? {
        for (i in from until bytes.size) if (bytes[i] == target) return i
        return null
    }

    private fun indexOfIgnoreCase(bytes: ByteArray, needle: String): Int? {
        val pattern = needle.lowercase().toByteArray(Charsets.US_ASCII)
        outer@ for (i in 0..bytes.size - pattern.size) {
            for (j in pattern.indices) {
                val b = bytes[i + j].toInt()
                val lower = if (b in 'A'.code..'Z'.code) b + 32 else b
                if (lower != pattern[j].toInt()) continue@outer
            }
            return i
        }
        return null
    }
}
