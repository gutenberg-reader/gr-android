package com.gutenbergreader.reader

import kotlin.math.roundToInt

import com.gutenbergreader.data.ReaderFont
import com.gutenbergreader.data.ReaderLayout
import com.gutenbergreader.data.ReaderSettings
import com.gutenbergreader.data.ReaderTheme

/** Colours of a reader theme, as CSS hex strings and ARGB ints. */
data class ReaderPalette(
    val background: String,
    val text: String,
    val link: String,
    val chrome: String,
) {
    val backgroundArgb: Int get() = argb(background)
    val textArgb: Int get() = argb(text)
    val chromeArgb: Int get() = argb(chrome)
    val isDark: Boolean get() = luminance(backgroundArgb) < 0.5

    private fun argb(hex: String): Int = (0xFF000000 or hex.removePrefix("#").toLong(16)).toInt()

    private fun luminance(color: Int): Double {
        val r = (color shr 16 and 0xFF) / 255.0
        val g = (color shr 8 and 0xFF) / 255.0
        val b = (color and 0xFF) / 255.0
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }
}

val ReaderTheme.palette: ReaderPalette
    get() = when (this) {
        ReaderTheme.Light -> ReaderPalette(background = "#FFFFFF", text = "#1C1B1F", link = "#1A5FB4", chrome = "#F3F1F6")
        ReaderTheme.Sepia -> ReaderPalette(background = "#F6EDD9", text = "#4A3B2A", link = "#8A4B14", chrome = "#EDE0C6")
        ReaderTheme.Dark -> ReaderPalette(background = "#121212", text = "#DEDAD3", link = "#8AB4F8", chrome = "#1E1E1E")
    }

/**
 * On tablets, how much to enlarge the page so that a comfortable line (608px of 16px text,
 * 60-75 characters) spans the window minus normal margins; in two-page layouts each page is
 * half the window. Without it a tablet shows a narrow column of small text in the middle of
 * the screen. Phones: always 1.
 */
fun readingScale(windowWidthDp: Float, layout: ReaderLayout, isTablet: Boolean): Float {
    if (!isTablet) return 1f
    val pageWidth = if (layout == ReaderLayout.TwoPages) windowWidthDp / 2 - 56 else windowWidthDp - 2 * 60
    return (pageWidth / 608f).coerceIn(1f, 1.45f)
}

/**
 * The WebView text zoom: the user's text size times the tablet [readingScale]. Text zoom scales
 * every font of the book (also ones set in px) and reflows the text.
 */
fun effectiveTextZoom(settings: ReaderSettings, scale: Float): Int = (settings.textZoom * scale).roundToInt()

/**
 * Stylesheet injected into every chapter. It is placed inside an XHTML document as
 * text, so it must never contain '<' or '&'.
 */
object ReaderCss {
    /** Space above and below the text on a page; images are capped to the room in between. */
    private const val PAGE_TOP_PX = 28
    private const val PAGE_BOTTOM_PX = 64

    /** A comfortable line at 100% text size: 38em of 16px, 60-75 characters. */
    private const val LINE_LENGTH_PX = 608f

    /**
     * @param layout the layout actually shown, which can differ from `settings.layout`:
     * two pages fall back to one on a window too small for them.
     * @param scale the tablet [readingScale]. It sets how wide a line may be; the fonts are
     * scaled by the WebView's text zoom (the user's text size times this scale), see
     * [effectiveTextZoom].
     */
    fun build(settings: ReaderSettings, layout: ReaderLayout = settings.layout, scale: Float = 1f): String {
        val palette = settings.theme.palette
        // The line length comes from the window (via the scale), not from the text size:
        // smaller text fits more words on a line instead of narrowing the column. Larger text
        // may widen it (38em) up to the window.
        val measure = "max(${(LINE_LENGTH_PX * scale.coerceAtLeast(0.1f)).roundToInt()}px, 38em)"
        return buildString {
            append("html{scroll-behavior:auto !important;-webkit-text-size-adjust:none;}")
            append("html,body{background-color:${palette.background} !important;color:${palette.text} !important;}")
            when (layout) {
                ReaderLayout.Scroll -> {
                    // A centred column of comfortable lines: on tablets lines would otherwise run
                    // to 200 characters.
                    append("body{margin:0 auto !important;max-width:$measure !important;padding:20px 22px 72px 22px !important;line-height:1.6;")
                    append("overflow-wrap:break-word;-webkit-hyphens:auto;hyphens:auto;}")
                    append("img,video{max-width:100% !important;height:auto !important;max-height:95vh;object-fit:contain;}")
                }
                ReaderLayout.SinglePage, ReaderLayout.TwoPages -> appendPaged(if (layout == ReaderLayout.TwoPages) 2 else 1, measure)
            }
            // Cover pages use <svg width="100%" height="100%" viewBox=…>; any height or
            // max-height rule collapses those to 0px in Chromium, so only cap the width.
            append("svg{max-width:100%;}")
            append("pre{white-space:pre-wrap;}")
            if (settings.theme != ReaderTheme.Light) {
                // Books often hard-code black text or white boxes; let the theme win.
                append("body *{color:inherit !important;background-color:transparent !important;}")
                append("a,a *{color:${palette.link} !important;}")
            } else {
                append("a{color:${palette.link};}")
            }
            when (settings.font) {
                ReaderFont.Original -> Unit
                ReaderFont.Serif -> append("body,body *{font-family:'Noto Serif',Georgia,serif !important;}")
                ReaderFont.Sans -> append("body,body *{font-family:Roboto,'Noto Sans',sans-serif !important;}")
            }
        }
    }

    /**
     * Pages are CSS columns on <body>, which is exactly one screen in size and clips the
     * rest; reader.js turns pages by scrolling the body sideways one screen ("spread" of
     * [pages] columns) at a time. With side padding of half the column gap, one spread is
     * always exactly 100vw. The gap grows on wide screens so a page never gets wider than
     * [measure].
     *
     * The overflow must stay inside <body>: if the document itself overflowed sideways,
     * Android's WebView would widen the layout viewport up to 4x ("shrink to fit") and every
     * vw-based size would be wrong.
     */
    private fun StringBuilder.appendPaged(pages: Int, measure: String) {
        val gap = if (pages == 1) "max(44px, 100vw - $measure)" else "max(56px, 50vw - $measure)"
        append("html{height:100vh !important;width:100vw !important;margin:0 !important;padding:0 !important;overflow:hidden !important;}")
        append("body{height:100vh !important;width:100vw !important;margin:0 !important;box-sizing:border-box !important;")
        append("padding:${PAGE_TOP_PX}px calc($gap / 2) ${PAGE_BOTTOM_PX}px calc($gap / 2) !important;")
        append("column-count:$pages !important;column-gap:$gap !important;column-fill:auto !important;overflow:hidden !important;")
        append("max-width:none !important;line-height:1.6;overflow-wrap:break-word;-webkit-hyphens:auto;hyphens:auto;}")
        append("img,video{max-width:100% !important;height:auto !important;object-fit:contain;")
        append("max-height:calc(100vh - ${PAGE_TOP_PX + PAGE_BOTTOM_PX}px) !important;}")
        append("img,svg,video,figure,table,tr,pre,blockquote{break-inside:avoid;}")
        append("h1,h2,h3,h4,h5,h6{break-after:avoid;}")
    }
}
