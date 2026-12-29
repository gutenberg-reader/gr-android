package com.gutenbergreader.gutenberg

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class GutenbergPageParserTest {

    // Same structure as https://www.gutenberg.org/ebooks/<id> (trimmed, made-up values).
    private val page = """
        <!DOCTYPE html><html><head><title>Test</title></head><body>
        <h1 itemprop="name" id="book_title">The Gambler by Fyodor Dostoyevsky</h1>
        <div class="summary-text-container">
          <span class="readmore-container">
            "The Gambler" is a short novel about a tutor
            <span>
              <input type="checkbox" id="toggle" class="toggle" style="display:none;">
              <span class="toggle-content">and his gambling. (This is an automatically generated summary.)</span>
              <label for="toggle"><span class="readmoredots">...</span><span class="readmore">Read more</span><span class="showless">Show less</span></label>
            </span>
          </span>
        </div>
        <table class="bibrec">
          <colgroup><col class="narrow"><col></colgroup>
          <tr><th>Author</th><td><a href="/ebooks/author/314" rel="marcrel:aut">Dostoyevsky, Fyodor, 1821-1881</a></td></tr>
          <tr><th>Translator</th><td><a href="/ebooks/author/835" rel="marcrel:trl">Hogarth, C. J. (Charles James), 1869-1942</a></td></tr>
          <tr><th>Title</th><td itemprop="headline">
            The Gambler
          </td></tr>
          <tr><th>Original Publication</th><td>London: J. M. Dent, 1915.</td></tr>
          <tr><th>Note</th><td>Wikipedia page about this book: <a href="https://en.wikipedia.org/wiki/The_Gambler_(novel)">en.wikipedia.org/wiki/The_Gambler_(novel)</a></td></tr>
          <tr><th>Note</th><td>Translated from Russian.</td></tr>
          <tr property="dcterms:language" content="en"><th>Language</th><td>English</td></tr>
          <tr><th>Subject</th><td><a class="block" href="/ebooks/subject/2430">Psychological fiction</a></td></tr>
          <tr><th>Subject</th><td><a class="block" href="/ebooks/subject/2431">Gamblers -- Fiction</a></td></tr>
          <tr><th>Subject</th><td><a class="block" href="/ebooks/subject/2431">Gamblers -- Fiction</a></td></tr>
          <tr><th>Release Date</th><td itemprop="datePublished">May 1, 2000</td></tr>
          <tr><th>Empty</th><td>  </td></tr>
          <tr><th>Downloads</th><td itemprop="interactionCount">4319 downloads in the last 30 days.</td></tr>
        </table>
        </body></html>
    """.trimIndent()

    @Test
    fun `reads every table row in page order, grouping repeated labels`() {
        val details = GutenbergPageParser.parse(page, 2197)
        assertEquals(
            listOf("Author", "Translator", "Title", "Original Publication", "Note", "Language", "Subject", "Release Date", "Downloads"),
            details.fields.map { it.label },
        )
        assertEquals("Hogarth, C. J. (Charles James), 1869-1942", details.values("translator").single().text)
        assertEquals("The Gambler", details.values("Title").single().text)
        assertEquals(listOf("Psychological fiction", "Gamblers -- Fiction"), details.values("Subject").map { it.text })
        assertEquals(2, details.values("Note").size)
        assertEquals("May 1, 2000", details.values("Release Date").single().text)
    }

    @Test
    fun `keeps external links but not links within gutenberg org`() {
        val details = GutenbergPageParser.parse(page, 2197)
        assertEquals("https://en.wikipedia.org/wiki/The_Gambler_(novel)", details.values("Note").first().url)
        assertNull(details.values("Note")[1].url)
        assertNull("author pages stay on the site", details.values("Author").single().url)
    }

    @Test
    fun `joins both halves of the summary and drops the read-more toggle`() {
        val details = GutenbergPageParser.parse(page, 2197)
        assertEquals(
            "\"The Gambler\" is a short novel about a tutor and his gambling. (This is an automatically generated summary.)",
            details.summary,
        )
        assertEquals("The Gambler by Fyodor Dostoyevsky", details.heading)
        assertEquals("https://www.gutenberg.org/ebooks/2197", details.pageUrl)
    }

    @Test
    fun `a page without the table gives empty details instead of failing`() {
        val details = GutenbergPageParser.parse("<html><body><p>Maintenance</p></body></html>", 1)
        assertTrue(details.fields.isEmpty())
        assertNull(details.summary)
    }

    @Test
    fun `details survive a JSON round trip`() {
        val details = GutenbergPageParser.parse(page, 2197)
        val json = Json.encodeToString(GutenbergDetails.serializer(), details)
        assertEquals(details, Json.decodeFromString(GutenbergDetails.serializer(), json))
    }

    /** Set GUTENBERG_PAGES_DIR to a folder of saved pages named <id>.html to check real ones. */
    @Test
    fun `parses saved real pages`() {
        val dir = System.getenv("GUTENBERG_PAGES_DIR")?.let(::File)
        assumeTrue("GUTENBERG_PAGES_DIR not set", dir != null && dir.isDirectory)
        val files = dir!!.listFiles { f -> f.extension == "html" }.orEmpty().sortedBy { it.name }
        assumeTrue(files.isNotEmpty())
        for (file in files) {
            val id = file.nameWithoutExtension.toInt()
            val details = GutenbergPageParser.parse(file.readText(), id)
            println("${file.name}: ${details.fields.size} fields ${details.fields.map { it.label }}, summary=${details.summary?.length ?: 0} chars")
            assertTrue("${file.name}: has an author", details.values("Author").isNotEmpty())
            assertEquals("${file.name}: eBook number", id.toString(), details.values("eBook-No.").single().text)
            assertTrue("${file.name}: has a summary", !details.summary.isNullOrBlank())
        }
    }
}
