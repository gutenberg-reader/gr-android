package com.gutenbergreader.ui.details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gutenbergreader.data.Book
import com.gutenbergreader.data.LibraryRepository
import com.gutenbergreader.gutenberg.GutenbergClient
import com.gutenbergreader.gutenberg.GutenbergDetails
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class BookDetailsUiState(
    val book: Book? = null,
    val cover: File? = null,
    val details: GutenbergDetails? = null,
    /** Fetching from gutenberg.org (first load or refresh). */
    val loading: Boolean = true,
    val error: String? = null,
    val bookMissing: Boolean = false,
)

/**
 * Details of a library book downloaded from Project Gutenberg. Saved details are shown
 * immediately (works offline); otherwise they are fetched from the book's page and saved.
 */
class BookDetailsViewModel(
    private val bookId: String,
    private val library: LibraryRepository,
    private val client: GutenbergClient,
) : ViewModel() {

    private val _state = MutableStateFlow(BookDetailsUiState())
    val state: StateFlow<BookDetailsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val book = library.get(bookId)
            val gutenbergId = book?.gutenbergId
            if (book == null || gutenbergId == null) {
                _state.update { it.copy(loading = false, bookMissing = true) }
                return@launch
            }
            val cached = library.cachedDetails(gutenbergId)
            _state.update { it.copy(book = book, cover = library.coverFile(book), details = cached, loading = cached == null) }
            if (cached == null) fetch(gutenbergId)
        }
        // Keep favourite state and reading progress current.
        viewModelScope.launch {
            library.books.collect { books ->
                books.firstOrNull { it.id == bookId }?.let { book -> _state.update { it.copy(book = book) } }
            }
        }
    }

    fun refresh() {
        val gutenbergId = _state.value.book?.gutenbergId ?: return
        if (_state.value.loading && _state.value.details != null) return
        viewModelScope.launch { fetch(gutenbergId) }
    }

    fun toggleFavorite() {
        val book = _state.value.book ?: return
        viewModelScope.launch { library.setFavorite(book.id, !book.favorite) }
    }

    private suspend fun fetch(gutenbergId: Int) {
        _state.update { it.copy(loading = true, error = null) }
        try {
            val details = client.fetchDetails(gutenbergId)
            library.saveDetails(details)
            _state.update { it.copy(details = details, loading = false) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(loading = false, error = e.message ?: "Couldn't load the book's details.") }
        }
    }
}
