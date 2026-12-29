package com.gutenbergreader.data

import com.gutenbergreader.epub.EpubParser
import com.gutenbergreader.gutenberg.GutenbergDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest

/**
 * The user's books. EPUBs and covers are copied into app storage, so a book stays readable
 * after the original file is moved or deleted; the index is a small JSON file.
 */
class LibraryRepository(rootDir: File) {

    private val booksDir = File(rootDir, "books")
    private val coversDir = File(rootDir, "covers")
    private val indexFile = File(rootDir, "library.json")
    private val detailsDir = File(rootDir, "details")
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(Book.serializer())

    private val mutex = Mutex()
    private var loaded = false
    private val _books = MutableStateFlow<List<Book>>(emptyList())
    val books: StateFlow<List<Book>> = _books.asStateFlow()

    fun bookFile(book: Book): File = File(booksDir, book.fileName)

    fun coverFile(book: Book): File? = book.coverFileName?.let { File(coversDir, it) }?.takeIf { it.exists() }

    suspend fun load() = mutex.withLock { ensureLoaded() }

    suspend fun get(id: String): Book? = mutex.withLock {
        ensureLoaded()
        _books.value.firstOrNull { it.id == id }
    }

    suspend fun findByGutenbergId(gutenbergId: Int): Book? = mutex.withLock {
        ensureLoaded()
        _books.value.firstOrNull { it.gutenbergId == gutenbergId }
    }

    /**
     * Copies an EPUB into the library and returns its entry. Importing the same local file
     * twice, or re-downloading a Gutenberg book, returns the existing entry.
     *
     * @throws com.gutenbergreader.epub.InvalidEpubException if the data is not a readable EPUB.
     */
    suspend fun importEpub(
        source: () -> InputStream,
        gutenbergId: Int? = null,
        fallbackTitle: String? = null,
        fallbackAuthor: String? = null,
    ): Book = withContext(Dispatchers.IO) {
        booksDir.mkdirs()
        coversDir.mkdirs()
        val temp = File.createTempFile("import-", ".part", booksDir)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            source().use { input ->
                DigestInputStream(input, digest).use { digesting ->
                    temp.outputStream().use { output -> digesting.copyTo(output) }
                }
            }
            val id = gutenbergId?.let { "pg-$it" } ?: ("local-" + digest.digest().toHex().take(20))
            get(id)?.takeIf { bookFile(it).exists() }?.let { return@withContext it }

            val (metadata, coverBytes) = EpubParser.open(temp).use { it.metadata to it.readCover() }

            val fileName = "$id.epub"
            val target = File(booksDir, fileName)
            target.delete()
            if (!temp.renameTo(target)) temp.copyTo(target, overwrite = true)

            val coverExtension = metadata.coverPath?.substringAfterLast('.', "")?.lowercase()
            val coverFileName = if (coverBytes != null && coverExtension in RASTER_EXTENSIONS) {
                "$id.$coverExtension".also { File(coversDir, it).writeBytes(coverBytes) }
            } else {
                null
            }

            val book = Book(
                id = id,
                title = metadata.title ?: fallbackTitle?.removeSuffix(".epub") ?: "Untitled",
                author = metadata.authors.joinToString(", ").ifEmpty { null } ?: fallbackAuthor,
                fileName = fileName,
                coverFileName = coverFileName,
                gutenbergId = gutenbergId,
                addedAt = System.currentTimeMillis(),
            )
            edit { books -> books.filterNot { it.id == id } + book }
            book
        } finally {
            temp.delete()
        }
    }

    suspend fun delete(id: String) {
        var removed: Book? = null
        edit { books ->
            removed = books.firstOrNull { it.id == id }
            books.filterNot { it.id == id }
        }
        removed?.let { book ->
            withContext(Dispatchers.IO) {
                bookFile(book).delete()
                book.coverFileName?.let { File(coversDir, it).delete() }
                book.gutenbergId?.let { detailsFile(it).delete() }
            }
        }
    }

    /** Gutenberg page details saved for offline use, or null if never fetched. */
    suspend fun cachedDetails(gutenbergId: Int): GutenbergDetails? = withContext(Dispatchers.IO) {
        val file = detailsFile(gutenbergId)
        if (!file.exists()) return@withContext null
        runCatching { json.decodeFromString(GutenbergDetails.serializer(), file.readText()) }.getOrNull()
    }

    suspend fun saveDetails(details: GutenbergDetails) = withContext(Dispatchers.IO) {
        detailsDir.mkdirs()
        val file = detailsFile(details.gutenbergId)
        val temp = File(detailsDir, file.name + ".tmp")
        temp.writeText(json.encodeToString(GutenbergDetails.serializer(), details))
        if (!temp.renameTo(file)) {
            temp.copyTo(file, overwrite = true)
            temp.delete()
        }
    }

    private fun detailsFile(gutenbergId: Int) = File(detailsDir, "pg-$gutenbergId.json")

    suspend fun setFavorite(id: String, favorite: Boolean) = edit { books ->
        books.map { if (it.id == id) it.copy(favorite = favorite) else it }
    }

    suspend fun markOpened(id: String) = edit { books ->
        books.map { if (it.id == id) it.copy(lastOpenedAt = System.currentTimeMillis()) else it }
    }

    suspend fun updateProgress(id: String, position: ReadingPosition, progress: Float) = edit { books ->
        books.map {
            if (it.id == id) it.copy(position = position, progress = progress, lastOpenedAt = System.currentTimeMillis()) else it
        }
    }

    // --- persistence -----------------------------------------------------------------

    private suspend fun edit(transform: (List<Book>) -> List<Book>) = mutex.withLock {
        ensureLoaded()
        val updated = transform(_books.value)
        if (updated != _books.value) {
            withContext(Dispatchers.IO) { writeIndex(updated) }
            _books.value = updated
        }
    }

    /** Must be called with [mutex] held. */
    private suspend fun ensureLoaded() {
        if (loaded) return
        _books.value = withContext(Dispatchers.IO) { readIndex() }
        loaded = true
    }

    private fun readIndex(): List<Book> {
        if (!indexFile.exists()) return emptyList()
        val books = runCatching { json.decodeFromString(serializer, indexFile.readText()) }.getOrElse {
            // Keep the unreadable file for inspection rather than silently overwriting it.
            indexFile.copyTo(File(indexFile.parentFile, "library.corrupt.json"), overwrite = true)
            emptyList()
        }
        return books.filter { bookFile(it).exists() }
    }

    private fun writeIndex(books: List<Book>) {
        indexFile.parentFile?.mkdirs()
        val temp = File(indexFile.parentFile, "library.json.tmp")
        temp.writeText(json.encodeToString(serializer, books))
        if (!temp.renameTo(indexFile)) {
            temp.copyTo(indexFile, overwrite = true)
            temp.delete()
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private companion object {
        val RASTER_EXTENSIONS = setOf("jpg", "jpeg", "png", "gif", "webp")
    }
}
