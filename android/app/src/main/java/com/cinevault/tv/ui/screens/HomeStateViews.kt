@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.cinevault.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.components.cineShimmer
import com.cinevault.tv.ui.components.rememberCineShimmerPhase
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineSurfaceHover
import com.cinevault.tv.ui.theme.CineSurfaceMuted
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary

@Composable
internal fun HomeSkeletonTV() {
    val hPad = 48.dp
    val shimmerPhase = rememberCineShimmerPhase()
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val heroCardW = (maxWidth * 0.42f).coerceIn(280.dp, 540.dp)
        val heroCardH = (maxHeight * 0.38f).coerceIn(180.dp, 300.dp)
        val posterW = (maxWidth * 0.16f).coerceIn(120.dp, 220.dp)
        val titleBarW = (maxWidth * 0.13f).coerceIn(96.dp, 180.dp)
        val metaBarW1 = (maxWidth * 0.25f).coerceIn(180.dp, 320.dp)
        val metaBarW2 = (maxWidth * 0.46f).coerceIn(260.dp, 560.dp)
        val metaBarW3 = (maxWidth * 0.40f).coerceIn(220.dp, 480.dp)
        val secondRowTitleW = (maxWidth * 0.17f).coerceIn(120.dp, 220.dp)
        val secondRowH = (maxHeight * 0.20f).coerceIn(96.dp, 180.dp)
        val topPad = (maxHeight * 0.14f).coerceIn(72.dp, 112.dp)
        val rowGap = (maxWidth * 0.012f).coerceIn(8.dp, 16.dp)

        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(start = hPad, end = hPad, top = topPad)
        ) {
            Box(
                modifier = Modifier
                    .width(titleBarW)
                    .height(20.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .cineShimmer(
                        phaseProvider = { shimmerPhase.value },
                        baseColor = CineSurface,
                        highlightColor = CineSurfaceMuted
                    )
            )
            Row(horizontalArrangement = Arrangement.spacedBy(rowGap)) {
                Box(
                    modifier = Modifier
                        .width(heroCardW)
                        .height(heroCardH)
                        .clip(RoundedCornerShape(8.dp))
                        .cineShimmer(
                            phaseProvider = { shimmerPhase.value },
                            baseColor = CineSurface,
                            highlightColor = CineSurfaceMuted
                        )
                )
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .width(posterW)
                            .height(heroCardH)
                            .clip(RoundedCornerShape(8.dp))
                            .cineShimmer(
                                phaseProvider = { shimmerPhase.value },
                                baseColor = CineCard,
                                highlightColor = CineSurfaceHover
                            )
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .width(metaBarW1)
                    .height(14.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .cineShimmer(
                        phaseProvider = { shimmerPhase.value },
                        baseColor = CineSurface,
                        highlightColor = CineSurfaceMuted
                    )
            )
            Box(
                modifier = Modifier
                    .width(metaBarW2)
                    .height(14.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .cineShimmer(
                        phaseProvider = { shimmerPhase.value },
                        baseColor = CineCard,
                        highlightColor = CineSurfaceHover
                    )
            )
            Box(
                modifier = Modifier
                    .width(metaBarW3)
                    .height(14.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .cineShimmer(
                        phaseProvider = { shimmerPhase.value },
                        baseColor = CineCard,
                        highlightColor = CineSurfaceHover
                    )
            )
            Spacer(modifier = Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .width(secondRowTitleW)
                    .height(18.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .cineShimmer(
                        phaseProvider = { shimmerPhase.value },
                        baseColor = CineCard,
                        highlightColor = CineSurfaceHover
                    )
            )
            Row(horizontalArrangement = Arrangement.spacedBy(rowGap)) {
                repeat(5) {
                    Box(
                        modifier = Modifier
                            .width(posterW)
                            .height(secondRowH)
                            .clip(RoundedCornerShape(8.dp))
                            .cineShimmer(
                                phaseProvider = { shimmerPhase.value },
                                baseColor = CineCard,
                                highlightColor = CineSurfaceHover
                            )
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeErrorTV(
    message: String,
    isKeyMissing: Boolean,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(48.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.widthIn(max = 520.dp)
        ) {
            Icon(
                imageVector = if (isKeyMissing) Icons.Default.Key else Icons.Default.WifiOff,
                contentDescription = null,
                tint = CineAccentRed,
                modifier = Modifier.size(56.dp)
            )
            Text(
                text = if (isKeyMissing) "TMDB Configuration Needed" else "Unable to Load Feed",
                color = CineTextPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = message,
                color = CineTextSecondary,
                fontSize = 15.sp,
                textAlign = TextAlign.Center
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isKeyMissing) {
                    CineTVButton(
                        text = "Open Settings & Add Key",
                        isPrimary = true,
                        onClick = onOpenSettings
                    )
                }
                CineTVButton(
                    text = "Retry",
                    isPrimary = !isKeyMissing,
                    onClick = onRetry
                )
            }
        }
    }
}
