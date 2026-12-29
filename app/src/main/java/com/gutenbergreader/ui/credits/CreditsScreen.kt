package com.gutenbergreader.ui.credits

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gutenbergreader.BuildConfig
import com.gutenbergreader.R
import com.gutenbergreader.ui.readableWidth

/** What the Credits tab says about the app. The iOS app shows the same. */
object AppInfo {
    const val NAME = "Gutenberg Reader"
    const val MOTTO = "An Ebook Reader made by Readers for Readers."
    const val AUTHOR = "Oscar Fernandez"
    const val COPYRIGHT = "Copyright © 2026 Oscar Fernandez"

    /**
     * The app's web page. Placeholder: empty until the site exists; then put its address here,
     * e.g. "https://…", and Credits shows it as a link instead of "Coming soon".
     */
    const val WEBSITE_URL = ""

    const val LICENSE_URL = "https://www.gnu.org/licenses/gpl-3.0.html"
    const val GUTENBERG_URL = "https://www.gutenberg.org/"

    const val FREE_SOFTWARE =
        "Gutenberg Reader is Free and Open Source Software: you can redistribute it and/or modify it " +
            "under the terms of the GNU General Public License, version 3 (GPLv3), as published by " +
            "the Free Software Foundation."
    const val NO_WARRANTY =
        "This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY, " +
            "expressed or implied, including the implied warranties of MERCHANTABILITY and FITNESS FOR " +
            "A PARTICULAR PURPOSE. See the GNU General Public License for more details."
    const val BOOKS =
        "The books come from Project Gutenberg, a library of more than 75,000 free eBooks."
    const val BUILT_WITH =
        "Built with open-source software: AndroidX and Jetpack Compose, Kotlin and kotlinx, Coil " +
            "(Apache License 2.0), and jsoup (MIT License)."
}

/** Leather brown of the launcher icon background. */
private val IconBackground = Color(0xFF7C4F25)

/** The Credits tab: motto, author, website, licence and warranty. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreditsScreen(versionName: String = BuildConfig.VERSION_NAME) {
    val uriHandler = LocalUriHandler.current
    Scaffold(topBar = { TopAppBar(title = { Text("Credits") }) }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .readableWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(96.dp).clip(RoundedCornerShape(24.dp)).background(IconBackground),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, Modifier.fillMaxSize())
                }
                Spacer(Modifier.height(12.dp))
                Text(AppInfo.NAME, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                Text("Version $versionName", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                Text(
                    AppInfo.MOTTO,
                    style = MaterialTheme.typography.titleLarge,
                    fontStyle = FontStyle.Italic,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Section("Author") { Text("Created by ${AppInfo.AUTHOR}.") }

            Section("Website") {
                if (AppInfo.WEBSITE_URL.isEmpty()) {
                    Text("Coming soon.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LinkButton(AppInfo.WEBSITE_URL) { uriHandler.openUri(AppInfo.WEBSITE_URL) }
                }
            }

            Section("Free and Open Source Software") {
                Text(AppInfo.FREE_SOFTWARE)
                LinkButton("Read the GNU GPLv3") { uriHandler.openUri(AppInfo.LICENSE_URL) }
            }

            Section("No warranty") { Text(AppInfo.NO_WARRANTY) }

            Section("Thanks") {
                Text(AppInfo.BOOKS)
                LinkButton("gutenberg.org") { uriHandler.openUri(AppInfo.GUTENBERG_URL) }
                Text(AppInfo.BUILT_WITH)
            }

            Text(
                AppInfo.COPYRIGHT,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalDivider()
        Spacer(Modifier.height(6.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )
        content()
    }
}

@Composable
private fun LinkButton(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 0.dp)) {
        Text(label)
        Spacer(Modifier.width(6.dp))
        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
    }
}
