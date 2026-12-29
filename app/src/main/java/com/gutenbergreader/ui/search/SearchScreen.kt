package com.gutenbergreader.ui.search

import com.gutenbergreader.ui.readableWidth
import com.gutenbergreader.ui.readableSidePadding
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gutenbergreader.data.DownloadProgress
import com.gutenbergreader.gutenberg.GutenbergBook
import com.gutenbergreader.ui.BookCover
import com.gutenbergreader.ui.appViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(snackbarHostState: SnackbarHostState, onOpenBook: (String) -> Unit) {
    val viewModel = appViewModel { container, _ ->
        SearchViewModel(container.gutenberg, container.downloads, container.library)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val downloads by viewModel.activeDownloads.collectAsStateWithLifecycle()
    val downloaded by viewModel.downloadedIds.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is SearchEvent.OpenBook -> onOpenBook(event.bookId)
                is SearchEvent.Message -> snackbarHostState.showSnackbar(event.text)
            }
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(title = { Text("Project Gutenberg") })
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::onQueryChange,
                    placeholder = { Text("Search titles, authors, subjects") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = viewModel::clearQuery) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        keyboard?.hide()
                        focusManager.clearFocus()
                        viewModel.submit()
                    }),
                    shape = MaterialTheme.shapes.extraLarge,
                    modifier = Modifier.readableWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.error != null && state.results.isEmpty() -> StatusMessage(
                    icon = Icons.Filled.CloudOff,
                    title = "Couldn't reach Project Gutenberg",
                    detail = state.error,
                    actionLabel = "Try again",
                    onAction = viewModel::retry,
                )
                state.results.isEmpty() -> StatusMessage(
                    icon = Icons.Filled.SearchOff,
                    title = "No books found",
                    detail = "Try a different title or author name.",
                )
                else -> ResultsList(
                    state = state,
                    downloads = downloads,
                    downloaded = downloaded,
                    onSelect = viewModel::onBookSelected,
                    onLoadMore = viewModel::loadMore,
                    onRetry = viewModel::retry,
                )
            }
        }
    }
}

@Composable
private fun ResultsList(
    state: SearchUiState,
    downloads: Map<Int, DownloadProgress>,
    downloaded: Set<Int>,
    onSelect: (GutenbergBook) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // On tablets the results form a centred column; the margins still scroll the list.
        val side = readableSidePadding(maxWidth)
        LazyColumn(contentPadding = PaddingValues(start = side, end = side, bottom = 16.dp), modifier = Modifier.fillMaxSize()) {
            item(key = "header") {
                Text(
                    if (state.activeQuery == null) "Most popular" else "Results for “${state.activeQuery}”",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                )
            }
            items(state.results, key = { it.id }) { book ->
                ResultRow(
                    book = book,
                    progress = downloads[book.id],
                    isDownloaded = book.id in downloaded,
                    onClick = { onSelect(book) },
                )
            }
            if (state.nextPageUrl != null) {
                item(key = "footer") {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        if (state.error != null && !state.loadingMore) {
                            OutlinedButton(onClick = onRetry) { Text("Couldn't load more · Retry") }
                        } else {
                            CircularProgressIndicator(Modifier.size(28.dp))
                            // Reaching the end of the list loads the next page.
                            LaunchedEffect(state.nextPageUrl) { onLoadMore() }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultRow(book: GutenbergBook, progress: DownloadProgress?, isDownloaded: Boolean, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(enabled = progress == null, onClick = onClick),
        leadingContent = {
            BookCover(
                title = book.title,
                author = null,
                image = book.coverUrl,
                modifier = Modifier.width(52.dp).height(78.dp),
            )
        },
        headlineContent = { Text(book.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Text(
                when {
                    progress != null -> "Downloading…"
                    isDownloaded -> listOfNotNull(book.author, "In your library").joinToString(" · ")
                    else -> book.author ?: "Unknown author"
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                when {
                    progress != null -> {
                        val fraction = progress.fraction
                        if (fraction == null) {
                            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                        } else {
                            CircularProgressIndicator(progress = { fraction }, modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                        }
                    }
                    isDownloaded -> Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = "Downloaded",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    else -> Icon(Icons.Filled.Download, contentDescription = "Download")
                }
            }
        },
    )
}

@Composable
private fun StatusMessage(
    icon: ImageVector,
    title: String,
    detail: String?,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        if (detail != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        if (actionLabel != null) {
            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}
