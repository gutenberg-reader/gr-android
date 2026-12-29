package com.gutenbergreader.ui.details

import com.gutenbergreader.ui.readableSidePadding
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gutenbergreader.data.Book
import com.gutenbergreader.gutenberg.DetailField
import com.gutenbergreader.gutenberg.DetailValue
import com.gutenbergreader.gutenberg.GutenbergDetails
import com.gutenbergreader.ui.BookCover
import com.gutenbergreader.ui.appViewModel
import java.text.DateFormat
import java.util.Date

private val FavoriteRed = Color(0xFFE5484D)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookDetailsScreen(onBack: () -> Unit, onRead: (String) -> Unit) {
    val viewModel = appViewModel { container, handle ->
        BookDetailsViewModel(checkNotNull(handle.get<String>("bookId")), container.library, container.gutenberg)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val book = state.book

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("About this book") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    if (book != null) {
                        IconToggleButton(checked = book.favorite, onCheckedChange = { viewModel.toggleFavorite() }) {
                            Icon(
                                if (book.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = if (book.favorite) "Remove from favourites" else "Add to favourites",
                                tint = if (book.favorite) FavoriteRed else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = viewModel::refresh, enabled = !state.loading) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh from gutenberg.org")
                        }
                        book.gutenbergId?.let { id ->
                            IconButton(onClick = { uriHandler.openUri("https://www.gutenberg.org/ebooks/$id") }) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open on gutenberg.org")
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        when {
            state.bookMissing -> Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
                Text("This book isn't in your library, or wasn't downloaded from Project Gutenberg.")
            }
            book == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            else -> DetailsContent(state, book, padding, onRead = { onRead(book.id) }, onRetry = viewModel::refresh)
        }
    }
}

@Composable
private fun DetailsContent(
    state: BookDetailsUiState,
    book: Book,
    padding: PaddingValues,
    onRead: () -> Unit,
    onRetry: () -> Unit,
) {
    val details = state.details
    BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
        // On tablets the details form a centred, readable column.
        val side = readableSidePadding(maxWidth)
        LazyColumn(contentPadding = PaddingValues(start = side, end = side, bottom = 32.dp), modifier = Modifier.fillMaxSize()) {
            item(key = "header") { Header(book, state, details, onRead) }

            if (details == null) {
                item(key = "status") {
                    when {
                        state.loading -> Row(
                            Modifier.fillMaxWidth().padding(24.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                            Spacer(Modifier.width(12.dp))
                            Text("Loading details from gutenberg.org…")
                        }
                        state.error != null -> Column(
                            Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(Icons.Filled.CloudOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(8.dp))
                            Text("Couldn't load the details: ${state.error}", style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = onRetry) { Text("Try again") }
                        }
                    }
                }
            } else {
                state.error?.let { error ->
                    item(key = "refresh-error") {
                        Text(
                            "Couldn't refresh: $error Showing the saved copy.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                        )
                    }
                }
                details.summary?.let { summary ->
                    item(key = "summary") {
                        Section("Summary") {
                            SelectionContainer { Text(summary, style = MaterialTheme.typography.bodyLarge) }
                        }
                    }
                }
                item(key = "details-title") {
                    Section("Details from gutenberg.org") {}
                }
                items(details.fields, key = { it.label }) { field -> FieldRow(field) }
                item(key = "footer") {
                    Text(
                        "Source: gutenberg.org/ebooks/${details.gutenbergId} · saved " +
                            DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(details.fetchedAt)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                    )
                }
            }
        }
        if (state.loading && details != null) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
    }
}

/** Cover, title and the key facts: author, translator, publication and release dates. */
@Composable
private fun Header(book: Book, state: BookDetailsUiState, details: GutenbergDetails?, onRead: () -> Unit) {
    Row(Modifier.padding(16.dp)) {
        BookCover(
            title = book.title,
            author = book.author,
            image = state.cover,
            modifier = Modifier.width(112.dp).height(168.dp),
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(book.title, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(4.dp))
            val authors = details?.values("Author")?.map { it.text }.orEmpty()
            Text(
                authors.ifEmpty { listOfNotNull(book.author) }.joinToString("; "),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            details?.let { d ->
                KeyFact("Translated by", d.values("Translator"))
                KeyFact("Illustrated by", d.values("Illustrator"))
                KeyFact("Edited by", d.values("Editor"))
                KeyFact("First published", d.values("Original Publication"))
                KeyFact("Released", d.values("Release Date"))
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick = onRead) {
                Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    when {
                        book.lastOpenedAt == null -> "Read"
                        else -> "Continue · ${(book.progress * 100).toInt()}%"
                    },
                )
            }
        }
    }
    HorizontalDivider()
}

@Composable
private fun KeyFact(label: String, values: List<DetailValue>) {
    if (values.isEmpty()) return
    Spacer(Modifier.height(6.dp))
    Text("$label ${values.joinToString("; ") { it.text }}", style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

/** One table row from the website: its label, then each value (links stay tappable). */
@Composable
private fun FieldRow(field: DetailField) {
    val linkStyle = TextLinkStyles(
        SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline),
    )
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            field.label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SelectionContainer {
            Column {
                field.values.forEach { value ->
                    Text(
                        buildAnnotatedString {
                            val url = value.url
                            if (url == null) {
                                append(value.text)
                            } else {
                                withLink(LinkAnnotation.Url(url, linkStyle)) { append(value.text) }
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}
