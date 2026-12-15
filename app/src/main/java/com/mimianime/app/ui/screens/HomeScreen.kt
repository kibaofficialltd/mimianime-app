package com.mimianime.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.mimianime.app.data.model.MediaCategory
import com.mimianime.app.data.model.MediaItem
import com.mimianime.app.ui.MimiViewModel
import com.mimianime.app.ui.components.CategoryChipRow
import com.mimianime.app.ui.components.MascotStateView
import com.mimianime.app.ui.components.MediaPosterCard
import com.mimianime.app.ui.components.MimiTopBar
import com.mimianime.app.ui.components.SectionHeader
import com.mimianime.app.ui.components.categoryBadgeColor
import com.mimianime.app.ui.theme.MimiColors

@Composable
fun HomeScreen(
    vm: MimiViewModel,
    onOpenDetail: (MediaItem) -> Unit,
    onOpenSearch: () -> Unit,
    onExploreCategory: (MediaCategory) -> Unit
) {
    val state by vm.homeState.collectAsState()
    val history by vm.history.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MimiColors.Background)
    ) {
        MimiTopBar(
            subtitle = "Anime • Donghua • Manga • Manhwa • Novel • Drama",
            onSearchClick = onOpenSearch,
            trailingAction = {
                IconButton(onClick = { vm.loadHome() }) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh",
                        tint = MimiColors.TextMuted
                    )
                }
            }
        )

        CategoryChipRow(
            selected = state.selectedCategory,
            includeAll = true,
            onSelect = { vm.selectHomeCategory(it) }
        )

        if (state.isLoading && state.featured.isEmpty()) {
            MascotStateView(
                message = "Loading MimiAnime universe...",
                isLoading = true,
                modifier = Modifier.weight(1f)
            )
            return
        }

        if (state.error != null && state.featured.isEmpty()) {
            MascotStateView(
                message = state.error ?: "Could not load feeds",
                isError = true,
                onRetry = { vm.loadHome() },
                modifier = Modifier.weight(1f)
            )
            return
        }

        val focusedCat = state.selectedCategory
        if (focusedCat != null) {
            val itemsForCat = when (focusedCat) {
                MediaCategory.ANIME -> state.animeList
                MediaCategory.DONGHUA -> state.donghuaList
                MediaCategory.MANGA -> state.mangaList
                MediaCategory.MANHWA -> state.manhwaList
                MediaCategory.MANHUA -> state.manhuaList
                MediaCategory.NOVEL -> state.novelList
                MediaCategory.ASIAN_DRAMA -> state.dramaList
                MediaCategory.MOVIES -> state.movieList
            }
            if (itemsForCat.isEmpty()) {
                MascotStateView(
                    message = "No ${focusedCat.label} titles found right now.",
                    onRetry = { vm.loadHome() },
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(118.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(itemsForCat, key = { "${it.category.name}_${it.id}" }) { item ->
                        MediaPosterCard(item = item, onClick = { onOpenDetail(item) })
                    }
                }
            }
            return
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            if (state.featured.isNotEmpty()) {
                item {
                    HeroCarousel(
                        items = state.featured,
                        onOpenDetail = onOpenDetail
                    )
                }
            }

            if (history.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Continue Watching & Reading",
                        subtitle = "Pick up right where you left off"
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(history.take(12), key = { "hist_${it.key}" }) { entry ->
                            MediaPosterCard(
                                item = entry.item,
                                badgeOverride = entry.progress.ifBlank { entry.item.category.badge },
                                onClick = { onOpenDetail(entry.item) }
                            )
                        }
                    }
                }
            }

            if (state.animeList.isNotEmpty()) {
                item {
                    MediaRowSection(
                        title = "Trending Anime",
                        subtitle = "AniList • AniFam & MiruDL HLS",
                        items = state.animeList,
                        onSeeAll = { onExploreCategory(MediaCategory.ANIME) },
                        onOpenDetail = onOpenDetail
                    )
                }
            }

            if (state.donghuaList.isNotEmpty()) {
                item {
                    MediaRowSection(
                        title = "Popular Donghua",
                        subtitle = "Chinese Animation • AniFam & DonghuaStream",
                        items = state.donghuaList,
                        onSeeAll = { onExploreCategory(MediaCategory.DONGHUA) },
                        onOpenDetail = onOpenDetail
                    )
                }
            }

            if (state.dramaList.isNotEmpty()) {
                item {
                    MediaRowSection(
                        title = "Asian Dramas (K/C/J/Thai)",
                        subtitle = "TMDB • AsianC & Garageband",
                        items = state.dramaList,
                        onSeeAll = { onExploreCategory(MediaCategory.ASIAN_DRAMA) },
                        onOpenDetail = onOpenDetail
                    )
                }
            }

            if (state.manhwaList.isNotEmpty()) {
                item {
                    MediaRowSection(
                        title = "Top Manhwa",
                        subtitle = "Korean Webtoons • MangaDex",
                        items = state.manhwaList,
                        onSeeAll = { onExploreCategory(MediaCategory.MANHWA) },
                        onOpenDetail = onOpenDetail
                    )
                }
            }

            if (state.mangaList.isNotEmpty()) {
                item {
                    MediaRowSection(
                        title = "Trending Manga",
                        subtitle = "Japanese Manga • MangaDex",
                        items = state.mangaList,
                        onSeeAll = { onExploreCategory(MediaCategory.MANGA) },
                        onOpenDetail = onOpenDetail
                    )
                }
            }

            if (state.manhuaList.isNotEmpty()) {
                item {
                    MediaRowSection(
                        title = "Popular Manhua",
                        subtitle = "Chinese Comics • MangaDex",
                        items = state.manhuaList,
                        onSeeAll = { onExploreCategory(MediaCategory.MANHUA) },
                        onOpenDetail = onOpenDetail
                    )
                }
            }

            if (state.novelList.isNotEmpty()) {
                item {
                    MediaRowSection(
                        title = "Light & Web Novels",
                        subtitle = "FreeWebNovel • NovelFull • AniList",
                        items = state.novelList,
                        onSeeAll = { onExploreCategory(MediaCategory.NOVEL) },
                        onOpenDetail = onOpenDetail
                    )
                }
            }

            if (state.movieList.isNotEmpty()) {
                item {
                    MediaRowSection(
                        title = "Movies & Series",
                        subtitle = "TMDB + Garageband Embed",
                        items = state.movieList,
                        onSeeAll = { onExploreCategory(MediaCategory.MOVIES) },
                        onOpenDetail = onOpenDetail
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroCarousel(
    items: List<MediaItem>,
    onOpenDetail: (MediaItem) -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { items.size })
    Column(modifier = Modifier.padding(top = 6.dp, bottom = 8.dp)) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            pageSpacing = 12.dp
        ) { page ->
            val item = items[page]
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clickable { onOpenDetail(item) },
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MimiColors.Pink.copy(alpha = 0.35f)),
                colors = CardDefaults.cardColors(containerColor = MimiColors.Surface)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AsyncImage(
                        model = item.bannerUrl.ifBlank { item.coverUrl }.ifBlank { null },
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        MimiColors.Background.copy(alpha = 0.94f),
                                        MimiColors.Background.copy(alpha = 0.65f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Surface(
                                color = categoryBadgeColor(item.category),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = item.category.label.uppercase(),
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = item.title,
                                color = Color.White,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                item.score?.let { sc ->
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = null,
                                        tint = MimiColors.Gold,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = String.format("%.1f", sc),
                                        color = MimiColors.Gold,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.width(10.dp))
                                }
                                Text(
                                    text = item.genres.take(2).joinToString(" • ").ifBlank { item.format },
                                    color = MimiColors.TextMuted,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = { onOpenDetail(item) },
                                colors = ButtonDefaults.buttonColors(containerColor = MimiColors.Pink),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (item.category.isVideo) "Watch Now" else "Read Now",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        AsyncImage(
                            model = item.coverUrl.ifBlank { null },
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(102.dp)
                                .height(152.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            repeat(items.size) { i ->
                val active = pagerState.currentPage == i
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .size(width = if (active) 18.dp else 6.dp, height = 6.dp)
                        .background(
                            if (active) MimiColors.Pink else MimiColors.Border,
                            CircleShape
                        )
                )
            }
        }
    }
}

@Composable
private fun MediaRowSection(
    title: String,
    subtitle: String,
    items: List<MediaItem>,
    onSeeAll: () -> Unit,
    onOpenDetail: (MediaItem) -> Unit
) {
    Column(modifier = Modifier.padding(top = 8.dp)) {
        SectionHeader(
            title = title,
            subtitle = subtitle,
            actionLabel = "See All",
            onAction = onSeeAll
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(items, key = { "${it.category.name}_${it.id}" }) { item ->
                MediaPosterCard(item = item, onClick = { onOpenDetail(item) })
            }
        }
    }
}
