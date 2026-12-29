package com.gutenbergreader.reader

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gutenbergreader.data.ReaderLayout
import com.gutenbergreader.data.ReaderSettings
import com.gutenbergreader.epub.EpubBook
import com.gutenbergreader.epub.EpubParser
import com.gutenbergreader.ui.reader.EpubWebView
import com.gutenbergreader.ui.reader.PageRequest
import com.gutenbergreader.ui.reader.ReaderWebController
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * The reader engine (the real stylesheet, reader.js, resource server and [EpubWebView]) in a
 * real WebView, at phone and tablet window sizes. Positions come from the DOM: every line box
 * of the chapter, relative to the window, on every page.
 */
@RunWith(AndroidJUnit4::class)
class ReaderLayoutTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val script = context.assets.open("reader/reader.js").use { it.readBytes() }
    private val opened = mutableListOf<EpubBook>()

    /** What the composition shows; each new value is a fresh WebView. */
    private data class Case(
        val id: Long,
        val server: EpubResourceServer,
        val url: String,
        val widthDp: Int,
        val heightDp: Int,
        val settings: ReaderSettings,
        val layout: ReaderLayout,
        val controller: ReaderWebController = ReaderWebController(),
    ) {
        val isTablet get() = minOf(widthDp, heightDp) >= 600
        val scale get() = readingScale(widthDp.toFloat(), layout, isTablet)
        override fun toString() = "${widthDp}x${heightDp}dp ${layout.name} ${settings.textZoom}%"
    }

    private var case by mutableStateOf<Case?>(null)
    private var nextId = 1L

    @After
    fun closeBooks() = opened.forEach { it.close() }

    // --- tests -----------------------------------------------------------------------------

    /**
     * Turning through a chapter shows every line exactly once, fully inside the window's
     * margins: nothing cut off at an edge, no spread that can't be reached or repeats half of
     * the previous one, no empty page at the end. Several chapter lengths, so that two-page
     * chapters end on a left-hand page and on a right-hand page.
     */
    @Test
    fun everyLineIsShownOnceAndInsideTheMargins() {
        setUpComposition()
        val sizes = listOf(PHONE, TABLET_PORTRAIT, TABLET_LANDSCAPE)
        for ((width, height) in sizes) {
            val layouts = if (minOf(width, height) >= 600) listOf(ReaderLayout.SinglePage, ReaderLayout.TwoPages) else listOf(ReaderLayout.SinglePage)
            for (layout in layouts) {
                val endings = mutableSetOf<String>()
                for (paragraphs in CHAPTER_LENGTHS) {
                    val result = turnThroughChapter(show(paragraphs, width, height, ReaderSettings(), layout))
                    endings += result.endsOn
                }
                if (layout == ReaderLayout.TwoPages) {
                    assertEquals("${width}x$height two pages: chapters should end on both pages; adjust CHAPTER_LENGTHS", setOf("left", "right"), endings)
                }
            }
        }
    }

    /** The same with large text, which moves every page break. */
    @Test
    fun largeTextIsShownOnceAndInsideTheMargins() {
        setUpComposition()
        for ((width, height) in listOf(PHONE, TABLET_PORTRAIT)) {
            for (layout in listOf(ReaderLayout.SinglePage, ReaderLayout.Scroll)) {
                val shown = show(CHAPTER_LENGTHS.last(), width, height, ReaderSettings(textZoom = 160), layout)
                if (layout == ReaderLayout.Scroll) assertLinesInsideTheWindow(shown, measure()) else turnThroughChapter(shown)
            }
        }
    }

    /**
     * On a tablet the text spans the window (not a narrow column in the middle), also with
     * small text: the line length follows the window, the text size only the font. In
     * landscape one column stops at the longest comfortable line, about 65 characters.
     */
    @Test
    fun onTabletsTheTextSpansTheWindow() {
        setUpComposition()
        for ((width, height) in listOf(TABLET_PORTRAIT, TABLET_LANDSCAPE)) {
            for (layout in listOf(ReaderLayout.Scroll, ReaderLayout.SinglePage)) {
                for (zoom in listOf(100, 70)) {
                    val shown = show(CHAPTER_LENGTHS.last(), width, height, ReaderSettings(textZoom = zoom), layout)
                    val page = measure()
                    val left = page.visible.minOf { it.left }
                    val right = page.visible.maxOf { it.right }
                    // The window minus margins, up to the longest comfortable line (1.45 x 608px).
                    val expected = minOf(page.width * 0.78, 860.0)
                    assertTrue("$shown: text spans ${(right - left).toInt()} of ${page.width.toInt()}px", right - left >= expected)
                }
            }
        }
    }

    // --- driving the reader ----------------------------------------------------------------

    private data class Line(val id: String, val left: Double, val right: Double)

    private class Page(val width: Double, val visible: List<Line>, val all: List<Line>, val atEnd: Boolean)

    private class Turned(val endsOn: String)

    /** Every page from the first to the last, checking each one; returns where the text ends. */
    private fun turnThroughChapter(shown: Case): Turned {
        val seen = mutableMapOf<String, Int>()
        var page = 0
        var last: Page
        while (true) {
            last = measure()
            assertLinesInsideTheWindow(shown, last, "page ${page + 1}")
            assertTrue("$shown page ${page + 1} is empty", last.visible.isNotEmpty())
            for (line in last.visible) {
                seen[line.id]?.let { fail("$shown: a line on page ${page + 1} was already on page ${it + 1}") }
                seen[line.id] = page
            }
            if (!js("__reader.page(1)").toBoolean()) break
            page++
            assertTrue("$shown: more than 200 pages", page < 200)
        }
        assertTrue("$shown: the last page says it is the end", last.atEnd)
        val missing = last.all.count { it.id !in seen }
        assertEquals("$shown: lines never shown on any page (${page + 1} pages)", 0, missing)
        val end = last.all.last()
        return Turned(endsOn = if (end.right <= last.width / 2) "left" else "right")
    }

    private fun assertLinesInsideTheWindow(shown: Case, page: Page, where: String = "") {
        for (line in page.visible) {
            assertTrue("$shown $where: text touches the left edge at ${line.left}", line.left >= MIN_MARGIN)
            assertTrue("$shown $where: text runs off the right edge (${line.right} of ${page.width})", line.right <= page.width - MIN_MARGIN)
        }
    }

    private fun setUpComposition() {
        compose.setContent {
            val current = case ?: return@setContent
            key(current.id) {
                Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(current.widthDp.dp, current.heightDp.dp)) {
                    EpubWebView(
                        server = current.server,
                        request = PageRequest(current.id, current.url, restoreFraction = 0f),
                        settings = current.settings,
                        layout = current.layout,
                        scale = current.scale,
                        controller = current.controller,
                        onTap = {},
                        onScroll = {},
                        onSwipe = {},
                        onLink = { _, _ -> false },
                    )
                }
            }
        }
    }

    /** Opens a chapter of [paragraphs] paragraphs in a fresh WebView of the given size. */
    private fun show(paragraphs: Int, widthDp: Int, heightDp: Int, settings: ReaderSettings, layout: ReaderLayout): Case {
        val book = EpubParser.open(chapterEpub(paragraphs)).also { opened += it }
        val id = nextId++
        val draft = Case(id, EpubResourceServer(book, script, ""), EpubResourceServer.urlFor(book.spine[0].path), widthDp, heightDp, settings, layout)
        draft.server.css = ReaderCss.build(settings, layout, draft.scale)
        instrumentation.runOnMainSync { case = draft }
        compose.waitUntil(15_000) {
            var ready = false
            instrumentation.runOnMainSync { ready = draft.controller.loadedRequestId == id && draft.controller.pageReady }
            ready
        }
        Thread.sleep(400) // fonts and the first report settle
        return draft
    }

    private fun measure(): Page {
        val json = JSONObject(js(MEASURE))
        fun lines(array: JSONArray) = (0 until array.length()).map {
            val l = array.getJSONArray(it)
            Line(l.getString(0), l.getDouble(1), l.getDouble(2))
        }
        return Page(json.getDouble("w"), lines(json.getJSONArray("visible")), lines(json.getJSONArray("all")), json.getBoolean("atEnd"))
    }

    /** Runs [script] in the page and returns its result (strings unquoted). */
    private fun js(script: String): String {
        val latch = CountDownLatch(1)
        var result = "null"
        instrumentation.runOnMainSync {
            val web = checkNotNull(case?.controller?.webView) { "no WebView" }
            web.evaluateJavascript(script) { result = it; latch.countDown() }
        }
        check(latch.await(10, TimeUnit.SECONDS)) { "script timed out: $script" }
        return when (val value = JSONTokener(result).nextValue()) {
            is String -> value
            else -> value.toString()
        }
    }

    // --- test books ------------------------------------------------------------------------

    private fun chapterEpub(paragraphs: Int): File {
        var seed = 7L * paragraphs + 3
        fun word(): String {
            seed = (seed * 6364136223846793005L + 1442695040888963407L)
            return WORDS[((seed ushr 33) % WORDS.size).toInt()]
        }
        val text = (1..paragraphs).joinToString("\n") { p ->
            val words = 30 + (p * 37) % 70
            "<p>" + (1..words).joinToString(" ") { word() }.replaceFirstChar { it.uppercase() } + ".</p>"
        }
        val chapter = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>Letter</title></head>\n" +
            "<body><h2>Letter $paragraphs</h2>\n$text\n</body></html>"
        val file = File(context.cacheDir, "layout-$paragraphs-${System.nanoTime()}.epub")
        ZipOutputStream(file.outputStream()).use { zip ->
            fun put(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name)); zip.write(content.toByteArray()); zip.closeEntry()
            }
            put("mimetype", "application/epub+zip")
            put(
                "META-INF/container.xml",
                """<container xmlns="urn:oasis:names:tc:opendocument:xmlns:container" version="1.0">
                   <rootfiles><rootfile full-path="content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""",
            )
            put(
                "content.opf",
                """<package xmlns="http://www.idpf.org/2007/opf" version="3.0">
                   <metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>Layout</dc:title></metadata>
                   <manifest><item id="c1" href="c1.xhtml" media-type="application/xhtml+xml"/></manifest>
                   <spine><itemref idref="c1"/></spine></package>""",
            )
            put("c1.xhtml", chapter)
        }
        file.deleteOnExit()
        return file
    }

    private companion object {
        val PHONE = 412 to 915
        val TABLET_PORTRAIT = 800 to 1280
        val TABLET_LANDSCAPE = 1280 to 800

        /** Paragraph counts; between them two-page chapters end on either page. */
        val CHAPTER_LENGTHS = listOf(9, 12, 15, 18, 21, 24)

        /** Text closer than this to a window edge counts as cut off. */
        const val MIN_MARGIN = 12.0

        val WORDS = ("the of and to in a was that his he it with is for as had you not be her on at by which have " +
            "or from this him but all she they were my are me one their so an said them we who would been will no " +
            "when there if more out up into do any your what has man could other than our some very time upon about " +
            "may its only now like little then can should made did us such great before must two these see know over " +
            "much down after first good men own never most old shall day where those came come himself way work life " +
            "without go make well through being long say might how am too even again many back here think every people " +
            "went yet just thought nothing house hands mother father sister letter voyage ship sailors winter evening").split(" ")

        /**
         * Every line box of the chapter's text: [id, left, right] relative to the window. Ids are
         * stable across pages (text node index and line index), so a line can be followed.
         */
        val MEASURE = """
            (function () {
              var W = window.innerWidth, H = window.innerHeight;
              var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, null);
              var range = document.createRange(), all = [], visible = [], n = 0;
              while (walker.nextNode()) {
                var node = walker.currentNode;
                n++;
                if (!node.data.trim()) continue;
                range.selectNodeContents(node);
                var rects = range.getClientRects();
                for (var i = 0; i < rects.length; i++) {
                  var r = rects[i];
                  if (r.width < 1) continue;
                  var line = [n + ':' + i, r.left, r.right];
                  all.push(line);
                  if (r.right > 1 && r.left < W - 1 && r.bottom > 0 && r.top < H) visible.push(line);
                }
              }
              return JSON.stringify({ w: W, visible: visible, all: all, atEnd: __reader.atEnd() });
            })()
        """.trimIndent()
    }
}
