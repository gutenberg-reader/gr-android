package com.gutenbergreader.ui.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gutenbergreader.data.LibraryRepository
import com.gutenbergreader.data.ReaderPreferences
import com.gutenbergreader.data.ReaderSettings
import com.gutenbergreader.data.ReadingPosition
import com.gutenbergreader.epub.EpubBook
import com.gutenbergreader.epub.EpubParser
import com.gutenbergreader.epub.TocEntry
import com.gutenbergreader.reader.EpubResourceServer
import com.gutenbergreader.reader.ReaderCss
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A chapter load for the WebView; [id] changes on every navigation, even to the same URL. */
data class PageRequest(val id: Long, val url: String, val restoreFraction: Float?)

data class ReaderUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val bookTitle: String = "",
    val toc: List<TocEntry> = emptyList(),
    val chapterCount: Int = 0,
    val chapterIndex: Int = 0,
    val chapterPath: String? = null,
    val chapterTitle: String? = null,
    val chapterFraction: Float = 0f,
    val atChapterEnd: Boolean = false,
    /** 1-based screen page in the chapter and the number of pages; null when scrolling. */
    val page: Int? = null,
    val pageCount: Int? = null,
    val bookProgress: Float = 0f,
    val request: PageRequest? = null,
) {
    val hasPrevious: Boolean get() = chapterIndex > 0
    val hasNext: Boolean get() = chapterIndex < chapterCount - 1
}

class ReaderViewModel(
    private val bookId: String,
    private val library: LibraryRepository,
    private val preferences: ReaderPreferences,
    private val readerScript: () -> ByteArray,
    private val appScope: CoroutineScope,
) : ViewModel() {

    private var epub: EpubBook? = null

    /** Available once the book is open. */
    var server: EpubResourceServer? = null
        private set

    val settings: StateFlow<ReaderSettings> = preferences.settings

    private val _state = MutableStateFlow(ReaderUiState())
    val state: StateFlow<ReaderUiState> = _state.asStateFlow()

    private var requestCounter = 0L
    private var saveJob: Job? = null
    private var positionChanged = false

    init {
        viewModelScope.launch { open() }
    }

    private suspend fun open() {
        val book = library.get(bookId)
        if (book == null) {
            _state.update { it.copy(loading = false, error = "This book is no longer in your library.") }
            return
        }
        val opened = try {
            withContext(Dispatchers.IO) {
                EpubParser.open(library.bookFile(book)).also { readerScript() }
            }
        } catch (e: Exception) {
            _state.update { it.copy(loading = false, error = "Couldn't open this book. ${e.message.orEmpty()}") }
            return
        }
        epub = opened
        server = EpubResourceServer(opened, readerScript(), ReaderCss.build(preferences.settings.value))
        _state.update {
            it.copy(
                loading = false,
                bookTitle = book.title,
                toc = opened.toc,
                chapterCount = opened.spine.size,
            )
        }
        val saved = book.position
        val index = saved?.chapterIndex?.coerceIn(0, opened.spine.lastIndex) ?: 0
        goTo(index, fraction = saved?.chapterFraction ?: 0f)
        positionChanged = false
        library.markOpened(bookId)
    }

    fun nextChapter() = goTo(_state.value.chapterIndex + 1)

    /** Goes to the previous chapter; at its end when paging backwards, at its start otherwise. */
    fun previousChapter(atEnd: Boolean = false) =
        goTo(_state.value.chapterIndex - 1, fraction = if (atEnd) 1f else 0f)

    fun openTocEntry(entry: TocEntry) {
        val index = entry.path?.let { epub?.spineIndexOf(it) } ?: -1
        if (index >= 0) goTo(index, fragment = entry.fragment)
    }

    /** A link inside the book was tapped. Returns false when it does not lead to a chapter. */
    fun onLinkClicked(path: String, fragment: String?): Boolean {
        val index = epub?.spineIndexOf(path) ?: -1
        if (index < 0) return false
        goTo(index, fragment = fragment)
        return true
    }

    fun onScrolled(spot: ReadingSpot) {
        val book = epub ?: return
        val fraction = spot.fraction
        _state.update {
            it.copy(
                chapterFraction = fraction,
                atChapterEnd = spot.atEnd,
                page = spot.page,
                pageCount = spot.pageCount,
                bookProgress = book.progressOf(it.chapterIndex, fraction),
                // Keep the current position in the request (same id, so nothing reloads). If the
                // WebView is recreated — rotation, window resize, split screen — it then reopens
                // the chapter where the reader is now, not where the chapter was first opened.
                request = it.request?.let { request ->
                    request.copy(url = request.url.substringBefore('#'), restoreFraction = fraction)
                },
            )
        }
        scheduleSave()
    }

    fun updateSettings(transform: (ReaderSettings) -> ReaderSettings) = preferences.update(transform)

    /** Saves the position now; called when the app goes to the background. */
    fun flush() {
        saveJob?.cancel()
        if (!positionChanged || epub == null) return
        positionChanged = false
        val snapshot = _state.value
        appScope.launch { persist(snapshot) }
    }

    private fun goTo(index: Int, fragment: String? = null, fraction: Float = 0f) {
        val book = epub ?: return
        if (index !in book.spine.indices) return
        val item = book.spine[index]
        _state.update {
            it.copy(
                chapterIndex = index,
                chapterPath = item.path,
                chapterTitle = book.chapterTitles[index],
                chapterFraction = fraction,
                atChapterEnd = false,
                page = null,
                pageCount = null,
                bookProgress = book.progressOf(index, fraction),
                request = PageRequest(
                    id = ++requestCounter,
                    url = EpubResourceServer.urlFor(item.path, fragment),
                    restoreFraction = if (fragment == null) fraction else null,
                ),
            )
        }
        scheduleSave()
    }

    private fun scheduleSave() {
        positionChanged = true
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(1_000)
            positionChanged = false
            persist(_state.value)
        }
    }

    private suspend fun persist(state: ReaderUiState) {
        library.updateProgress(
            id = bookId,
            position = ReadingPosition(state.chapterIndex, state.chapterFraction),
            progress = state.bookProgress,
        )
    }

    override fun onCleared() {
        flush()
        epub?.close()
    }
}
