package com.gutenbergreader.ui.reader

import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.automirrored.filled.MenuBook
import com.gutenbergreader.data.ReaderLayout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gutenbergreader.data.ReaderFont
import com.gutenbergreader.data.ReaderSettings
import com.gutenbergreader.data.ReaderTheme
import com.gutenbergreader.epub.TocEntry
import com.gutenbergreader.reader.ReaderPalette
import com.gutenbergreader.reader.palette
import com.gutenbergreader.reader.readingScale
import com.gutenbergreader.ui.appViewModel
import com.gutenbergreader.ui.SystemBarsAppearance

private enum class ReaderSheet { None, Contents, Appearance }

/** Taps in the outer 30% of the screen turn pages; the middle toggles the controls. */
private const val PAGE_ZONE = 0.3f

/** Shortest screen side (and window width) needed for two pages side by side: tablet class. */
private const val TWO_PAGES_MIN_DP = 600

@Composable
fun ReaderScreen(onBack: () -> Unit) {
    val viewModel = appViewModel { container, handle ->
        ReaderViewModel(
            bookId = checkNotNull(handle.get<String>("bookId")),
            library = container.library,
            preferences = container.readerPreferences,
            readerScript = { container.readerScript },
            appScope = container.appScope,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val palette = settings.theme.palette
    val controller = remember { ReaderWebController() }
    var controlsVisible by rememberSaveable { mutableStateOf(true) }
    var sheet by rememberSaveable { mutableStateOf(ReaderSheet.None) }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.flush() }
    SystemBarsAppearance(darkBackground = palette.isDark)

    // Two pages side by side need a tablet-sized screen (shortest side ≥ 600dp, portrait or
    // landscape) and a window at least that wide; otherwise show one page.
    val smallestScreenWidthDp = LocalConfiguration.current.smallestScreenWidthDp
    val windowWidth = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    val twoPagesFit = smallestScreenWidthDp >= TWO_PAGES_MIN_DP && windowWidth >= TWO_PAGES_MIN_DP.dp
    val layout = if (settings.layout == ReaderLayout.TwoPages && !twoPagesFit) ReaderLayout.SinglePage else settings.layout
    // Tablets: larger text, so that comfortable lines span the window instead of a narrow column.
    val scale = readingScale(windowWidth.value, layout, isTablet = smallestScreenWidthDp >= TWO_PAGES_MIN_DP)

    /** Next/previous page (or screen), moving to the next/previous chapter at either end. */
    val turnPage: (Int) -> Unit = { direction ->
        controller.page(direction) { moved ->
            if (!moved) {
                if (direction > 0) viewModel.nextChapter() else viewModel.previousChapter(atEnd = true)
            }
        }
    }
    val onTap: (Float) -> Unit = { x ->
        when {
            controlsVisible -> controlsVisible = false
            x < PAGE_ZONE -> turnPage(-1)
            x > 1f - PAGE_ZONE -> turnPage(1)
            else -> controlsVisible = true
        }
    }

    Box(Modifier.fillMaxSize().background(Color(palette.backgroundArgb))) {
        val server = viewModel.server
        when {
            state.error != null -> ReaderError(state.error.orEmpty(), palette, onBack)
            state.loading || server == null -> CircularProgressIndicator(
                color = Color(palette.textArgb),
                modifier = Modifier.align(Alignment.Center),
            )
            else -> EpubWebView(
                server = server,
                request = state.request,
                settings = settings,
                layout = layout,
                scale = scale,
                controller = controller,
                onTap = onTap,
                onScroll = viewModel::onScrolled,
                onSwipe = { direction ->
                    // reader.js slides pages within the chapter itself; it reports 0 when a
                    // slide starts and ±1 when the finger swipes past the chapter's edge.
                    controlsVisible = false
                    if (direction != 0) turnPage(direction)
                },
                onLink = viewModel::onLinkClicked,
                modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        AnimatedVisibility(
            visible = controlsVisible && state.error == null,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            ReaderTopBar(
                state = state,
                palette = palette,
                onBack = onBack,
                onContents = { sheet = ReaderSheet.Contents },
                onAppearance = { sheet = ReaderSheet.Appearance },
                // Tablets: one tap between one page and two pages side by side.
                pagesToggle = if (twoPagesFit) {
                    {
                        val next = if (layout == ReaderLayout.TwoPages) ReaderLayout.SinglePage else ReaderLayout.TwoPages
                        viewModel.updateSettings { it.copy(layout = next) }
                    }
                } else {
                    null
                },
                showingTwoPages = layout == ReaderLayout.TwoPages,
            )
        }

        AnimatedVisibility(
            visible = controlsVisible && !state.loading && state.error == null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            ReaderBottomBar(
                state = state,
                palette = palette,
                onPrevious = { viewModel.previousChapter() },
                onNext = viewModel::nextChapter,
            )
        }

        AnimatedVisibility(
            visible = !controlsVisible && state.atChapterEnd && state.hasNext,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(bottom = 16.dp),
        ) {
            FilledTonalButton(onClick = viewModel::nextChapter) {
                Text("Next chapter")
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
            }
        }
    }

    when (sheet) {
        ReaderSheet.None -> Unit
        ReaderSheet.Contents -> ContentsSheet(
            toc = state.toc,
            currentPath = state.chapterPath,
            onSelect = { entry ->
                sheet = ReaderSheet.None
                controlsVisible = false
                viewModel.openTocEntry(entry)
            },
            onDismiss = { sheet = ReaderSheet.None },
        )
        ReaderSheet.Appearance -> AppearanceSheet(
            settings = settings,
            layout = layout,
            twoPagesFit = twoPagesFit,
            onChange = viewModel::updateSettings,
            onDismiss = { sheet = ReaderSheet.None },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderTopBar(
    state: ReaderUiState,
    palette: ReaderPalette,
    onBack: () -> Unit,
    onContents: () -> Unit,
    onAppearance: () -> Unit,
    pagesToggle: (() -> Unit)?,
    showingTwoPages: Boolean,
) {
    val content = Color(palette.textArgb)
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color(palette.chromeArgb),
            titleContentColor = content,
            navigationIconContentColor = content,
            actionIconContentColor = content,
        ),
        navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to library") }
        },
        title = {
            Column {
                Text(state.bookTitle, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                state.chapterTitle?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = content.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        actions = {
            if (pagesToggle != null) {
                IconButton(onClick = pagesToggle) {
                    if (showingTwoPages) {
                        Icon(Icons.Filled.Description, contentDescription = "Show one page")
                    } else {
                        Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = "Show two pages side by side")
                    }
                }
            }
            IconButton(onClick = onContents, enabled = state.toc.isNotEmpty()) {
                Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Table of contents")
            }
            IconButton(onClick = onAppearance) {
                Icon(Icons.Filled.TextFields, contentDescription = "Text and theme")
            }
        },
    )
}

@Composable
private fun ReaderBottomBar(
    state: ReaderUiState,
    palette: ReaderPalette,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    val content = Color(palette.textArgb)
    Surface(color = Color(palette.chromeArgb), contentColor = content) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPrevious, enabled = state.hasPrevious) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous chapter")
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                LinearProgressIndicator(
                    progress = { state.bookProgress },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = content.copy(alpha = 0.15f),
                    drawStopIndicator = {},
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                val page = state.page
                val pageCount = state.pageCount
                Text(
                    "${(state.bookProgress * 100).toInt()}% of book · section ${state.chapterIndex + 1} of ${state.chapterCount}" +
                        if (page != null && pageCount != null) " · page $page of $pageCount" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = content.copy(alpha = 0.8f),
                )
            }
            IconButton(onClick = onNext, enabled = state.hasNext) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next chapter")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContentsSheet(
    toc: List<TocEntry>,
    currentPath: String?,
    onSelect: (TocEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    val currentIndex = toc.indexOfFirst { it.path != null && it.path == currentPath }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (currentIndex - 2).coerceAtLeast(0))
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Text(
            "Contents",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
        )
        HorizontalDivider()
        LazyColumn(state = listState) {
            itemsIndexed(toc) { index, entry ->
                val selected = index == currentIndex
                ListItem(
                    headlineContent = {
                        Text(
                            entry.title,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (selected) FontWeight.SemiBold else null,
                        )
                    },
                    colors = ListItemDefaults.colors(
                        containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                    ),
                    modifier = Modifier
                        .clickable(enabled = entry.path != null) { onSelect(entry) }
                        .padding(start = (entry.depth * 16).dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppearanceSheet(
    settings: ReaderSettings,
    layout: ReaderLayout,
    twoPagesFit: Boolean,
    onChange: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 32.dp)) {
            Text("Page layout", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReaderLayout.entries
                    .filter { it != ReaderLayout.TwoPages || twoPagesFit }
                    .forEach { option ->
                        FilterChip(
                            selected = option == layout,
                            onClick = { onChange { it.copy(layout = option) } },
                            label = { Text(option.label) },
                        )
                    }
            }
            if (!twoPagesFit) {
                Text(
                    "Two pages side by side are available on tablets.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(20.dp))
            Text("Text size", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(
                    onClick = { onChange { it.copy(textZoom = it.textZoom - ReaderSettings.TEXT_ZOOM_STEP) } },
                    enabled = settings.textZoom > ReaderSettings.MIN_TEXT_ZOOM,
                ) { Icon(Icons.Filled.Remove, contentDescription = "Smaller text") }
                Text(
                    "${settings.textZoom}%",
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(72.dp),
                )
                FilledTonalIconButton(
                    onClick = { onChange { it.copy(textZoom = it.textZoom + ReaderSettings.TEXT_ZOOM_STEP) } },
                    enabled = settings.textZoom < ReaderSettings.MAX_TEXT_ZOOM,
                ) { Icon(Icons.Filled.Add, contentDescription = "Larger text") }
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = { onChange { it.copy(textZoom = ReaderSettings.DEFAULT_TEXT_ZOOM) } },
                    enabled = settings.textZoom != ReaderSettings.DEFAULT_TEXT_ZOOM,
                ) { Text("Reset") }
            }

            Spacer(Modifier.height(20.dp))
            Text("Theme", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                ReaderTheme.entries.forEach { theme ->
                    ThemeSwatch(theme, selected = theme == settings.theme) { onChange { it.copy(theme = theme) } }
                }
            }

            Spacer(Modifier.height(20.dp))
            Text("Font", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReaderFont.entries.forEach { font ->
                    FilterChip(
                        selected = font == settings.font,
                        onClick = { onChange { it.copy(font = font) } },
                        label = { Text(font.label) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeSwatch(theme: ReaderTheme, selected: Boolean, onClick: () -> Unit) {
    val palette = theme.palette
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(4.dp),
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(Color(palette.backgroundArgb))
                .border(
                    if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary)
                    else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text("Aa", color = Color(palette.textArgb), fontFamily = FontFamily.Serif, fontSize = 18.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            theme.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else null,
        )
    }
}

@Composable
private fun ReaderError(message: String, palette: ReaderPalette, onBack: () -> Unit) {
    CompositionLocalProvider(LocalContentColor provides Color(palette.textArgb)) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Filled.ErrorOutline, contentDescription = null, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(12.dp))
            Text(message, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onBack) { Text("Back to library") }
        }
    }
}
