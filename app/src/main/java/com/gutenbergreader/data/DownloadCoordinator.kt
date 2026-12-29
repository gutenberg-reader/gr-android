package com.gutenbergreader.data

import com.gutenbergreader.epub.InvalidEpubException
import com.gutenbergreader.gutenberg.GutenbergBook
import com.gutenbergreader.gutenberg.GutenbergClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

/** Progress of an active download: 0..1, or null while the size is unknown. */
data class DownloadProgress(val fraction: Float?)

sealed interface DownloadResult {
    val gutenbergId: Int

    data class Success(override val gutenbergId: Int, val book: Book) : DownloadResult
    data class Failure(override val gutenbergId: Int, val message: String) : DownloadResult
}

/**
 * Downloads Gutenberg EPUBs into the library. Runs in the application scope so a
 * download keeps going when the user leaves the search screen.
 */
class DownloadCoordinator(
    private val client: GutenbergClient,
    private val library: LibraryRepository,
    private val tempDir: File,
    private val scope: CoroutineScope,
) {
    private val _active = MutableStateFlow<Map<Int, DownloadProgress>>(emptyMap())
    val active: StateFlow<Map<Int, DownloadProgress>> = _active.asStateFlow()

    private val _results = MutableSharedFlow<DownloadResult>(extraBufferCapacity = 16)
    val results: SharedFlow<DownloadResult> = _results.asSharedFlow()

    fun start(book: GutenbergBook) {
        var alreadyRunning = false
        _active.update { current ->
            alreadyRunning = book.id in current
            if (alreadyRunning) current else current + (book.id to DownloadProgress(null))
        }
        if (alreadyRunning) return

        scope.launch {
            val temp = File(tempDir, "pg-${book.id}.epub.part")
            val result = try {
                library.findByGutenbergId(book.id)?.let { existing ->
                    DownloadResult.Success(book.id, existing)
                } ?: run {
                    val url = client.resolveEpubUrl(book.id)
                    client.download(url, temp) { fraction ->
                        _active.update { it + (book.id to DownloadProgress(fraction)) }
                    }
                    val added = library.importEpub(
                        source = { temp.inputStream() },
                        gutenbergId = book.id,
                        fallbackTitle = book.title,
                        fallbackAuthor = book.author,
                    )
                    DownloadResult.Success(book.id, added)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvalidEpubException) {
                DownloadResult.Failure(book.id, "The downloaded file is not a readable EPUB.")
            } catch (e: Exception) {
                DownloadResult.Failure(book.id, e.message ?: "Download failed.")
            } finally {
                temp.delete()
                _active.update { it - book.id }
            }
            _results.emit(result)
            // Keep the book's gutenberg.org page details for offline viewing (best effort).
            if (result is DownloadResult.Success && library.cachedDetails(book.id) == null) {
                runCatching { client.fetchDetails(book.id) }.getOrNull()?.let { library.saveDetails(it) }
            }
        }
    }
}
