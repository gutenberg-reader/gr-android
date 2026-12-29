package com.gutenbergreader.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gutenbergreader.R
import kotlinx.coroutines.delay

/** Same as @color/launcher_background, the launch theme's background. */
private val SplashBrown = Color(0xFF7C4F25)
private val SplashCream = Color(0xFFFFF6E9)

/** How long the message stays fully visible before the app appears. */
private const val MESSAGE_HOLD_MS = 2_200L

/**
 * The startup message. Its first frame matches the system launch screen (brown background,
 * book icon at 288dp in the centre), so the hand-over is invisible; the message then fades in
 * below the icon. Finishes on its own after a moment, or straight away on a tap.
 */
@Composable
fun StartupSplash(onFinished: () -> Unit) {
    val finish by rememberUpdatedState(onFinished)
    val messageAlpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        messageAlpha.animateTo(1f, tween(durationMillis = 700, delayMillis = 150))
        delay(MESSAGE_HOLD_MS)
        finish()
    }
    SystemBarsAppearance(darkBackground = true)

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(SplashBrown)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = stringResource(R.string.splash_skip_hint),
                onClick = { finish() },
            ),
    ) {
        val fade = Modifier.graphicsLayer { alpha = messageAlpha.value }
        if (maxHeight >= 560.dp) {
            // Portrait: icon exactly where the launch screen drew it, message underneath.
            Image(
                painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.size(288.dp).align(Alignment.Center),
            )
            Message(
                fade
                    .align(Alignment.TopCenter)
                    // The book's lower edge sits 64dp below the centre of the 288dp icon.
                    .padding(top = maxHeight / 2 + 88.dp)
                    .padding(horizontal = 32.dp),
            )
        } else {
            // Short landscape screens: icon and message side by side.
            Row(
                Modifier.align(Alignment.Center).padding(horizontal = 32.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Image(
                    painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    modifier = Modifier.size(200.dp),
                )
                Message(fade.widthIn(max = 420.dp))
            }
        }
        Text(
            stringResource(R.string.splash_skip_hint),
            color = SplashCream.copy(alpha = 0.6f),
            style = MaterialTheme.typography.labelMedium,
            modifier = fade.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp),
        )
    }
}

@Composable
private fun Message(modifier: Modifier) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            stringResource(R.string.splash_made_by),
            color = SplashCream,
            // Balanced lines ("…is made / by Readers for Readers.") instead of a long first line.
            style = MaterialTheme.typography.headlineSmall.copy(lineBreak = LineBreak.Heading),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(R.string.splash_free),
            color = SplashCream.copy(alpha = 0.85f),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
    }
}
