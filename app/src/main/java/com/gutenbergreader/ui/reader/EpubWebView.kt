package com.gutenbergreader.ui.reader

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.gutenbergreader.data.ReaderLayout
import com.gutenbergreader.data.ReaderSettings
import com.gutenbergreader.reader.EpubResourceServer
import com.gutenbergreader.reader.ReaderCss
import com.gutenbergreader.reader.effectiveTextZoom
import com.gutenbergreader.reader.palette
import org.json.JSONObject

/** Receives calls from reader.js. Methods run on a WebView binder thread, so hop to main. */
class ReaderBridge(
    private val post: (Runnable) -> Unit,
    private val tapHandler: (Float) -> Unit,
    private val scrollHandler: (ReadingSpot) -> Unit,
    private val swipeHandler: (Int) -> Unit,
) {
    @JavascriptInterface
    fun onTap(x: Float) = post { tapHandler(x.coerceIn(0f, 1f)) }

    /** [page] and [pages] are 1-based screen pages in the paged layouts, 0 when scrolling. */
    @JavascriptInterface
    fun onScroll(fraction: Float, atEnd: Boolean, page: Int, pages: Int) = post {
        scrollHandler(ReadingSpot(fraction.coerceIn(0f, 1f), atEnd, page.takeIf { it > 0 }, pages.takeIf { it > 0 }))
    }

    /**
     * Finger swipes in the paged layouts. 0: a page slide started (reader.js animates it);
     * 1 / -1: swiped past the chapter's last / first page, so open the next / previous one.
     */
    @JavascriptInterface
    fun onSwipe(direction: Int) = post { swipeHandler(direction.coerceIn(-1, 1)) }

    companion object {
        const val NAME = "ReaderBridge"
    }
}

/** Imperative handle on the WebView, for page turns and chapter loads. Main thread only. */
class ReaderWebController {
    internal var webView: WebView? = null
    internal var loadedRequestId: Long = -1
        private set

    /** False while a chapter loads, so late scroll reports from the old page are ignored. */
    internal var pageReady = false
        private set

    private var pendingRestore: Float? = null
    private var appliedCss: String? = null

    internal fun load(request: PageRequest) {
        val web = webView ?: return
        loadedRequestId = request.id
        pendingRestore = request.restoreFraction
        pageReady = false
        web.alpha = 0f // revealed once scrolled into place, so the reader never sees a jump
        web.loadUrl(request.url)
    }

    internal fun onPageFinished(web: WebView) {
        val restore = pendingRestore
        pendingRestore = null
        val script = if (restore != null) {
            "window.__reader && __reader.scrollToFraction($restore)"
        } else {
            "window.__reader && __reader.report()"
        }
        web.evaluateJavascript(script) {
            pageReady = true
            web.alpha = 1f
            // The script's own report can arrive just before pageReady and be dropped;
            // report once more so the page counter is right as soon as a chapter opens.
            web.evaluateJavascript("window.__reader && __reader.report()", null)
        }
    }

    internal fun applyStyle(css: String) {
        if (css == appliedCss) return
        appliedCss = css
        webView?.evaluateJavascript("window.__reader && __reader.setStyle(${JSONObject.quote(css)})", null)
    }

    /** Scrolls a screen forward or back; [onResult] gets false if already at that edge. */
    fun page(direction: Int, onResult: (moved: Boolean) -> Unit) {
        val web = webView ?: return
        if (!pageReady) return
        web.evaluateJavascript("window.__reader ? __reader.page($direction) : false") { onResult(it == "true") }
    }
}

/** Where the reader is in the current chapter, as reported by reader.js. */
data class ReadingSpot(val fraction: Float, val atEnd: Boolean, val page: Int?, val pageCount: Int?)

/**
 * @param layout the layout to show (two pages already reduced to one on small windows).
 * @param scale the tablet reading scale ([com.gutenbergreader.reader.readingScale]).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun EpubWebView(
    server: EpubResourceServer,
    request: PageRequest?,
    settings: ReaderSettings,
    layout: ReaderLayout,
    controller: ReaderWebController,
    scale: Float = 1f,
    onTap: (Float) -> Unit,
    onScroll: (ReadingSpot) -> Unit,
    onSwipe: (Int) -> Unit,
    onLink: (path: String, fragment: String?) -> Boolean,
    modifier: Modifier = Modifier,
) {
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnScroll by rememberUpdatedState(onScroll)
    val currentOnSwipe by rememberUpdatedState(onSwipe)
    val currentOnLink by rememberUpdatedState(onLink)
    val css = remember(settings.theme, settings.font, layout, scale) { ReaderCss.build(settings, layout, scale) }
    val background = settings.theme.palette.backgroundArgb
    val textZoom = effectiveTextZoom(settings, scale)

    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                // AndroidView's default WRAP_CONTENT height makes Chromium force a zero layout
                // height, so CSS `vh` units become 0 and the paged layouts collapse.
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                setBackgroundColor(background)
                isVerticalScrollBarEnabled = true
                isHorizontalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                this.settings.apply {
                    javaScriptEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    domStorageEnabled = false
                    cacheMode = WebSettings.LOAD_NO_CACHE
                    mediaPlaybackRequiresUserGesture = true
                    setSupportZoom(false)
                    builtInZoomControls = false
                    displayZoomControls = false
                    this.textZoom = textZoom
                }
                addJavascriptInterface(
                    ReaderBridge(
                        post = { post(it) },
                        tapHandler = { currentOnTap(it) },
                        scrollHandler = { spot -> if (controller.pageReady) currentOnScroll(spot) },
                        swipeHandler = { direction -> currentOnSwipe(direction) },
                    ),
                    ReaderBridge.NAME,
                )
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse =
                        server.handle(request)

                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        val url = request.url
                        val bookPath = EpubResourceServer.bookPathOf(url)
                        when {
                            bookPath != null -> currentOnLink(bookPath, url.fragment)
                            url.host == EpubResourceServer.HOST -> Unit
                            else -> openExternally(view.context, url)
                        }
                        return true
                    }

                    override fun onPageFinished(view: WebView, url: String?) = controller.onPageFinished(view)

                    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                        // Keep the app alive; the reader can be reopened.
                        controller.webView = null
                        return true
                    }
                }
                controller.webView = this
            }
        },
        update = { web ->
            web.setBackgroundColor(background)
            if (web.settings.textZoom != textZoom) {
                web.settings.textZoom = textZoom
                // The text reflows (and page breaks move); return to the same part of the chapter.
                web.postDelayed({ web.evaluateJavascript("window.__reader && __reader.restoreLast()", null) }, 300)
            }
            // Chapters loaded from now on get this stylesheet; the open one is restyled live.
            server.css = css
            controller.applyStyle(css)
            if (request != null && request.id != controller.loadedRequestId) controller.load(request)
        },
        onRelease = { web ->
            if (controller.webView === web) controller.webView = null
            web.stopLoading()
            web.destroy()
        },
    )
}

private fun openExternally(context: Context, uri: Uri) {
    if (uri.scheme !in setOf("http", "https", "mailto")) return
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // Nothing can open it; ignore the tap.
    }
}
