package com.gutenbergreader.data

import com.gutenbergreader.data.LibraryFilter.All
import com.gutenbergreader.data.LibraryFilter.Favorites
import com.gutenbergreader.ui.library.visibleBooks
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class LibraryRepositoryTest {

    @get:Rule
    val temp = TemporaryFolder()

    /** A minimal valid EPUB 3 with a cover image, as bytes. */
    private fun epubBytes(title: String, author: String = "An Author"): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun put(name: String, content: ByteArray) {
                zip.putNextEntry(ZipEntry(name)); zip.write(content)
            }
            put("mimetype", "application/epub+zip".toByteArray())
            put(
                "META-INF/container.xml",
                """<container xmlns="urn:oasis:names:tc:opendocument:xmlns:container" version="1.0">
                   <rootfiles><rootfile full-path="content.opf" media-type="application/oebps-package+xml"/></rootfiles>
                   </container>""".toByteArray(),
            )
            put(
                "content.opf",
                """<package xmlns="http://www.idpf.org/2007/opf" version="3.0">
                   <metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>$title</dc:title><dc:creator>$author</dc:creator></metadata>
                   <manifest>
                     <item id="cover" href="cover.jpg" media-type="image/jpeg" properties="cover-image"/>
                     <item id="c1" href="c1.xhtml" media-type="application/xhtml+xml"/>
                   </manifest>
                   <spine><itemref idref="c1"/></spine>
                   </package>""".toByteArray(),
            )
            put("cover.jpg", byteArrayOf(9, 8, 7))
            put("c1.xhtml", "<html xmlns=\"http://www.w3.org/1999/xhtml\"><body><p>$title</p></body></html>".toByteArray())
        }
        return out.toByteArray()
    }

    private suspend fun LibraryRepository.import(title: String) =
        importEpub(source = { epubBytes(title).inputStream() })

    @Test
    fun `favourites are saved and survive a restart`() = runTest {
        val root = temp.newFolder("library")
        val library = LibraryRepository(root)
        val dune = library.import("Dune")
        val emma = library.import("Emma")
        assertFalse("new books are not favourites", dune.favorite)

        library.setFavorite(dune.id, true)
        assertTrue(library.books.value.single { it.id == dune.id }.favorite)
        assertFalse(library.books.value.single { it.id == emma.id }.favorite)

        val reopened = LibraryRepository(root).also { it.load() }
        assertEquals(setOf(dune.id), reopened.books.value.filter { it.favorite }.map { it.id }.toSet())

        reopened.setFavorite(dune.id, false)
        assertTrue(LibraryRepository(root).also { it.load() }.books.value.none { it.favorite })
    }

    @Test
    fun `library files written before favourites existed still load`() = runTest {
        val root = temp.newFolder("library")
        File(root, "books").mkdirs()
        File(root, "books/old.epub").writeBytes(epubBytes("Old Book"))
        File(root, "library.json").writeText(
            """[{"id":"old","title":"Old Book","author":"Someone","fileName":"old.epub","addedAt":1,"progress":0.5}]""",
        )
        val library = LibraryRepository(root).also { it.load() }
        val book = library.books.value.single()
        assertEquals("Old Book", book.title)
        assertFalse(book.favorite)
        assertEquals(0.5f, book.progress, 0f)
    }

    @Test
    fun `removing a book deletes its entry, file and cover`() = runTest {
        val root = temp.newFolder("library")
        val library = LibraryRepository(root)
        val book = library.import("Ulysses")
        val file = library.bookFile(book)
        val cover = library.coverFile(book)
        assertTrue(file.exists())
        assertNotNull("cover extracted on import", cover)

        library.delete(book.id)

        assertTrue(library.books.value.isEmpty())
        assertFalse(file.exists())
        assertFalse(cover!!.exists())
        assertNull(LibraryRepository(root).also { it.load() }.books.value.firstOrNull())
    }

    @Test
    fun `importing the same file twice keeps one entry`() = runTest {
        val library = LibraryRepository(temp.newFolder("library"))
        val first = library.import("Middlemarch")
        val second = library.import("Middlemarch")
        assertEquals(first.id, second.id)
        assertEquals(1, library.books.value.size)
    }

    @Test
    fun `the favourites filter shows only favourites, most recently read first`() {
        fun book(id: String, added: Long, opened: Long? = null, favorite: Boolean = false) =
            Book(id = id, title = id, fileName = "$id.epub", addedAt = added, lastOpenedAt = opened, favorite = favorite)

        val books = listOf(
            book("a", added = 1),
            book("b", added = 2, opened = 50, favorite = true),
            book("c", added = 30, favorite = true),
            book("d", added = 40),
        )
        assertEquals(listOf("b", "d", "c", "a"), visibleBooks(books, All).map { it.id })
        assertEquals(listOf("b", "c"), visibleBooks(books, Favorites).map { it.id })
        assertTrue(visibleBooks(books.map { it.copy(favorite = false) }, Favorites).isEmpty())
    }
}
