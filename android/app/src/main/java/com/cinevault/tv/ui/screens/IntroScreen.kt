package com.cinevault.tv.ui.screens

import android.media.MediaPlayer
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cinevault.tv.R
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.InterFontFamily
import kotlinx.coroutines.delay

private val IntroRed = CineAccentRed

@Composable
fun IntroScreen(onFinished: () -> Unit) {
    val finished by rememberUpdatedState(onFinished)
    val word = remember { Animatable(0f) }   // "CineVault" visibility
    val draw = remember { Animatable(0f) }   // C drawing itself
    val zoom = remember { Animatable(0f) }   // fly into the C
    val screen = remember { Animatable(1f) } // fade to the app
    val introFocusRequester = remember { FocusRequester() }

    // Ignore Back button presses while the launch intro is playing.
    BackHandler(enabled = true) { }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val sound = remember(context) {
        runCatching { MediaPlayer.create(context, R.raw.intro_sound) }.getOrNull()
    }
    DisposableEffect(lifecycleOwner, sound) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                runCatching {
                    if (sound?.isPlaying == true) {
                        sound.pause()
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { sound?.release() }
        }
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { introFocusRequester.requestFocus() }
    }

    LaunchedEffect(Unit) {
        delay(200)
        word.animateTo(1f, tween(600, easing = FastOutSlowInEasing))
        delay(700)
        word.animateTo(0f, tween(300))
        runCatching { sound?.start() }
        draw.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
        delay(350)
        zoom.animateTo(1f, tween(650, easing = FastOutLinearInEasing))
        screen.animateTo(0f, tween(250))
        finished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(introFocusRequester)
            .onPreviewKeyEvent { true }
            .focusable()
            .graphicsLayer { alpha = screen.value }
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "CineVault",
            color = IntroRed,
            fontSize = 72.sp,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Black,
            modifier = Modifier.graphicsLayer {
                alpha = word.value
                val s = 0.85f + 0.15f * word.value
                scaleX = s
                scaleY = s
            }
        )
        Canvas(
            modifier = Modifier
                .size(220.dp)
                .graphicsLayer {
                    val s = 1f + 11f * zoom.value
                    scaleX = s
                    scaleY = s
                    alpha = 1f - zoom.value
                }
        ) {
            if (draw.value > 0f) {
                val stroke = size.minDimension * 0.22f
                drawArc(
                    color = IntroRed,
                    startAngle = 320f,
                    sweepAngle = -280f * draw.value,
                    useCenter = false,
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(width = stroke, cap = StrokeCap.Butt)
                )
            }
        }
    }
}
