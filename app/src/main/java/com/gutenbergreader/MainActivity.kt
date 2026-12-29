package com.gutenbergreader

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.gutenbergreader.ui.AppRoot
import com.gutenbergreader.ui.StartupSplash
import com.gutenbergreader.ui.theme.GutenbergReaderTheme

class MainActivity : ComponentActivity() {

    /** An EPUB handed to us by another app, waiting to be imported. */
    private var incomingUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // The launch screen (brown + book icon) shows until the first frame. That frame is
        // StartupSplash, which looks identical, so remove the launch screen at once rather
        // than fading it.
        installSplashScreen().setOnExitAnimationListener { it.remove() }
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val openingFile = intent.viewUri() != null
        if (savedInstanceState == null) incomingUri = intent.viewUri()

        setContent {
            GutenbergReaderTheme {
                // Shown once per launch: not after rotation, and not when another app asked us
                // to open a file (the book should appear straight away).
                var showSplash by rememberSaveable { mutableStateOf(savedInstanceState == null && !openingFile) }
                Box(Modifier.fillMaxSize()) {
                    // The library loads underneath while the message is on screen.
                    AppRoot(incomingUri = incomingUri, onIncomingUriHandled = { incomingUri = null })
                    AnimatedVisibility(
                        visible = showSplash,
                        enter = EnterTransition.None,
                        exit = fadeOut(tween(durationMillis = 450)),
                    ) {
                        StartupSplash(onFinished = { showSplash = false })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.viewUri()?.let { incomingUri = it }
    }

    private fun Intent?.viewUri(): Uri? = this?.takeIf { it.action == Intent.ACTION_VIEW }?.data
}
