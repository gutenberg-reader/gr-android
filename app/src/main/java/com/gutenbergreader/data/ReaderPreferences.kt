package com.gutenbergreader.data

import android.content.Context
import android.content.res.Configuration
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ReaderTheme(val label: String) { Light("Light"), Sepia("Sepia"), Dark("Dark") }

enum class ReaderFont(val label: String) { Original("Original"), Serif("Serif"), Sans("Sans serif") }

/**
 * How a chapter is laid out: one long scrolling column, or pages turned sideways.
 * [TwoPages] shows two pages side by side and is only offered on tablet-sized screens; on a
 * smaller window it falls back to [SinglePage].
 */
enum class ReaderLayout(val label: String) { Scroll("Scroll"), SinglePage("1 page"), TwoPages("2 pages") }

data class ReaderSettings(
    /** WebView text zoom in percent. */
    val textZoom: Int = DEFAULT_TEXT_ZOOM,
    val theme: ReaderTheme = ReaderTheme.Light,
    val font: ReaderFont = ReaderFont.Original,
    val layout: ReaderLayout = ReaderLayout.Scroll,
) {
    companion object {
        const val DEFAULT_TEXT_ZOOM = 100
        const val MIN_TEXT_ZOOM = 70
        const val MAX_TEXT_ZOOM = 220
        const val TEXT_ZOOM_STEP = 10
    }
}

/** Reader appearance, shared by all books. */
class ReaderPreferences(context: Context) {

    private val prefs = context.getSharedPreferences("reader_settings", Context.MODE_PRIVATE)
    private val systemIsDark =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<ReaderSettings> = _settings.asStateFlow()

    fun update(transform: (ReaderSettings) -> ReaderSettings) {
        val updated = transform(_settings.value).let {
            it.copy(textZoom = it.textZoom.coerceIn(ReaderSettings.MIN_TEXT_ZOOM, ReaderSettings.MAX_TEXT_ZOOM))
        }
        _settings.value = updated
        prefs.edit {
            putInt(KEY_TEXT_ZOOM, updated.textZoom)
            putString(KEY_THEME, updated.theme.name)
            putString(KEY_FONT, updated.font.name)
            putString(KEY_LAYOUT, updated.layout.name)
        }
    }

    private fun read(): ReaderSettings {
        val defaultTheme = if (systemIsDark) ReaderTheme.Dark else ReaderTheme.Light
        return ReaderSettings(
            textZoom = prefs.getInt(KEY_TEXT_ZOOM, ReaderSettings.DEFAULT_TEXT_ZOOM),
            theme = prefs.getString(KEY_THEME, null)?.let { name -> ReaderTheme.entries.firstOrNull { it.name == name } } ?: defaultTheme,
            font = prefs.getString(KEY_FONT, null)?.let { name -> ReaderFont.entries.firstOrNull { it.name == name } } ?: ReaderFont.Original,
            layout = prefs.getString(KEY_LAYOUT, null)?.let { name -> ReaderLayout.entries.firstOrNull { it.name == name } } ?: ReaderLayout.Scroll,
        )
    }

    private companion object {
        const val KEY_TEXT_ZOOM = "text_zoom"
        const val KEY_THEME = "theme"
        const val KEY_FONT = "font"
        const val KEY_LAYOUT = "layout"
    }
}
