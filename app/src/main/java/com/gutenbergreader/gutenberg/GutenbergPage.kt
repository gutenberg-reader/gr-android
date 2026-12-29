package com.gutenbergreader.gutenberg

import kotlinx.serialization.Serializable
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.net.URI

/**
 * Everything the book's page on gutenberg.org shows about it: the summary at the top and
 * every row of the bibliographic table, in page order.
 */
@Serializable
data class GutenbergDetails(
    val gutenbergId: Int,
    /** The page heading, e.g. "The Gambler by Fyodor Dostoyevsky". */
    val heading: String? = null,
    val summary: String? = null,
    val fields: List<DetailField> = emptyList(),
    val fetchedAt: Long = 0,
) {
    val pageUrl: String get() = "${GutenbergClient.BASE_URL}/ebooks/$gutenbergId"

    fun values(label: String): List<DetailValue> =
        fields.firstOrNull { it.label.equals(label, ignoreCase = true) }?.values.orEmpty()
}

/** One table row label ("Author", "Translator", "Subject"…) with all its values. */
@Serializable
data class DetailField(val label: String, val values: List<DetailValue>)

/** A value as shown on the page, plus the external link it carries, if any (e.g. Wikipedia). */
@Serializable
data class DetailValue(val text: String, val url: String? = null)

/** Reads a gutenberg.org book page (https://www.gutenberg.org/ebooks/<id>). */
object GutenbergPageParser {

    fun parse(html: String, gutenbergId: Int, baseUrl: String = GutenbergClient.BASE_URL): GutenbergDetails {
        val doc = Jsoup.parse(html, "$baseUrl/ebooks/$gutenbergId")
        val fields = LinkedHashMap<String, MutableList<DetailValue>>()
        for (row in doc.select("table.bibrec tr")) {
            val label = row.selectFirst("th")?.text()?.trim().orEmpty()
            val cell = row.selectFirst("td") ?: continue
            val text = cell.text().trim()
            if (label.isEmpty() || text.isEmpty()) continue
            val values = fields.getOrPut(label) { mutableListOf() }
            val value = DetailValue(text, externalLink(cell))
            if (value !in values) values += value
        }
        return GutenbergDetails(
            gutenbergId = gutenbergId,
            heading = doc.selectFirst("h1#book_title, h1[itemprop=name]")?.text()?.takeIf { it.isNotBlank() },
            summary = summary(doc.selectFirst("div.summary-text-container")),
            fields = fields.map { (label, values) -> DetailField(label, values) },
            fetchedAt = System.currentTimeMillis(),
        )
    }

    /** The summary is split into a visible part and a "Read more" part; join them, drop the toggle labels. */
    private fun summary(container: Element?): String? {
        val copy = container?.clone() ?: return null
        copy.select("label, input, .readmoredots, .readmore, .showless").remove()
        return copy.text().trim().takeIf { it.isNotEmpty() }
    }

    /** The first link in a cell that leaves gutenberg.org (author and subject links stay on the site). */
    private fun externalLink(cell: Element): String? =
        cell.select("a[href]")
            .map { it.absUrl("href") }
            .firstOrNull { url ->
                val host = runCatching { URI(url).host }.getOrNull().orEmpty()
                url.startsWith("http") && host.isNotEmpty() && !host.endsWith("gutenberg.org")
            }
}
