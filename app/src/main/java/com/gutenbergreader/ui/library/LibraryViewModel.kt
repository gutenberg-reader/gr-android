package com.gutenbergreader.ui.library

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gutenbergreader.data.Book
import com.gutenbergreader.data.LibraryFilter
import com.gutenbergreader.data.LibraryLayout
import com.gutenbergreader.data.LibraryPreferences
import com.gutenbergreader.data.LibraryRepository
import com.gutenbergreader.data.LibrarySettings
import com.gutenbergreader.epub.InvalidEpubException
import com.gutenbergreader.ui.displayName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

sealed interface LibraryEvent {
    data class OpenBook(val bookId: String) : LibraryEvent
    data class Message(val text: String) : LibraryEvent
}

data class LibraryUiState(
    /** Books to show, after the filter, most recently read first. */
    val books: List<Book> = emptyList(),
    val totalCount: Int = 0,
    val favoriteCount: Int = 0,
    val layout: LibraryLayout = LibraryLayout.Grid,
    val filter: LibraryFilter = LibraryFilter.All,
)

/** The books a filter shows, most recently read (or added) first. */
fun visibleBooks(books: List<Book>, filter: LibraryFilter): List<Book> =
    books
        .filter { filter == LibraryFilter.All || it.favorite }
        .sortedByDescending { it.lastOpenedAt ?: it.addedAt }

private fun buildState(books: List<Book>, settings: LibrarySettings) = LibraryUiState(
    books = visibleBooks(books, settings.filter),
    totalCount = books.size,
    favoriteCount = books.count { it.favorite },
    layout = settings.layout,
    filter = settings.filter,
)

class LibraryViewModel(
    private val library: LibraryRepository,
    private val preferences: LibraryPreferences,
) : ViewModel() {

    val state: StateFlow<LibraryUiState> = combine(library.books, preferences.settings, ::buildState)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            // Start from the current values so the screen never flashes the empty state.
            buildState(library.books.value, preferences.settings.value),
        )

    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing.asStateFlow()

    private val _events = Channel<LibraryEvent>(Channel.BUFFERED)
    val events: Flow<LibraryEvent> = _events.receiveAsFlow()

    fun coverFile(book: Book): File? = library.coverFile(book)

    fun setLayout(layout: LibraryLayout) = preferences.setLayout(layout)

    fun setFilter(filter: LibraryFilter) = preferences.setFilter(filter)

    fun toggleFavorite(book: Book) {
        viewModelScope.launch { library.setFavorite(book.id, !book.favorite) }
    }

    /** Copies a user-picked EPUB into the library, then opens it. */
    fun import(resolver: ContentResolver, uri: Uri) {
        viewModelScope.launch {
            _importing.value = true
            try {
                val book = importFromUri(library, resolver, uri)
                _events.send(LibraryEvent.OpenBook(book.id))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(LibraryEvent.Message(importErrorMessage(e)))
            } finally {
                _importing.value = false
            }
        }
    }

    fun delete(book: Book) {
        viewModelScope.launch {
            library.delete(book.id)
            _events.send(LibraryEvent.Message("Removed “${book.title}”"))
        }
    }
}

suspend fun importFromUri(library: LibraryRepository, resolver: ContentResolver, uri: Uri): Book {
    val name = withContext(Dispatchers.IO) { resolver.displayName(uri) }
    return library.importEpub(
        source = { resolver.openInputStream(uri) ?: throw IOException("The file could not be opened") },
        fallbackTitle = name,
    )
}

fun importErrorMessage(e: Exception): String = when (e) {
    is InvalidEpubException -> "That file isn't a readable EPUB."
    is SecurityException -> "Permission to read that file was denied."
    else -> "Import failed: ${e.message ?: "unknown error"}"
}
