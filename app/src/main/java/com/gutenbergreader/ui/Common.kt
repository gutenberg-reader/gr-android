package com.gutenbergreader.ui

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil.compose.AsyncImage
import com.gutenbergreader.AppContainer
import com.gutenbergreader.appContainer
import androidx.lifecycle.createSavedStateHandle
import androidx.compose.foundation.shape.RoundedCornerShape

/** A ViewModel scoped to the current navigation entry, built from the app container. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(crossinline create: (AppContainer, SavedStateHandle) -> VM): VM {
    val container = LocalContext.current.appContainer
    return viewModel(factory = viewModelFactory { initializer { create(container, createSavedStateHandle()) } })
}

fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

fun ContentResolver.displayName(uri: Uri): String? =
    runCatching {
        query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment

private val coverColors = listOf(
    Color(0xFF6D4C41), Color(0xFF455A64), Color(0xFF5D4037), Color(0xFF33691E),
    Color(0xFF4E342E), Color(0xFF283593), Color(0xFF7B1F1F), Color(0xFF00695C),
)

/**
 * A book cover: the real image when available, drawn over a generated title card that
 * shows while loading and stays when there is no image (or it fails to load).
 */
@Composable
fun BookCover(title: String, author: String?, image: Any?, modifier: Modifier = Modifier) {
    val base = coverColors[(title.hashCode() and Int.MAX_VALUE) % coverColors.size]
    Box(
        modifier
            // Decorative: the title is always shown next to the cover, so don't read it twice.
            .clearAndSetSemantics { }
            .clip(RoundedCornerShape(6.dp))
            .background(Brush.verticalGradient(listOf(base, base.copy(alpha = 0.85f)))),
    ) {
        Column(
            Modifier.fillMaxSize().padding(10.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                title,
                color = Color.White,
                fontFamily = FontFamily.Serif,
                fontSize = 14.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.Center,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis,
            )
            if (!author.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    author,
                    color = Color.White.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (image != null) {
            AsyncImage(
                model = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Makes status/navigation bar icons readable on a dark or light screen background while this
 * is composed, then restores what was there before.
 */
@Composable
fun SystemBarsAppearance(darkBackground: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    DisposableEffect(darkBackground) {
        val window = view.context.findActivity()?.window
        if (window == null) {
            onDispose { }
        } else {
            val insets = WindowCompat.getInsetsController(window, view)
            val previousStatus = insets.isAppearanceLightStatusBars
            val previousNavigation = insets.isAppearanceLightNavigationBars
            insets.isAppearanceLightStatusBars = !darkBackground
            insets.isAppearanceLightNavigationBars = !darkBackground
            onDispose {
                insets.isAppearanceLightStatusBars = previousStatus
                insets.isAppearanceLightNavigationBars = previousNavigation
            }
        }
    }
}

/** Windows at least this wide (tablets, foldables, landscape phones) use the wide layout. */
val WIDE_LAYOUT_MIN_WIDTH = 600.dp

/** Lists and text stop growing at this width and are centred, so lines stay readable on tablets. */
val READABLE_CONTENT_MAX_WIDTH = 840.dp

/** Side padding that centres a column of at most [READABLE_CONTENT_MAX_WIDTH] within [availableWidth]. */
fun readableSidePadding(availableWidth: Dp): Dp =
    ((availableWidth - READABLE_CONTENT_MAX_WIDTH) / 2).coerceAtLeast(0.dp)

/** Full width on phones; on wider screens at most [READABLE_CONTENT_MAX_WIDTH], centred. */
fun Modifier.readableWidth(): Modifier =
    fillMaxWidth()
        .wrapContentWidth(Alignment.CenterHorizontally)
        .widthIn(max = READABLE_CONTENT_MAX_WIDTH)
        .fillMaxWidth()
