package com.gutenbergreader.ui.library

import com.gutenbergreader.ui.readableWidth
import com.gutenbergreader.ui.readableSidePadding
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalLibrary
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gutenbergreader.data.Book
import com.gutenbergreader.data.LibraryFilter
import com.gutenbergreader.data.LibraryLayout
import com.gutenbergreader.ui.BookCover
import com.gutenbergreader.ui.appViewModel
import java.io.File

/** Some file providers label EPUBs as generic binary files, so accept those too. */
private val EPUB_MIME_TYPES = arrayOf("application/epub+zip", "application/octet-stream")

/** Filled-heart colour, the same in both layouts and both app themes. */
private val FavoriteRed = Color(0xFFE5484D)

/** Callbacks shared by the grid tile and the list row. */
private class BookActions(
    val open: (Book) -> Unit,
    val showDetails: (Book) -> Unit,
    val toggleFavorite: (Book) -> Unit,
    val remove: (Book) -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    snackbarHostState: SnackbarHostState,
    onOpenBook: (String) -> Unit,
    onShowDetails: (String) -> Unit,
    onBrowseGutenberg: () -> Unit,
) {
    val viewModel = appViewModel { container, _ ->
        LibraryViewModel(container.library, container.libraryPreferences)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val importing by viewModel.importing.collectAsStateWithLifecycle()
    val resolver = LocalContext.current.contentResolver
    var pendingDelete by remember { mutableStateOf<Book?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.import(resolver, uri)
    }
    val pickFile = { picker.launch(EPUB_MIME_TYPES) }
    val currentOnOpenBook by rememberUpdatedState(onOpenBook)
    val currentOnShowDetails by rememberUpdatedState(onShowDetails)
    val actions = remember(viewModel) {
        BookActions(
            open = { currentOnOpenBook(it.id) },
            showDetails = { currentOnShowDetails(it.id) },
            toggleFavorite = viewModel::toggleFavorite,
            remove = { pendingDelete = it },
        )
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is LibraryEvent.OpenBook -> onOpenBook(event.bookId)
                is LibraryEvent.Message -> snackbarHostState.showSnackbar(event.text)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Library") },
                actions = {
                    if (state.totalCount > 0) {
                        val showingGrid = state.layout == LibraryLayout.Grid
                        IconButton(
                            onClick = { viewModel.setLayout(if (showingGrid) LibraryLayout.List else LibraryLayout.Grid) },
                        ) {
                            Icon(
                                if (showingGrid) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView,
                                contentDescription = if (showingGrid) "Show as list" else "Show as covers",
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (state.totalCount > 0) {
                ExtendedFloatingActionButton(
                    onClick = pickFile,
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("Import EPUB") },
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (state.totalCount == 0) {
                EmptyLibrary(onImport = pickFile, onBrowseGutenberg = onBrowseGutenberg)
            } else {
                Column(Modifier.fillMaxSize()) {
                    FilterRow(
                        state,
                        onFilter = viewModel::setFilter,
                        // In the list layout, line the chips up with the centred list.
                        modifier = if (state.layout == LibraryLayout.List) Modifier.readableWidth() else Modifier,
                    )
                    when {
                        state.books.isEmpty() -> NoFavorites(onShowAll = { viewModel.setFilter(LibraryFilter.All) })
                        state.layout == LibraryLayout.Grid -> BookGrid(state.books, viewModel::coverFile, actions)
                        else -> BookList(state.books, viewModel::coverFile, actions)
                    }
                }
            }
            if (importing) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
        }
    }

    pendingDelete?.let { book ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Remove book?") },
            text = { Text("“${book.title}” and your reading position will be removed from this device.") },
            confirmButton = {
                TextButton(onClick = { viewModel.delete(book); pendingDelete = null }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun FilterRow(state: LibraryUiState, onFilter: (LibraryFilter) -> Unit, modifier: Modifier = Modifier) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.padding(horizontal = 16.dp),
    ) {
        FilterChip(
            selected = state.filter == LibraryFilter.All,
            onClick = { onFilter(LibraryFilter.All) },
            label = { Text("All · ${state.totalCount}") },
        )
        FilterChip(
            selected = state.filter == LibraryFilter.Favorites,
            onClick = { onFilter(LibraryFilter.Favorites) },
            leadingIcon = {
                Icon(
                    Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = FavoriteRed,
                    modifier = Modifier.size(18.dp),
                )
            },
            label = { Text("Favourites · ${state.favoriteCount}") },
        )
    }
}

// --- Cover grid ----------------------------------------------------------------------

@Composable
private fun BookGrid(books: List<Book>, coverFile: (Book) -> File?, actions: BookActions) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 132.dp),
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(books, key = { it.id }) { book ->
            BookTile(book, coverFile(book), actions, Modifier.animateItem())
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookTile(book: Book, cover: File?, actions: BookActions, modifier: Modifier = Modifier) {
    var menuOpen by remember { mutableStateOf(false) }
    Column(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(onClick = { actions.open(book) }, onLongClick = { menuOpen = true }),
    ) {
        Box {
            BookCover(
                title = book.title,
                author = book.author,
                image = cover,
                modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f),
            )
            if (book.progress > 0f) {
                LinearProgressIndicator(
                    progress = { book.progress },
                    modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(6.dp),
                    drawStopIndicator = {},
                )
            }
            FavoriteButton(
                book = book,
                onToggle = { actions.toggleFavorite(book) },
                onCover = true,
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(top = 8.dp)) {
                Text(
                    book.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(book.author, progressLabel(book)).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BookMenu(book, actions, expanded = menuOpen, onExpandedChange = { menuOpen = it }, buttonSize = 36)
        }
    }
}

// --- Compact list --------------------------------------------------------------------

@Composable
private fun BookList(books: List<Book>, coverFile: (Book) -> File?, actions: BookActions) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // On tablets the list is a centred column; the margins still scroll it.
        val side = readableSidePadding(maxWidth)
        LazyColumn(
            contentPadding = PaddingValues(start = side, top = 4.dp, end = side, bottom = 96.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(books, key = { it.id }) { book ->
                BookRow(book, coverFile(book), actions, Modifier.animateItem())
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookRow(book: Book, cover: File?, actions: BookActions, modifier: Modifier = Modifier) {
    var menuOpen by remember { mutableStateOf(false) }
    ListItem(
        modifier = modifier.combinedClickable(onClick = { actions.open(book) }, onLongClick = { menuOpen = true }),
        leadingContent = {
            BookCover(
                title = book.title,
                author = null,
                image = cover,
                modifier = Modifier.width(36.dp).height(54.dp),
            )
        },
        headlineContent = { Text(book.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Text(
                listOfNotNull(book.author, progressLabel(book)).joinToString(" · "),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FavoriteButton(book = book, onToggle = { actions.toggleFavorite(book) }, onCover = false)
                BookMenu(book, actions, expanded = menuOpen, onExpandedChange = { menuOpen = it }, buttonSize = 40)
            }
        },
    )
}

// --- Shared pieces -------------------------------------------------------------------

/** Heart toggle. On a cover it sits on a dark circle so it reads on any artwork. */
@Composable
private fun FavoriteButton(book: Book, onToggle: () -> Unit, onCover: Boolean, modifier: Modifier = Modifier) {
    IconToggleButton(
        checked = book.favorite,
        onCheckedChange = { onToggle() },
        modifier = modifier.size(40.dp),
    ) {
        val icon = if (book.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder
        val description = if (book.favorite) "Remove ${book.title} from favourites" else "Add ${book.title} to favourites"
        if (onCover) {
            Box(
                Modifier.size(30.dp).background(Color.Black.copy(alpha = 0.4f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = description,
                    tint = if (book.favorite) FavoriteRed else Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        } else {
            Icon(
                icon,
                contentDescription = description,
                tint = if (book.favorite) FavoriteRed else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BookMenu(
    book: Book,
    actions: BookActions,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    buttonSize: Int,
) {
    Box {
        IconButton(onClick = { onExpandedChange(true) }, modifier = Modifier.size(buttonSize.dp)) {
            Icon(Icons.Filled.MoreVert, contentDescription = "More options for ${book.title}")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
            if (book.gutenbergId != null) {
                DropdownMenuItem(
                    text = { Text("About this book") },
                    leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                    onClick = { onExpandedChange(false); actions.showDetails(book) },
                )
            }
            DropdownMenuItem(
                text = { Text(if (book.favorite) "Remove from favourites" else "Add to favourites") },
                leadingIcon = {
                    Icon(if (book.favorite) Icons.Filled.FavoriteBorder else Icons.Filled.Favorite, contentDescription = null)
                },
                onClick = { onExpandedChange(false); actions.toggleFavorite(book) },
            )
            DropdownMenuItem(
                text = { Text("Remove from library") },
                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                onClick = { onExpandedChange(false); actions.remove(book) },
            )
        }
    }
}

private fun progressLabel(book: Book): String? = when {
    book.lastOpenedAt == null -> "New"
    book.progress >= 0.995f -> "Finished"
    else -> "${(book.progress * 100).toInt()}%"
}

@Composable
private fun NoFavorites(onShowAll: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Filled.FavoriteBorder,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text("No favourites yet", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            "Tap the heart on a book to keep it here.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = onShowAll) { Text("Show all books") }
    }
}

@Composable
private fun EmptyLibrary(onImport: () -> Unit, onBrowseGutenberg: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Filled.LocalLibrary,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(72.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text("Your library is empty", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "Open an EPUB from this device, or pick one of more than 75,000 free books from Project Gutenberg.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 360.dp),
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onBrowseGutenberg) {
            Icon(Icons.Filled.TravelExplore, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text("Browse Project Gutenberg")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onImport) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text("Import an EPUB file")
        }
    }
}
