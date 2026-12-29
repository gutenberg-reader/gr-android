package com.gutenbergreader.reader

import com.gutenbergreader.data.ReaderFont
import com.gutenbergreader.data.ReaderLayout
import com.gutenbergreader.data.ReaderSettings
import com.gutenbergreader.data.ReaderTheme
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderInjectionTest {

    private fun inject(doc: String) = String(HtmlInjector.injectIntoHead(doc.toByteArray(), "<X/>"))

    @Test
    fun `injects before the closing head tag, any case`() {
        assertEquals("<html><head><title>t</title><X/></head><body/></html>", inject("<html><head><title>t</title></head><body/></html>"))
        assertEquals("<HTML><HEAD><X/></HEAD></HTML>", inject("<HTML><HEAD></HEAD></HTML>"))
    }

    @Test
    fun `injects after the body tag when there is no head`() {
        assertEquals("<html><body class=\"a\"><X/><p>x</p></body></html>", inject("<html><body class=\"a\"><p>x</p></body></html>"))
    }

    @Test
    fun `keeps non-ASCII bytes intact`() {
        val out = inject("<html><head></head><body>Café — “quoted”</body></html>")
        assertEquals("<html><head><X/></head><body>Café — “quoted”</body></html>", out)
    }

    @Test
    fun `leaves UTF-16 documents untouched`() {
        val utf16 = "<html><head></head></html>".toByteArray(Charsets.UTF_16)
        assertArrayEquals(utf16, HtmlInjector.injectIntoHead(utf16, "<X/>"))
    }

    @Test
    fun `css is safe to embed as XHTML text for every setting`() {
        for (theme in ReaderTheme.entries) for (font in ReaderFont.entries) for (layout in ReaderLayout.entries) {
            val css = ReaderCss.build(ReaderSettings(theme = theme, font = font), layout)
            assertFalse("'<' in css for $theme/$font/$layout", '<' in css)
            assertFalse("'&' in css for $theme/$font/$layout", '&' in css)
            assertTrue(css.contains(theme.palette.background))
            assertEquals("balanced braces for $layout", css.count { it == '{' }, css.count { it == '}' })
        }
    }

    @Test
    fun `page layouts become one or two columns, scrolling none`() {
        val settings = ReaderSettings()
        val scroll = ReaderCss.build(settings, ReaderLayout.Scroll)
        val one = ReaderCss.build(settings, ReaderLayout.SinglePage)
        val two = ReaderCss.build(settings, ReaderLayout.TwoPages)
        assertFalse("scrolling has no columns", scroll.contains("column-count"))
        assertTrue(scroll.contains("max-width:max(608px, 38em)"))
        assertTrue(one.contains("column-count:1 !important"))
        assertTrue(two.contains("column-count:2 !important"))
        // One spread is exactly one screen: side padding is half the gap.
        assertTrue(two.contains("column-gap:max(56px, 50vw - max(608px, 38em))"))
        assertTrue(two.contains("calc(max(56px, 50vw - max(608px, 38em)) / 2)"))
        assertTrue("pages don't scroll by hand", one.contains("overflow:hidden !important"))
    }

    @Test
    fun `the requested layout is used unless overridden`() {
        val css = ReaderCss.build(ReaderSettings(layout = ReaderLayout.TwoPages))
        assertTrue(css.contains("column-count:2"))
        assertTrue(ReaderCss.build(ReaderSettings(layout = ReaderLayout.TwoPages), ReaderLayout.SinglePage).contains("column-count:1"))
    }

    @Test
    fun `the line length follows the window scale, not the text size`() {
        // Smaller text doesn't narrow the column; larger text may widen it (38em).
        assertTrue(ReaderCss.build(ReaderSettings(textZoom = 70), ReaderLayout.Scroll, scale = 1.45f).contains("max-width:max(882px, 38em)"))
        assertTrue(ReaderCss.build(ReaderSettings(), ReaderLayout.SinglePage, scale = 1.45f).contains("100vw - max(882px, 38em)"))
        assertTrue(ReaderCss.build(ReaderSettings(), ReaderLayout.TwoPages, scale = 1.04f).contains("50vw - max(632px, 38em)"))
    }

    @Test
    fun `tablets get a reading scale so lines span the window`() {
        // Phones: never.
        assertEquals(1f, readingScale(915f, ReaderLayout.Scroll, isTablet = false))
        // Pixel Tablet portrait (800dp): 608px lines would leave a quarter of the window empty.
        assertEquals((800f - 120) / 608, readingScale(800f, ReaderLayout.Scroll, isTablet = true), 0.001f)
        // Landscape (1280dp): capped, text doesn't grow without limit.
        assertEquals(1.45f, readingScale(1280f, ReaderLayout.SinglePage, isTablet = true))
        // Two pages: each page is half the window.
        assertEquals(1f, readingScale(800f, ReaderLayout.TwoPages, isTablet = true))
        assertEquals("landscape pages are 584dp: no scale needed", 1f, readingScale(1280f, ReaderLayout.TwoPages, isTablet = true))
        assertEquals((720f - 56) / 608, readingScale(1440f, ReaderLayout.TwoPages, isTablet = true), 0.001f)
        // The user's text size multiplies it.
        assertEquals(174, effectiveTextZoom(ReaderSettings(textZoom = 120), 1.45f))
        assertEquals(100, effectiveTextZoom(ReaderSettings(), 1f))
    }

    @Test
    fun `palettes know whether they are dark`() {
        assertFalse(ReaderTheme.Light.palette.isDark)
        assertFalse(ReaderTheme.Sepia.palette.isDark)
        assertTrue(ReaderTheme.Dark.palette.isDark)
        assertEquals(0xFF121212.toInt(), ReaderTheme.Dark.palette.backgroundArgb)
    }
}
