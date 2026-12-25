package com.cinevault.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.ui.components.CineTVIconButton
import com.cinevault.tv.ui.components.MoviePosterCardTV
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.LocalTVViewport

@Composable
fun SeeAllScreen(
    title: String,
    items: List<MediaItem>,
    onBack: () -> Unit,
    onOpenDetail: (MediaItem) -> Unit,
    isRouteActive: Boolean = true
) {
    BackHandler(enabled = isRouteActive, onBack = onBack)
    val store = CineVaultApplication.instance.libraryStore
    val entries by store.entries.collectAsState()
    val continueWatching by store.continueWatching.collectAsState()
    val progressById = remember(continueWatching) { continueWatching.associateBy { it.tmdbId } }
    val viewport = LocalTVViewport.current
    val hPad = viewport.horizontalPadding

    Column(
        verticalArrangement = Arrangement.spacedBy(if (viewport.isCompactHeight) 14.dp else 18.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(CineObsidian)
            .padding(horizontal = hPad, vertical = viewport.verticalPadding)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            CineTVIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                size = 46.dp,
                onClick = onBack
            )
            Text(
                text = title,
                color = CineTextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold
            )
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = viewport.gridCardMinWidth),
            contentPadding = PaddingValues(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(viewport.gridSpacing),
            verticalArrangement = Arrangement.spacedBy(viewport.gridSpacing + 2.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(
                items = items,
                key = { "${it.mediaType ?: "m"}-${it.id}" },
                contentType = { "poster_grid_item" }
            ) { item ->
                val typeKey = if (item.resolvedMediaType == MediaType.TV) "tv" else "movie"
                MoviePosterCardTV(
                    item = item,
                    cardKey = "seeall_${title}_${typeKey}_${item.id}",
                    libraryEntry = entries["$typeKey:${item.id}"],
                    progressItem = progressById[item.id],
                    onClick = { onOpenDetail(item) }
                )
            }
        }
    }
}
