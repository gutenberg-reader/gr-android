package com.gutenbergreader.gutenberg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpdsParserTest {

    private val base = "https://www.gutenberg.org"

    // Shape of https://www.gutenberg.org/ebooks/search.opds/?query=... (trimmed).
    private val searchFeed = """
        <?xml version="1.0" encoding="utf-8"?>
        <feed xmlns="http://www.w3.org/2005/Atom" xmlns:opds="http://opds-spec.org/2010/catalog"
              xmlns:opensearch="http://a9.com/-/spec/opensearch/1.1/">
          <id>http://www.gutenberg.org/ebooks/search.opds/?query=austen</id>
          <title>Books: austen</title>
          <author><name>Project Gutenberg</name></author>
          <link rel="self" type="application/atom+xml;profile=opds-catalog" href="/ebooks/search.opds/?query=austen"/>
          <link rel="next" title="Next Page" type="application/atom+xml;profile=opds-catalog"
                href="/ebooks/search.opds/?query=austen&amp;start_index=26"/>
          <entry>
            <id>https://www.gutenberg.org/ebooks/1342.opds</id>
            <title>Pride and Prejudice</title>
            <content type="text">Jane Austen</content>
            <link type="application/atom+xml;profile=opds-catalog" rel="subsection" href="/ebooks/1342.opds"/>
            <link type="image/png" rel="http://opds-spec.org/image/thumbnail" href="data:image/png;base64,AAAA"/>
          </entry>
          <entry>
            <id>https://www.gutenberg.org/ebooks/10471.opds</id>
            <title>The World's Greatest Books
              — Volume 01</title>
            <content type="text">1268 downloads</content>
          </entry>
          <entry>
            <id>https://www.gutenberg.org/ebooks/1342.opds</id>
            <title>Pride and Prejudice</title>
            <content type="text">Jane Austen</content>
          </entry>
        </feed>
    """.trimIndent()

    @Test
    fun `parses books and next page from a search feed`() {
        val page = OpdsParser.parseSearchFeed(searchFeed.byteInputStream(), base)
        assertEquals(listOf(1342, 10471), page.books.map { it.id })
        assertEquals("Pride and Prejudice", page.books[0].title)
        assertEquals("Jane Austen", page.books[0].author)
        assertEquals("The World's Greatest Books — Volume 01", page.books[1].title)
        assertNull("a download count is not an author", page.books[1].author)
        assertEquals("https://www.gutenberg.org/ebooks/search.opds/?query=austen&start_index=26", page.nextPageUrl)
        assertEquals("https://www.gutenberg.org/cache/epub/1342/pg1342.cover.medium.jpg", page.books[0].coverUrl)
    }

    @Test
    fun `ignores the no-results placeholder entry`() {
        val feed = """
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <id>https://www.gutenberg.org/ebooks.opds/</id>
                <title>No records found.</title>
              </entry>
            </feed>
        """.trimIndent()
        val page = OpdsParser.parseSearchFeed(feed.byteInputStream(), base)
        assertEquals(emptyList<GutenbergBook>(), page.books)
        assertNull(page.nextPageUrl)
    }

    // Shape of https://www.gutenberg.org/ebooks/<id>.opds (trimmed).
    private val detailFeed = """
        <feed xmlns="http://www.w3.org/2005/Atom">
          <entry>
            <title>Frankenstein</title>
            <link type="application/epub+zip" rel="http://opds-spec.org/acquisition" title="EPUB (no images)"
                  href="https://www.gutenberg.org/ebooks/84.epub.noimages"/>
            <link type="application/x-mobipocket-ebook" rel="http://opds-spec.org/acquisition"
                  href="https://www.gutenberg.org/ebooks/84.kindle.noimages"/>
            <link type="image/jpeg" rel="http://opds-spec.org/image" href="https://www.gutenberg.org/cache/epub/84/pg84.cover.medium.jpg"/>
          </entry>
          <entry>
            <link type="application/epub+zip" rel="http://opds-spec.org/acquisition" title="EPUB3"
                  href="/ebooks/84.epub3.images"/>
            <link type="application/epub+zip" rel="http://opds-spec.org/acquisition" title="EPUB (older e-readers)"
                  href="https://www.gutenberg.org/ebooks/84.epub.images"/>
          </entry>
        </feed>
    """.trimIndent()

    @Test
    fun `prefers the EPUB 3 edition with images`() {
        val links = OpdsParser.parseAcquisitionLinks(detailFeed.byteInputStream(), base)
        assertEquals(4, links.size)
        assertEquals("https://www.gutenberg.org/ebooks/84.epub3.images", OpdsParser.pickBestEpub(links))
    }

    @Test
    fun `falls back to the no-images edition`() {
        val links = listOf(
            AcquisitionLink("https://www.gutenberg.org/ebooks/1342.kindle.noimages", "application/x-mobipocket-ebook", null),
            AcquisitionLink("https://www.gutenberg.org/ebooks/1342.epub.noimages", "application/epub+zip", null),
        )
        assertEquals("https://www.gutenberg.org/ebooks/1342.epub.noimages", OpdsParser.pickBestEpub(links))
        assertNull(OpdsParser.pickBestEpub(links.take(1)))
    }
}
