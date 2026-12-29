package com.gutenbergreader.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gutenbergreader.data.DownloadCoordinator
import com.gutenbergreader.data.DownloadProgress
import com.gutenbergreader.data.DownloadResult
import com.gutenbergreader.data.LibraryRepository
import com.gutenbergreader.gutenberg.GutenbergBook
import com.gutenbergreader.gutenberg.GutenbergClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    /** The query whose results are shown; null means the "most popular" listing. */
    val activeQuery: String? = null,
    val results: List<GutenbergBook> = emptyList(),
    val nextPageUrl: String? = null,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
)

sealed interface SearchEvent {
    data class OpenBook(val bookId: String) : SearchEvent
    data class Message(val text: String) : SearchEvent
}

class SearchViewModel(
    private val client: GutenbergClient,
    private val downloads: DownloadCoordinator,
    private val library: LibraryRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    val activeDownloads: StateFlow<Map<Int, DownloadProgress>> = downloads.active

    /** Gutenberg ids already in the library. */
    val downloadedIds: StateFlow<Set<Int>> = library.books
        .map { books -> books.mapNotNull { it.gutenbergId }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    private val _events = Channel<SearchEvent>(Channel.BUFFERED)
    val events: Flow<SearchEvent> = _events.receiveAsFlow()

    /** The book to open as soon as its download finishes (the last one tapped). */
    private var openWhenReady: Int? = null
    private var pageJob: Job? = null

    init {
        viewModelScope.launch {
            downloads.results.collect { result ->
                when (result) {
                    is DownloadResult.Success -> if (result.gutenbergId == openWhenReady) {
                        openWhenReady = null
                        _events.send(SearchEvent.OpenBook(result.book.id))
                    }
                    is DownloadResult.Failure -> {
                        if (result.gutenbergId == openWhenReady) openWhenReady = null
                        _events.send(SearchEvent.Message("Download failed: ${result.message}"))
                    }
                }
            }
        }
        runSearch(null)
    }

    fun onQueryChange(query: String) = _state.update { it.copy(query = query) }

    fun submit() = runSearch(_state.value.query.trim().ifEmpty { null })

    fun clearQuery() {
        val wasSearching = _state.value.activeQuery != null
        _state.update { it.copy(query = "") }
        if (wasSearching) runSearch(null)
    }

    fun retry() {
        if (_state.value.results.isEmpty()) runSearch(_state.value.activeQuery) else loadMore()
    }

    fun loadMore() {
        val current = _state.value
        val next = current.nextPageUrl ?: return
        if (current.loading || current.loadingMore) return
        _state.update { it.copy(loadingMore = true, error = null) }
        pageJob = viewModelScope.launch {
            try {
                val page = client.loadPage(next)
                _state.update { state ->
                    state.copy(
                        results = (state.results + page.books).distinctBy { it.id },
                        nextPageUrl = page.nextPageUrl?.takeIf { it != next },
                        loadingMore = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loadingMore = false, error = e.message ?: "Could not load more books") }
            }
        }
    }

    /** Opens the book if it is already downloaded, otherwise downloads it and then opens it. */
    fun onBookSelected(book: GutenbergBook) {
        viewModelScope.launch {
            val existing = library.findByGutenbergId(book.id)
            if (existing != null) {
                _events.send(SearchEvent.OpenBook(existing.id))
            } else {
                openWhenReady = book.id
                downloads.start(book)
            }
        }
    }

    private fun runSearch(query: String?) {
        pageJob?.cancel()
        _state.update {
            it.copy(activeQuery = query, results = emptyList(), nextPageUrl = null, loading = true, loadingMore = false, error = null)
        }
        pageJob = viewModelScope.launch {
            try {
                val page = client.search(query)
                _state.update { it.copy(results = page.books, nextPageUrl = page.nextPageUrl, loading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.message ?: "Search failed") }
            }
        }
    }
}
