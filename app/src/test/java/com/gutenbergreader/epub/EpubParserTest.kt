package com.gutenbergreader.epub

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EpubParserTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val coverBytes = byteArrayOf(1, 2, 3, 4)

    private fun epub(name: String, files: Map<String, Any>): File {
        val file = temp.newFile(name)
        ZipOutputStream(file.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("mimetype"))
            zip.write("application/epub+zip".toByteArray())
            for ((path, content) in files) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(if (content is ByteArray) content else content.toString().toByteArray())
            }
        }
        return file
    }

    private val container = """
        <?xml version="1.0"?>
        <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
          <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
        </container>
    """.trimIndent()

    private fun chapter(title: String, body: String = "<p>Text of $title</p>") = """
        <?xml version="1.0" encoding="utf-8"?>
        <!DOCTYPE html>
        <html xmlns="http://www.w3.org/1999/xhtml"><head><title>$title</title></head>
        <body><h1 id="top">$title</h1>$body</body></html>
    """.trimIndent()

    private fun epub3(): File = epub(
        "book3.epub",
        mapOf(
            "META-INF/container.xml" to container,
            "OEBPS/content.opf" to """
                <?xml version="1.0" encoding="UTF-8"?>
                <package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id">
                  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                    <dc:identifier id="id">urn:test:1</dc:identifier>
                    <dc:title>
                      A Tale of
                      Two Cities
                    </dc:title>
                    <dc:creator id="a1">Charles Dickens</dc:creator>
                    <dc:language>en</dc:language>
                  </metadata>
                  <manifest>
                    <item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
                    <item id="cover" href="images/Cover%20Art.jpg" media-type="image/jpeg" properties="cover-image"/>
                    <item id="c1" href="text/ch1.xhtml" media-type="application/xhtml+xml"/>
                    <item id="c2" href="text/ch2.xhtml" media-type="application/xhtml+xml"/>
                    <item id="c3" href="text/ch3.xhtml" media-type="application/xhtml+xml"/>
                    <item id="gone" href="text/missing.xhtml" media-type="application/xhtml+xml"/>
                  </manifest>
                  <spine>
                    <itemref idref="c1"/><itemref idref="gone"/><itemref idref="c2"/><itemref idref="c3" linear="no"/>
                  </spine>
                </package>
            """.trimIndent(),
            "OEBPS/nav.xhtml" to """
                <?xml version="1.0" encoding="utf-8"?>
                <html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">
                <head><title>Nav</title></head>
                <body>
                  <nav epub:type="landmarks"><ol><li><a href="text/ch2.xhtml">Landmark, not TOC</a></li></ol></nav>
                  <nav epub:type="toc" id="toc">
                    <h1>Contents</h1>
                    <ol>
                      <li><a href="text/ch1.xhtml">Book the First&nbsp;— <em>Recalled</em> to Life</a>
                        <ol>
                          <li><a href="text/ch1.xhtml#s2">The Period</a></li>
                        </ol>
                      </li>
                      <li><span>Part Two</span>
                        <ol><li><a href="text/ch2.xhtml">The Golden Thread</a></li></ol>
                      </li>
                    </ol>
                  </nav>
                </body></html>
            """.trimIndent(),
            "OEBPS/images/Cover Art.jpg" to coverBytes,
            "OEBPS/text/ch1.xhtml" to chapter("One"),
            "OEBPS/text/ch2.xhtml" to chapter("Two"),
            "OEBPS/text/ch3.xhtml" to chapter("Three"),
        ),
    )

    @Test
    fun `reads EPUB 3 metadata and cover`() {
        EpubParser.open(epub3()).use { book ->
            assertEquals("A Tale of Two Cities", book.metadata.title)
            assertEquals(listOf("Charles Dickens"), book.metadata.authors)
            assertEquals("en", book.metadata.language)
            assertEquals("OEBPS/images/Cover Art.jpg", book.metadata.coverPath)
            assertArrayEquals(coverBytes, book.readCover())
        }
    }

    @Test
    fun `spine follows reading order and skips missing documents`() {
        EpubParser.open(epub3()).use { book ->
            assertEquals(
                listOf("OEBPS/text/ch1.xhtml", "OEBPS/text/ch2.xhtml", "OEBPS/text/ch3.xhtml"),
                book.spine.map { it.path },
            )
            assertEquals(listOf(0, 1, 2), book.spine.map { it.index })
        }
    }

    @Test
    fun `reads nested EPUB 3 table of contents from the toc nav only`() {
        EpubParser.open(epub3()).use { book ->
            val toc = book.toc
            assertEquals(
                listOf("Book the First — Recalled to Life", "The Period", "Part Two", "The Golden Thread"),
                toc.map { it.title },
            )
            assertEquals(listOf(0, 1, 0, 1), toc.map { it.depth })
            assertEquals("OEBPS/text/ch1.xhtml", toc[1].path)
            assertEquals("s2", toc[1].fragment)
            assertNull("A heading without a link has no target", toc[2].path)
            assertEquals(1, book.spineIndexOf(toc[3].path!!))
        }
    }

    @Test
    fun `chapter titles come from the first toc entry for each document`() {
        EpubParser.open(epub3()).use { book ->
            assertEquals(
                listOf("Book the First — Recalled to Life", "The Golden Thread", "The Golden Thread"),
                book.chapterTitles,
            )
        }
    }

    @Test
    fun `progress is weighted by chapter size`() {
        EpubParser.open(epub3()).use { book ->
            assertEquals(0f, book.progressOf(0, 0f), 0.0001f)
            assertEquals(1f, book.progressOf(book.spine.lastIndex, 1f), 0.0001f)
            val middle = book.progressOf(1, 0.5f)
            assertTrue(middle > book.progressOf(1, 0f) && middle < book.progressOf(2, 0f))
        }
    }

    @Test
    fun `reads resources case-insensitively`() {
        EpubParser.open(epub3()).use { book ->
            assertTrue(String(book.read("oebps/TEXT/ch2.xhtml")!!).contains("Two"))
            assertNull(book.read("OEBPS/text/nope.xhtml"))
        }
    }

    @Test
    fun `reads EPUB 2 with NCX and meta cover`() {
        val file = epub(
            "book2.epub",
            mapOf(
                "META-INF/container.xml" to container,
                "OEBPS/content.opf" to """
                    <?xml version="1.0"?>
                    <package xmlns="http://www.idpf.org/2007/opf" xmlns:dc="http://purl.org/dc/elements/1.1/" version="2.0">
                      <metadata>
                        <dc:title>Moby Dick</dc:title>
                        <dc:creator>Herman Melville</dc:creator>
                        <meta name="cover" content="cover-img"/>
                      </metadata>
                      <manifest>
                        <item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
                        <item id="cover-img" href="cover.png" media-type="image/png"/>
                        <item id="c1" href="c1.html" media-type="application/xhtml+xml"/>
                        <item id="c2" href="c2.html" media-type="application/xhtml+xml"/>
                      </manifest>
                      <spine toc="ncx"><itemref idref="c1"/><itemref idref="c2"/></spine>
                    </package>
                """.trimIndent(),
                "OEBPS/toc.ncx" to """
                    <?xml version="1.0"?>
                    <ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">
                      <docTitle><text>Moby Dick</text></docTitle>
                      <navMap>
                        <navPoint id="n1" playOrder="1">
                          <navLabel><text>Loomings</text></navLabel>
                          <content src="c1.html"/>
                          <navPoint id="n2" playOrder="2">
                            <navLabel><text>Inner</text></navLabel>
                            <content src="c1.html#inner"/>
                          </navPoint>
                        </navPoint>
                        <navPoint id="n3" playOrder="3">
                          <navLabel><text>The Carpet-Bag</text></navLabel>
                          <content src="c2.html"/>
                        </navPoint>
                      </navMap>
                    </ncx>
                """.trimIndent(),
                "OEBPS/cover.png" to coverBytes,
                "OEBPS/c1.html" to chapter("Loomings"),
                "OEBPS/c2.html" to chapter("The Carpet-Bag"),
            ),
        )
        EpubParser.open(file).use { book ->
            assertEquals("Moby Dick", book.metadata.title)
            assertEquals("OEBPS/cover.png", book.metadata.coverPath)
            assertEquals(listOf("Loomings", "Inner", "The Carpet-Bag"), book.toc.map { it.title })
            assertEquals(listOf(0, 1, 0), book.toc.map { it.depth })
            assertEquals("inner", book.toc[1].fragment)
            assertEquals("OEBPS/c2.html", book.toc[2].path)
        }
    }

    @Test
    fun `falls back to one toc entry per spine document`() {
        val file = epub(
            "notoc.epub",
            mapOf(
                "META-INF/container.xml" to container,
                "OEBPS/content.opf" to """
                    <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
                      <metadata/>
                      <manifest><item id="a" href="a.xhtml" media-type="application/xhtml+xml"/></manifest>
                      <spine><itemref idref="a"/></spine>
                    </package>
                """.trimIndent(),
                "OEBPS/a.xhtml" to chapter("A"),
            ),
        )
        EpubParser.open(file).use { book ->
            assertNull(book.metadata.title)
            assertEquals(listOf("Section 1"), book.toc.map { it.title })
        }
    }

    @Test(expected = InvalidEpubException::class)
    fun `rejects files that are not zip archives`() {
        val file = temp.newFile("notes.epub").apply { writeText("just some text") }
        EpubParser.open(file)
    }

    @Test(expected = InvalidEpubException::class)
    fun `rejects archives without readable content`() {
        val file = epub("empty.epub", mapOf("META-INF/container.xml" to container))
        EpubParser.open(file)
    }
}
