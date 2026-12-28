package com.cinevault.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.tv.ui.theme.CineAccent
import com.cinevault.tv.ui.theme.CineCrispWhite
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineShapes
import com.cinevault.tv.ui.theme.DisplayFontFamily
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun IntroScreen(onFinished: () -> Unit) {
    val finished by rememberUpdatedState(onFinished)
    val reveal = remember { Animatable(0f) }
    val ruleProgress = remember { Animatable(0f) }
    val screen = remember { Animatable(1f) }
    val introFocusRequester = remember { FocusRequester() }

    // Ignore Back button presses while the launch intro is playing.
    BackHandler(enabled = true) { }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { introFocusRequester.requestFocus() }
    }

    // Short, quiet cinema opening (~1.4s total)
    LaunchedEffect(Unit) {
        delay(100)
        coroutineScope {
            launch {
                reveal.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
            }
            launch {
                delay(180)
                ruleProgress.animateTo(1f, tween(360, easing = FastOutSlowInEasing))
            }
        }
        delay(460)
        screen.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
        finished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(introFocusRequester)
            .onPreviewKeyEvent { true }
            .focusable()
            .graphicsLayer { alpha = screen.value }
            .background(CineObsidian),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            CineAccent.copy(alpha = 0.14f * reveal.value),
                            Color.Transparent
                        )
                    )
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "CINEVAULT",
                color = CineCrispWhite,
                fontSize = 52.sp,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                letterSpacing = (10f - 5f * reveal.value).sp,
                modifier = Modifier.graphicsLayer {
                    alpha = reveal.value
                    val s = 0.97f + 0.03f * reveal.value
                    scaleX = s
                    scaleY = s
                }
            )
            Box(
                modifier = Modifier
                    .width(72.dp * ruleProgress.value)
                    .height(2.dp)
                    .clip(CineShapes.Capsule)
                    .background(CineAccent.copy(alpha = 0.92f * ruleProgress.value))
            )
        }
    }
}
