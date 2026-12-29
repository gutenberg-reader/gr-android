package com.gutenbergreader.epub

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStream

/** Small helpers around the platform XmlPullParser, shared by the EPUB and OPDS parsers. */
internal object Xml {
    private const val FEATURE_RELAXED = "http://xmlpull.org/v1/doc/features.html#relaxed"

    /** Entities that appear in real-world XHTML but are not predefined in XML. */
    private val htmlEntities = mapOf(
        "nbsp" to " ", "mdash" to "—", "ndash" to "–", "hellip" to "…",
        "lsquo" to "‘", "rsquo" to "’", "ldquo" to "“", "rdquo" to "”",
        "copy" to "©", "eacute" to "é", "egrave" to "è", "aacute" to "á",
        "agrave" to "à", "ouml" to "ö", "uuml" to "ü", "auml" to "ä",
        "ccedil" to "ç", "laquo" to "«", "raquo" to "»", "middot" to "·",
    )

    /**
     * A namespace-aware parser in relaxed mode, so slightly malformed documents and
     * undeclared HTML entities do not abort parsing.
     */
    fun parser(input: InputStream): XmlPullParser {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser()
        runCatching { parser.setFeature(FEATURE_RELAXED, true) }
        parser.setInput(input, null)
        for ((name, value) in htmlEntities) {
            runCatching { parser.defineEntityReplacementText(name, value) }
        }
        return parser
    }
}

/** Attribute value by local name, ignoring namespaces ("epub:type" matches "type"). */
internal fun XmlPullParser.attr(localName: String): String? {
    for (i in 0 until attributeCount) {
        val name = getAttributeName(i)
        if (name == localName || name.substringAfter(':') == localName) return getAttributeValue(i)
    }
    return null
}

/** Local element name, with any prefix stripped even if namespace processing is off. */
internal val XmlPullParser.localName: String
    get() = name.orEmpty().substringAfter(':')

/** All text inside the current element, including nested elements; leaves the parser on its end tag. */
internal fun XmlPullParser.readText(): String {
    val startDepth = depth
    val text = StringBuilder()
    while (true) {
        when (next()) {
            XmlPullParser.TEXT, XmlPullParser.ENTITY_REF, XmlPullParser.CDSECT -> text.append(this.text.orEmpty())
            XmlPullParser.END_TAG -> if (depth == startDepth) return text.toString()
            XmlPullParser.END_DOCUMENT -> return text.toString()
        }
    }
}

internal fun String.collapseWhitespace(): String = replace(Regex("[\\s\\u00A0]+"), " ").trim()
