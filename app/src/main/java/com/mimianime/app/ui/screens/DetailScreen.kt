package com.mimianime.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import com.mimianime.app.data.model.DownloadStatus
import com.mimianime.app.data.model.EpisodeItem
import com.mimianime.app.data.model.LibraryStatus
import com.mimianime.app.data.model.MediaCategory
import com.mimianime.app.data.model.MediaDetail
import com.mimianime.app.data.model.MediaItem
import com.mimianime.app.data.repository.MimiRepository
import com.mimianime.app.data.source.AsianDramaApi
import com.mimianime.app.ui.MimiViewModel
import com.mimianime.app.ui.components.MascotStateView
import com.mimianime.app.ui.components.MediaPosterCard
import com.mimianime.app.ui.components.NeonFilterChip
import com.mimianime.app.ui.components.SectionHeader
import com.mimianime.app.ui.components.categoryBadgeColor
import com.mimianime.app.ui.theme.MimiColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    vm: MimiViewModel,
    category: MediaCategory,
    mediaId: String,
    onBack: () -> Unit,
    onOpenDetail: (MediaItem) -> Unit,
    onPlayEpisode: (detail: MediaDetail, episodeIndex: Int) -> Unit,
    onReadMangaChapter: (detail: MediaDetail, chapterIndex: Int) -> Unit,
    onReadNovelChapter: (detail: MediaDetail, chapterIndex: Int) -> Unit,
    onOpenTrailer: (url: String, title: String) -> Unit
) {
    val library by vm.library.collectAsState()
    val downloads by vm.downloads.collectAsState()
    val scope = rememberCoroutineScope()

    var detail by remember { mutableStateOf<MediaDetail?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isLoadingMediaList by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var selectedSeason by remember { mutableIntStateOf(1) }
    var seasonEpisodes by remember { mutableStateOf<List<EpisodeItem>?>(null) }
    var showLibraryMenu by remember { mutableStateOf(false) }

    LaunchedEffect(category, mediaId) {
        isLoading = true
        isLoadingMediaList = false
        error = null
        seasonEpisodes = null

        val cachedFull = MimiRepository.getCachedDetail(category, mediaId)
        if (cachedFull != null) {
            detail = cachedFull
            vm.setActiveDetail(cachedFull)
            isLoading = false
            return@LaunchedEffect
        }

        val cached = MimiRepository.getCachedItem(category, mediaId)
            ?: library.firstOrNull { it.item.category == category && it.item.id == mediaId }?.item
            ?: mediaId.toIntOrNull()?.let { alId ->
                MediaItem(
                    id = mediaId,
                    title = "Loading...",
                    category = category,
                    source = com.mimianime.app.data.model.SourceProvider.ANILIST,
                    anilistId = alId
                )
            }

        if (cached == null) {
            error = "Title not found in cache"
            isLoading = false
            return@LaunchedEffect
        }

        // Paint immediately with cached MediaItem while AniList base detail loads
        detail = MediaDetail(item = cached)
        vm.setActiveDetail(MediaDetail(item = cached))
        isLoading = false

        try {
            val base = MimiRepository.loadBaseDetail(cached)
            detail = base
            vm.setActiveDetail(base)

            val needsResolution = (base.item.category.isVideo && base.episodes.isEmpty()) ||
                (!base.item.category.isVideo && base.chapters.isEmpty())
            if (needsResolution || base.item.source == com.mimianime.app.data.model.SourceProvider.ANILIST) {
                isLoadingMediaList = true
                val full = MimiRepository.loadEpisodesOrChapters(base)
                detail = full
                vm.setActiveDetail(full)
                isLoadingMediaList = false
            }
        } catch (e: Exception) {
            isLoadingMediaList = false
            if (detail?.description.isNullOrBlank()) {
                error = e.message ?: "Failed to load details"
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MimiColors.Background)
    ) {
        if (isLoading && detail == null) {
            MascotStateView(
                message = "Fetching metadata, episodes & chapters...",
                isLoading = true,
                modifier = Modifier.align(Alignment.Center)
            )
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .padding(16.dp)
                    .align(Alignment.TopStart)
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
            }
            return
        }

        val current = detail
        if (current == null) {
            MascotStateView(
                message = error ?: "Failed to load",
                isError = true,
                onRetry = onBack,
                modifier = Modifier.align(Alignment.Center)
            )
            return
        }

        val item = current.item
        val key = "${item.category.name}:${item.id}"
        val savedEntry = library.firstOrNull { it.key == key }
        val activeEpisodes = seasonEpisodes ?: current.episodes

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            // Banner + Back + Cover Header
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(270.dp)
                ) {
                    AsyncImage(
                        model = item.bannerUrl.ifBlank { item.coverUrl }.ifBlank { null },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = 0.45f),
                                        MimiColors.Background.copy(alpha = 0.80f),
                                        MimiColors.Background
                                    )
                                )
                            )
                    )
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .padding(14.dp)
                            .align(Alignment.TopStart)
                            .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
                    }

                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        AsyncImage(
                            model = item.coverUrl.ifBlank { null },
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(106.dp)
                                .height(154.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MimiColors.SurfaceElevated)
                        )
                        Spacer(Modifier.width(14.dp))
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
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = item.title,
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (item.altTitle.isNotBlank()) {
                                Text(
                                    text = item.altTitle,
                                    color = MimiColors.TextMuted,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                item.score?.let { sc ->
                                    Icon(Icons.Default.Star, null, tint = MimiColors.Gold, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = String.format("%.1f", sc),
                                        color = MimiColors.Gold,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    Spacer(Modifier.width(10.dp))
                                }
                                Text(
                                    text = listOfNotNull(
                                        item.year?.toString(),
                                        item.status.takeIf { it.isNotBlank() }
                                    ).joinToString(" • "),
                                    color = MimiColors.TextMuted,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }

            // Primary Action Buttons
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val hasPlayable = if (item.category.isVideo) activeEpisodes.isNotEmpty() else current.chapters.isNotEmpty()
                    Button(
                        onClick = {
                            if (item.category.isVideo) {
                                vm.setActiveDetail(current.copy(episodes = activeEpisodes))
                                onPlayEpisode(current.copy(episodes = activeEpisodes), 0)
                            } else if (item.category == MediaCategory.NOVEL) {
                                vm.setActiveDetail(current)
                                onReadNovelChapter(current, 0)
                            } else {
                                vm.setActiveDetail(current)
                                onReadMangaChapter(current, 0)
                            }
                        },
                        enabled = hasPlayable,
                        colors = ButtonDefaults.buttonColors(containerColor = MimiColors.Pink),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PlayArrow, null, tint = Color.White)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (item.category.isVideo) "Watch Ep 1" else "Read Ch 1",
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box {
                        OutlinedButton(
                            onClick = { showLibraryMenu = true },
                            border = BorderStroke(
                                1.dp,
                                if (savedEntry != null) MimiColors.Pink else MimiColors.Border
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = if (savedEntry != null) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = "Save",
                                tint = if (savedEntry != null) MimiColors.PinkSoft else Color.White
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = savedEntry?.status?.name?.take(5) ?: "Save",
                                color = Color.White
                            )
                        }
                        DropdownMenu(
                            expanded = showLibraryMenu,
                            onDismissRequest = { showLibraryMenu = false },
                            containerColor = MimiColors.SurfaceElevated
                        ) {
                            LibraryStatus.entries.forEach { st ->
                                DropdownMenuItem(
                                    text = { Text(st.label, color = Color.White) },
                                    onClick = {
                                        vm.saveToLibrary(item, st)
                                        showLibraryMenu = false
                                    }
                                )
                            }
                            if (savedEntry != null) {
                                DropdownMenuItem(
                                    text = { Text("Remove from Library", color = MimiColors.Red) },
                                    onClick = {
                                        vm.removeFromLibrary(item)
                                        showLibraryMenu = false
                                    }
                                )
                            }
                        }
                    }

                    current.trailerYoutubeId?.let { ytId ->
                        OutlinedButton(
                            onClick = {
                                onOpenTrailer(
                                    "https://www.youtube-nocookie.com/embed/$ytId",
                                    "${item.title} Trailer"
                                )
                            },
                            border = BorderStroke(1.dp, MimiColors.Border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.VideoLibrary, null, tint = MimiColors.Cyan)
                        }
                    }
                }
            }

            // Genres & Synopsis
            item {
                if (item.genres.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item.genres.forEach { g ->
                            Surface(
                                color = MimiColors.SurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, MimiColors.Border)
                            ) {
                                Text(
                                    text = g,
                                    color = MimiColors.TextMuted,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
                if (current.description.isNotBlank()) {
                    Text(
                        text = current.description,
                        color = MimiColors.TextMuted,
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            // Season switcher for TMDB TV/Asian Drama
            if (current.totalSeasons > 1 && item.tmdbId != null) {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items((1..current.totalSeasons).toList()) { s ->
                            NeonFilterChip(
                                label = "Season $s",
                                selected = selectedSeason == s,
                                onClick = {
                                    selectedSeason = s
                                    scope.launch {
                                        seasonEpisodes = AsianDramaApi.fetchTmdbSeasonEpisodes(
                                            item.tmdbId,
                                            s,
                                            current.totalSeasons
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Episodes OR Chapters List
            if (item.category.isVideo) {
                item {
                    SectionHeader(
                        title = "Episodes (${activeEpisodes.size})",
                        subtitle = "Tap to stream • Download icon saves offline"
                    )
                }
                if (activeEpisodes.isEmpty()) {
                    item {
                        MascotStateView(
                            message = if (isLoadingMediaList) "Finding streaming episodes..." else "No episodes listed yet for this title.",
                            isLoading = isLoadingMediaList
                        )
                    }
                } else {
                    itemsIndexed(activeEpisodes, key = { idx, ep -> "ep_${idx}_${ep.id}" }) { idx, ep ->
                        val epNumStr = if (ep.number == ep.number.toLong().toDouble()) ep.number.toLong().toString() else ep.number.toString()
                        val dlDone = downloads.any {
                            it.mediaKey == key && it.status == DownloadStatus.COMPLETED && it.itemTitle.startsWith("Ep $epNumStr ")
                        }
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .clickable {
                                    val updated = current.copy(episodes = activeEpisodes)
                                    vm.setActiveDetail(updated)
                                    onPlayEpisode(updated, idx)
                                },
                            shape = RoundedCornerShape(12.dp),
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
                                        text = epNumStr,
                                        color = MimiColors.PinkSoft,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ep.title,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append(ep.source.label)
                                            if (ep.hasSub) append(" • SUB")
                                            if (ep.hasDub) append(" • DUB")
                                            if (ep.isFiller) append(" • FILLER")
                                        },
                                        color = MimiColors.TextMuted,
                                        fontSize = 11.sp
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        vm.downloadEpisode(current.copy(episodes = activeEpisodes), ep)
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (dlDone) Icons.Default.DownloadDone else Icons.Default.Download,
                                        contentDescription = "Download Episode",
                                        tint = if (dlDone) MimiColors.Green else MimiColors.PinkSoft
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    SectionHeader(
                        title = "Chapters (${current.chapters.size})",
                        subtitle = "Tap to read • Download icon saves offline",
                        actionLabel = if (current.chapters.isNotEmpty()) "DL First 5" else null,
                        onAction = {
                            current.chapters.take(5).forEach { ch ->
                                if (item.category == MediaCategory.NOVEL) {
                                    vm.downloadNovelChapter(item, ch)
                                } else {
                                    vm.downloadMangaChapter(item, ch)
                                }
                            }
                        }
                    )
                }
                if (current.chapters.isEmpty()) {
                    item {
                        MascotStateView(
                            message = if (isLoadingMediaList) "Loading chapters from MangaDex & MangaPill..." else "No English chapters found on built-in sources. Try EverythingMoe Index tab!",
                            isLoading = isLoadingMediaList
                        )
                    }
                } else {
                    itemsIndexed(current.chapters, key = { idx, ch -> "ch_${idx}_${ch.id}" }) { idx, ch ->
                        val dlId = if (item.category == MediaCategory.NOVEL) {
                            "novel_${item.id}_${ch.id}"
                        } else {
                            "manga_${item.id}_${ch.id}"
                        }
                        val dlDone = downloads.any { it.id == dlId && it.status == DownloadStatus.COMPLETED }
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .clickable {
                                    vm.setActiveDetail(current)
                                    if (item.category == MediaCategory.NOVEL) {
                                        onReadNovelChapter(current, idx)
                                    } else {
                                        onReadMangaChapter(current, idx)
                                    }
                                },
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MimiColors.Surface),
                            border = BorderStroke(1.dp, MimiColors.Border)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = MimiColors.Violet.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = ch.number.ifBlank { "${idx + 1}" },
                                        color = MimiColors.TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ch.title,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = listOfNotNull(
                                            ch.source.label,
                                            ch.scanlationGroup.takeIf { it.isNotBlank() },
                                            ch.pageCount.takeIf { it > 0 }?.let { "$it pages" }
                                        ).joinToString(" • "),
                                        color = MimiColors.TextMuted,
                                        fontSize = 11.sp
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (item.category == MediaCategory.NOVEL) {
                                            vm.downloadNovelChapter(item, ch)
                                        } else {
                                            vm.downloadMangaChapter(item, ch)
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (dlDone) Icons.Default.DownloadDone else Icons.Default.Download,
                                        contentDescription = "Download Chapter",
                                        tint = if (dlDone) MimiColors.Green else MimiColors.PinkSoft
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Characters
            if (current.characters.isNotEmpty()) {
                item {
                    SectionHeader(title = "Characters")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(current.characters, key = { "char_${it.id}" }) { c ->
                            Column(
                                modifier = Modifier.width(86.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                AsyncImage(
                                    model = c.imageUrl.ifBlank { null },
                                    contentDescription = c.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .background(MimiColors.SurfaceElevated)
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = c.name,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Recommendations
            if (current.recommendations.isNotEmpty()) {
                item {
                    SectionHeader(title = "Recommendations")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(current.recommendations, key = { "rec_${it.id}" }) { r ->
                            MediaPosterCard(item = r, onClick = { onOpenDetail(r) })
                        }
                    }
                }
            }
        }
    }
}
