package com.gutenbergreader

import android.app.Application
import android.content.Context
import com.gutenbergreader.data.DownloadCoordinator
import com.gutenbergreader.data.LibraryPreferences
import com.gutenbergreader.data.LibraryRepository
import com.gutenbergreader.data.ReaderPreferences
import com.gutenbergreader.gutenberg.GutenbergClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

class GutenbergReaderApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** Manual dependency wiring; one instance per process. */
class AppContainer(context: Context) {
    /** Outlives screens: downloads and final progress saves run here. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val library = LibraryRepository(File(context.filesDir, "library"))
    val gutenberg = GutenbergClient()
    val downloads = DownloadCoordinator(gutenberg, library, File(context.cacheDir, "downloads"), appScope)
    val readerPreferences = ReaderPreferences(context)
    val libraryPreferences = LibraryPreferences(context)

    /** The reader's injected script, read once from assets. */
    val readerScript: ByteArray by lazy {
        context.assets.open("reader/reader.js").use { it.readBytes() }
    }

    init {
        appScope.launch { library.load() }
    }
}

val Context.appContainer: AppContainer
    get() = (applicationContext as GutenbergReaderApp).container
