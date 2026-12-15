package com.mimianime.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.mimianime.app.data.model.MediaItem
import com.mimianime.app.ui.MimiViewModel
import com.mimianime.app.ui.components.CategoryChipRow
import com.mimianime.app.ui.components.MascotStateView
import com.mimianime.app.ui.components.MediaPosterCard
import com.mimianime.app.ui.components.MimiTopBar
import com.mimianime.app.ui.components.NeonFilterChip
import com.mimianime.app.ui.theme.MimiColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val GENRES = listOf(
    "Action", "Adventure", "Comedy", "Drama", "Fantasy",
    "Mystery", "Psychological", "Romance", "Sci-Fi", "Slice of Life", "Supernatural", "Thriller"
)

@Composable
fun ExploreScreen(
    vm: MimiViewModel,
    onOpenDetail: (MediaItem) -> Unit
) {
    val state by vm.exploreState.collectAsState()
    var activeTab by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        if (state.results.isEmpty() && !state.isLoading) {
            vm.runExploreSearch()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MimiColors.Background)
    ) {
        MimiTopBar(title = "Explore & Schedule", subtitle = "Search all 7 universes, rankings & airing")

        TabRow(
            selectedTabIndex = activeTab,
            containerColor = MimiColors.Surface,
            contentColor = MimiColors.Pink,
            indicator = { tabPositions ->
                SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[activeTab]),
                    color = MimiColors.Pink
                )
            }
        ) {
            listOf("Browse", "Rankings", "Schedule").forEachIndexed { idx, label ->
                Tab(
                    selected = activeTab == idx,
                    onClick = { activeTab = idx },
                    text = {
                        Text(
                            text = label,
                            fontWeight = if (activeTab == idx) FontWeight.Bold else FontWeight.Medium,
                            color = if (activeTab == idx) MimiColors.PinkSoft else MimiColors.TextMuted
                        )
                    }
                )
            }
        }

        when (activeTab) {
            0 -> BrowseTab(vm, state, onOpenDetail)
            1 -> RankingsTab(vm, state, onOpenDetail)
            else -> ScheduleTab(vm, state, onOpenDetail)
        }
    }
}

@Composable
private fun BrowseTab(
    vm: MimiViewModel,
    state: com.mimianime.app.ui.ExploreUiState,
    onOpenDetail: (MediaItem) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = state.query,
            onValueChange = { vm.updateExploreQuery(it) },
            placeholder = { Text("Search anime, donghua, manga, manhwa, novel, drama...", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MimiColors.PinkSoft) },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = {
                        vm.updateExploreQuery("")
                        vm.runExploreSearch()
                    }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear")
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { vm.runExploreSearch() }),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MimiColors.Pink,
                unfocusedBorderColor = MimiColors.Border,
                focusedContainerColor = MimiColors.Surface,
                unfocusedContainerColor = MimiColors.Surface
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        )

        CategoryChipRow(
            selected = state.selectedCategory,
            includeAll = true,
            onSelect = { vm.selectExploreCategory(it) }
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                NeonFilterChip(
                    label = "All Genres",
                    selected = state.selectedGenre == null,
                    onClick = { vm.selectExploreGenre(null) },
                    accent = MimiColors.Violet
                )
            }
            items(GENRES) { g ->
                NeonFilterChip(
                    label = g,
                    selected = state.selectedGenre == g,
                    onClick = { vm.selectExploreGenre(if (state.selectedGenre == g) null else g) },
                    accent = MimiColors.Violet
                )
            }
        }

        if (state.isLoading) {
            MascotStateView(
                message = "Searching MimiAnime catalog...",
                isLoading = true,
                modifier = Modifier.weight(1f)
            )
        } else if (state.results.isEmpty()) {
            MascotStateView(
                message = state.error ?: "No results found. Try another keyword or category.",
                isError = state.error != null,
                onRetry = { vm.runExploreSearch() },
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
                items(state.results, key = { "${it.category.name}_${it.id}_${it.source.name}" }) { item ->
                    MediaPosterCard(item = item, onClick = { onOpenDetail(item) })
                }
            }
        }
    }
}

@Composable
private fun RankingsTab(
    vm: MimiViewModel,
    state: com.mimianime.app.ui.ExploreUiState,
    onOpenDetail: (MediaItem) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        CategoryChipRow(
            selected = state.selectedCategory,
            includeAll = false,
            onSelect = { vm.selectExploreCategory(it) }
        )
        val list = if (state.rankings.isNotEmpty()) state.rankings else state.results
        if (state.isLoading && list.isEmpty()) {
            MascotStateView("Loading top rankings...", isLoading = true, modifier = Modifier.weight(1f))
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                itemsIndexed(list, key = { idx, it -> "rk_${idx}_${it.id}" }) { idx, item ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenDetail(item) },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MimiColors.Surface),
                        border = BorderStroke(1.dp, MimiColors.Border)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "#${idx + 1}",
                                color = if (idx < 3) MimiColors.Pink else MimiColors.TextMuted,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp,
                                modifier = Modifier.width(38.dp)
                            )
                            AsyncImage(
                                model = item.coverUrl.ifBlank { null },
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 56.dp, height = 78.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    color = MimiColors.TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = listOfNotNull(
                                        item.category.label,
                                        item.year?.toString(),
                                        item.episodesOrChapters?.let { "$it eps/ch" }
                                    ).joinToString(" • "),
                                    color = MimiColors.TextMuted,
                                    fontSize = 12.sp
                                )
                            }
                            item.score?.let { sc ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Star, null, tint = MimiColors.Gold, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = String.format("%.1f", sc),
                                        color = MimiColors.Gold,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleTab(
    vm: MimiViewModel,
    state: com.mimianime.app.ui.ExploreUiState,
    onOpenDetail: (MediaItem) -> Unit
) {
    LaunchedEffect(Unit) {
        if (state.schedule.isEmpty() && !state.isScheduleLoading) {
            vm.loadSchedule(state.scheduleDayOffset)
        }
    }
    val dayFmt = SimpleDateFormat("EEE", Locale.getDefault())
    val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items((0..6).toList()) { offset ->
                val label = when (offset) {
                    0 -> "Today"
                    1 -> "Tomorrow"
                    else -> dayFmt.format(Date(System.currentTimeMillis() + offset * 86_400_000L))
                }
                NeonFilterChip(
                    label = label,
                    selected = state.scheduleDayOffset == offset,
                    onClick = { vm.loadSchedule(offset) }
                )
            }
        }

        if (state.isScheduleLoading) {
            MascotStateView("Loading airing schedule...", isLoading = true, modifier = Modifier.weight(1f))
        } else if (state.schedule.isEmpty()) {
            MascotStateView("No scheduled episodes for this day.", modifier = Modifier.weight(1f))
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(state.schedule, key = { "${it.media.id}_${it.episode}_${it.airingAtEpoch}" }) { row ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenDetail(row.media) },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MimiColors.Surface),
                        border = BorderStroke(1.dp, MimiColors.Border)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = MimiColors.Pink.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = timeFmt.format(Date(row.airingAtEpoch * 1000L)),
                                    color = MimiColors.PinkSoft,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            AsyncImage(
                                model = row.media.coverUrl.ifBlank { null },
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 48.dp, height = 68.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = row.media.title,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Episode ${row.episode} • ${row.media.category.label}",
                                    color = MimiColors.TextMuted,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
