package com.gutenbergreader.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How the library shows books: cover grid ("icons") or compact list. */
enum class LibraryLayout { Grid, List }

/** Which books the library shows. */
enum class LibraryFilter { All, Favorites }

data class LibrarySettings(
    val layout: LibraryLayout = LibraryLayout.Grid,
    val filter: LibraryFilter = LibraryFilter.All,
)

/** Library view choices, remembered across app restarts. */
class LibraryPreferences(context: Context) {

    private val prefs = context.getSharedPreferences("library_settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<LibrarySettings> = _settings.asStateFlow()

    fun setLayout(layout: LibraryLayout) = update { it.copy(layout = layout) }

    fun setFilter(filter: LibraryFilter) = update { it.copy(filter = filter) }

    private fun update(transform: (LibrarySettings) -> LibrarySettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        prefs.edit {
            putString(KEY_LAYOUT, updated.layout.name)
            putString(KEY_FILTER, updated.filter.name)
        }
    }

    private fun read() = LibrarySettings(
        layout = prefs.getString(KEY_LAYOUT, null)
            ?.let { name -> LibraryLayout.entries.firstOrNull { it.name == name } } ?: LibraryLayout.Grid,
        filter = prefs.getString(KEY_FILTER, null)
            ?.let { name -> LibraryFilter.entries.firstOrNull { it.name == name } } ?: LibraryFilter.All,
    )

    private companion object {
        const val KEY_LAYOUT = "layout"
        const val KEY_FILTER = "filter"
    }
}
