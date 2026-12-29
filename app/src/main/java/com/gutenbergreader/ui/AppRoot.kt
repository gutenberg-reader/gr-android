package com.gutenbergreader.ui

import android.net.Uri
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalLibrary
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.gutenbergreader.appContainer
import com.gutenbergreader.ui.credits.CreditsScreen
import com.gutenbergreader.ui.details.BookDetailsScreen
import com.gutenbergreader.ui.library.LibraryScreen
import com.gutenbergreader.ui.library.importErrorMessage
import com.gutenbergreader.ui.library.importFromUri
import com.gutenbergreader.ui.reader.ReaderScreen
import com.gutenbergreader.ui.search.SearchScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

object Routes {
    const val LIBRARY = "library"
    const val GUTENBERG = "gutenberg"
    const val CREDITS = "credits"
    const val READER = "reader/{bookId}"
    const val DETAILS = "details/{bookId}"

    fun reader(bookId: String) = "reader/$bookId"
    fun details(bookId: String) = "details/$bookId"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.LIBRARY, "Library", Icons.Filled.LocalLibrary),
    Tab(Routes.GUTENBERG, "Gutenberg", Icons.Filled.TravelExplore),
    Tab(Routes.CREDITS, "Credits", Icons.Filled.Info),
)

/**
 * @param incomingUri an EPUB another app asked us to open ("Open with…"); it is imported
 * into the library and opened, then [onIncomingUriHandled] is called.
 */
@Composable
fun AppRoot(incomingUri: Uri?, onIncomingUriHandled: () -> Unit) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    LaunchedEffect(incomingUri) {
        val uri = incomingUri ?: return@LaunchedEffect
        onIncomingUriHandled()
        // Not tied to this effect: clearing the URI above restarts it.
        scope.launch {
            try {
                val book = importFromUri(context.appContainer.library, context.contentResolver, uri)
                navController.navigate(Routes.reader(book.id)) { launchSingleTop = true }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                snackbarHostState.showSnackbar(importErrorMessage(e))
            }
        }
    }

    val showTabs = tabs.any { it.route == currentRoute }

    // Phones (compact width) get a bottom navigation bar; tablets, foldables and landscape
    // phones (600dp and wider) get a navigation rail at the side instead, as Material advises.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val useRail = maxWidth >= WIDE_LAYOUT_MIN_WIDTH
        Row(Modifier.fillMaxSize()) {
            if (showTabs && useRail) {
                NavigationRail(
                    windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start),
                ) {
                    Spacer(Modifier.height(8.dp))
                    tabs.forEach { tab ->
                        NavigationRailItem(
                            selected = currentRoute == tab.route,
                            onClick = { navController.switchTab(tab.route) },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
            AppScaffold(
                showBottomBar = showTabs && !useRail,
                // The rail already handles the start-side insets (cutouts, side navigation bars).
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (showTabs && useRail) {
                            Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))
                        } else {
                            Modifier
                        },
                    ),
                currentRoute = currentRoute,
                navController = navController,
                snackbarHostState = snackbarHostState,
            )
        }
    }
}

@Composable
private fun AppScaffold(
    showBottomBar: Boolean,
    currentRoute: String?,
    navController: NavHostController,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = { navController.switchTab(tab.route) },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.LIBRARY,
            enterTransition = { fadeIn() },
            exitTransition = { fadeOut() },
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable(Routes.LIBRARY) {
                LibraryScreen(
                    snackbarHostState = snackbarHostState,
                    onOpenBook = { navController.navigate(Routes.reader(it)) { launchSingleTop = true } },
                    onShowDetails = { navController.navigate(Routes.details(it)) { launchSingleTop = true } },
                    onBrowseGutenberg = { navController.switchTab(Routes.GUTENBERG) },
                )
            }
            composable(Routes.GUTENBERG) {
                SearchScreen(
                    snackbarHostState = snackbarHostState,
                    onOpenBook = { navController.navigate(Routes.reader(it)) { launchSingleTop = true } },
                )
            }
            composable(Routes.CREDITS) { CreditsScreen() }
            composable(
                Routes.READER,
                arguments = listOf(navArgument("bookId") { type = NavType.StringType }),
            ) {
                ReaderScreen(onBack = { navController.popBackStack() })
            }
            composable(
                Routes.DETAILS,
                arguments = listOf(navArgument("bookId") { type = NavType.StringType }),
            ) {
                BookDetailsScreen(
                    onBack = { navController.popBackStack() },
                    onRead = { navController.navigate(Routes.reader(it)) { launchSingleTop = true } },
                )
            }
        }
    }
}

private fun NavHostController.switchTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
