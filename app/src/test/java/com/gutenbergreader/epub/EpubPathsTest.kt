package com.gutenbergreader.epub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpubPathsTest {

    @Test
    fun `resolves relative to the containing directory`() {
        assertEquals("OEBPS/text/ch1.xhtml", EpubPaths.resolve("OEBPS", "text/ch1.xhtml"))
        assertEquals("OEBPS/images/a.png", EpubPaths.resolve("OEBPS/text", "../images/a.png"))
        assertEquals("ch1.xhtml", EpubPaths.resolve("", "./ch1.xhtml"))
    }

    @Test
    fun `drops fragment and query`() {
        assertEquals("OEBPS/ch1.xhtml", EpubPaths.resolve("OEBPS", "ch1.xhtml#section-2"))
        assertEquals("OEBPS/ch1.xhtml", EpubPaths.resolve("OEBPS", "ch1.xhtml?x=1#y"))
    }

    @Test
    fun `decodes percent escapes but keeps plus signs`() {
        assertEquals("OEBPS/my chapter+1.xhtml", EpubPaths.resolve("OEBPS", "my%20chapter+1.xhtml"))
        assertEquals("OEBPS/café.xhtml", EpubPaths.resolve("OEBPS", "caf%C3%A9.xhtml"))
    }

    @Test
    fun `leaves malformed escapes alone`() {
        assertEquals("100%.xhtml", EpubPaths.percentDecode("100%.xhtml"))
        assertEquals("a%zzb", EpubPaths.percentDecode("a%zzb"))
    }

    @Test
    fun `root-relative hrefs ignore the base directory`() {
        assertEquals("OEBPS/ch1.xhtml", EpubPaths.resolve("OEBPS/text", "/OEBPS/ch1.xhtml"))
    }

    @Test
    fun `parent segments cannot escape the archive root`() {
        assertEquals("secret.txt", EpubPaths.resolve("OEBPS", "../../../secret.txt"))
    }

    @Test
    fun `extracts fragments`() {
        assertEquals("note-1", EpubPaths.fragmentOf("ch1.xhtml#note-1"))
        assertNull(EpubPaths.fragmentOf("ch1.xhtml"))
        assertNull(EpubPaths.fragmentOf("ch1.xhtml#"))
    }
}
