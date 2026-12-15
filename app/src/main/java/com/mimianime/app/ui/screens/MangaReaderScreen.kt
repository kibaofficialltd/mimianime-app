package com.mimianime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ViewDay
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import com.mimianime.app.data.model.SourceProvider
import com.mimianime.app.data.repository.MimiRepository
import com.mimianime.app.data.source.MangaPillApi
import com.mimianime.app.ui.MimiViewModel
import com.mimianime.app.ui.components.MascotStateView
import com.mimianime.app.ui.theme.MimiColors

@Composable
fun MangaReaderScreen(
    vm: MimiViewModel,
    initialChapterIndex: Int,
    offlineRecordId: String? = null,
    onBack: () -> Unit
) {
    val detail by vm.activeDetail.collectAsState()
    val webtoonMode by vm.webtoonMode.collectAsState()
    val dataSaver by vm.dataSaverMode.collectAsState()

    var currentChapIdx by remember { mutableIntStateOf(initialChapterIndex) }
    var pages by remember { mutableStateOf<List<String>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var showOverlay by remember { mutableStateOf(true) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var reloadKey by remember { mutableIntStateOf(0) }

    val offlineRec = remember(offlineRecordId) {
        offlineRecordId?.let { vm.store.getDownload(it) }
    }
    val chapters = detail?.chapters.orEmpty()
    val activeChap = chapters.getOrNull(currentChapIdx)

    LaunchedEffect(currentChapIdx, offlineRecordId, reloadKey, dataSaver) {
        isLoading = true
        error = null
        zoomScale = 1f

        if (offlineRecordId != null) {
            val offlinePages = vm.store.getOfflineMangaPages(offlineRecordId)
            if (offlinePages != null) {
                pages = offlinePages
            } else {
                error = "Offline pages not found on disk."
            }
            isLoading = false
            return@LaunchedEffect
        }

        val ch = activeChap
        val d = detail
        if (ch == null || d == null) {
            isLoading = false
            error = "Chapter unavailable"
            return@LaunchedEffect
        }

        vm.store.recordHistory(d.item, "Ch ${ch.number}")

        val dlId = "manga_${d.item.id}_${ch.id}"
        val offlinePages = vm.store.getOfflineMangaPages(dlId)
        if (offlinePages != null) {
            pages = offlinePages
            isLoading = false
            return@LaunchedEffect
        }

        var loaded = runCatching {
            MimiRepository.fetchMangaPages(ch, dataSaver = dataSaver)
        }.getOrDefault(emptyList())

        // Seamless fallback to MangaPill if MangaDex returned empty
        if (loaded.isEmpty() && ch.source == SourceProvider.MANGADEX) {
            loaded = runCatching {
                val titles = listOf(d.item.title, d.item.altTitle).filter { it.isNotBlank() }
                val mpUrl = MangaPillApi.findBestUrlByTitle(titles, d.item.category)
                if (mpUrl != null) {
                    val mpChaps = MangaPillApi.fetchChapters(mpUrl)
                    val target = mpChaps.firstOrNull {
                        it.number == ch.number || it.number.toDoubleOrNull() == ch.number.toDoubleOrNull()
                    } ?: mpChaps.getOrNull(currentChapIdx)
                    if (target != null) MangaPillApi.fetchChapterPages(target.url) else emptyList()
                } else emptyList()
            }.getOrDefault(emptyList())
        }

        pages = loaded
        if (loaded.isEmpty()) {
            error = "Could not load pages for this chapter. Tap Retry or try another source."
        }
        isLoading = false
    }

    val headerTitle = when {
        offlineRec != null -> "${offlineRec.mediaTitle} — ${offlineRec.itemTitle}"
        detail != null && activeChap != null -> "${detail!!.item.title} • ${activeChap.title}"
        else -> "Manga Reader"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTransformGestures { _, _, zoom, _ ->
                    zoomScale = (zoomScale * zoom).coerceIn(1f, 3f)
                }
            }
    ) {
        if (isLoading) {
            MascotStateView("Loading pages...", isLoading = true, modifier = Modifier.align(Alignment.Center))
        } else if (error != null || pages.isEmpty()) {
            MascotStateView(
                message = error ?: "No pages",
                isError = true,
                onRetry = { reloadKey++ },
                modifier = Modifier.align(Alignment.Center)
            )
        } else if (webtoonMode) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(scaleX = zoomScale, scaleY = zoomScale)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showOverlay = !showOverlay }
            ) {
                itemsIndexed(pages, key = { idx, _ -> "p_${currentChapIdx}_$idx" }) { idx, pageUrl ->
                    SubcomposeAsyncImage(
                        model = pageUrl,
                        contentDescription = "Page ${idx + 1}",
                        contentScale = ContentScale.FillWidth,
                        loading = {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 400.dp)
                                    .background(Color(0xFF120C18)),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = MimiColors.Pink,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        },
                        error = {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 240.dp)
                                    .background(Color(0xFF1A1020)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "Page ${idx + 1} failed to load",
                                    color = MimiColors.TextMuted,
                                    fontSize = 12.sp
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 380.dp)
                    )
                }
            }
        } else {
            val pagerState = rememberPagerState(pageCount = { pages.size })
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(scaleX = zoomScale, scaleY = zoomScale)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showOverlay = !showOverlay }
            ) { pageIdx ->
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SubcomposeAsyncImage(
                        model = pages[pageIdx],
                        contentDescription = "Page ${pageIdx + 1}",
                        contentScale = ContentScale.Fit,
                        loading = {
                            CircularProgressIndicator(color = MimiColors.Pink)
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        if (showOverlay) {
            Surface(
                color = MimiColors.Surface.copy(alpha = 0.92f),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
                    }
                    Text(
                        text = headerTitle,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { vm.setWebtoonMode(!webtoonMode) }) {
                        Icon(
                            imageVector = if (webtoonMode) Icons.Default.ViewDay else Icons.Default.ViewStream,
                            contentDescription = "Toggle Scroll/Paged",
                            tint = MimiColors.PinkSoft
                        )
                    }
                    if (offlineRecordId == null && detail != null && activeChap != null) {
                        IconButton(onClick = { vm.downloadMangaChapter(detail!!.item, activeChap) }) {
                            Icon(Icons.Default.Download, "Download Chapter", tint = MimiColors.PinkSoft)
                        }
                    }
                }
            }

            if (offlineRecordId == null && chapters.isNotEmpty()) {
                Surface(
                    color = MimiColors.Surface.copy(alpha = 0.92f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { if (currentChapIdx > 0) currentChapIdx-- },
                            enabled = currentChapIdx > 0
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Prev Chapter", tint = Color.White)
                        }
                        Text(
                            text = "Chapter ${activeChap?.number ?: (currentChapIdx + 1)} / ${chapters.size} (${pages.size}p)",
                            color = MimiColors.PinkSoft,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        IconButton(
                            onClick = { if (currentChapIdx + 1 < chapters.size) currentChapIdx++ },
                            enabled = currentChapIdx + 1 < chapters.size
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next Chapter", tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}
