package com.gutenbergreader.epub

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Parses real-world EPUBs from a directory given by the EPUB_SAMPLES_DIR environment
 * variable (skipped when unset), e.g. a handful of books downloaded from gutenberg.org.
 */
class RealEpubSmokeTest {

    @Test
    fun `parses every sample book`() {
        val dir = System.getenv("EPUB_SAMPLES_DIR")?.let(::File)
        assumeTrue("EPUB_SAMPLES_DIR not set", dir != null && dir.isDirectory)
        val files = dir!!.listFiles { f -> f.extension == "epub" }.orEmpty().sortedBy { it.name }
        assumeTrue("no .epub files in $dir", files.isNotEmpty())

        for (file in files) {
            EpubParser.open(file).use { book ->
                println(
                    "${file.name}: \"${book.metadata.title}\" by ${book.metadata.authors}, " +
                        "${book.spine.size} spine items, ${book.toc.size} toc entries, cover=${book.metadata.coverPath}",
                )
                assertNotNull("${file.name} title", book.metadata.title)
                assertFalse("${file.name} spine", book.spine.isEmpty())
                assertFalse("${file.name} toc", book.toc.isEmpty())
                val linked = book.toc.mapNotNull { it.path }
                assertTrue("${file.name}: toc entries should point into the spine", linked.any { book.spineIndexOf(it) >= 0 })
                assertNotNull("${file.name}: first chapter readable", book.read(book.spine.first().path))
            }
        }
    }
}
