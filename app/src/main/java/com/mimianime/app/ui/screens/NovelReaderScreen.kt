package com.mimianime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mimianime.app.data.model.NovelChapterContent
import com.mimianime.app.data.repository.MimiRepository
import com.mimianime.app.ui.MimiViewModel
import com.mimianime.app.ui.components.MascotStateView
import com.mimianime.app.ui.components.NeonFilterChip
import com.mimianime.app.ui.theme.MimiColors

@Composable
fun NovelReaderScreen(
    vm: MimiViewModel,
    initialChapterIndex: Int,
    offlineRecordId: String? = null,
    onBack: () -> Unit
) {
    val detail by vm.activeDetail.collectAsState()
    val fontSize by vm.novelFontSize.collectAsState()
    val themeName by vm.novelTheme.collectAsState()

    var currentChapIdx by remember { mutableIntStateOf(initialChapterIndex) }
    var content by remember { mutableStateOf<NovelChapterContent?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var showOverlay by remember { mutableStateOf(true) }

    val chapters = detail?.chapters.orEmpty()
    val activeChap = chapters.getOrNull(currentChapIdx)

    LaunchedEffect(currentChapIdx, offlineRecordId) {
        isLoading = true
        error = null

        if (offlineRecordId != null) {
            val offline = vm.store.getOfflineNovelChapter(offlineRecordId)
            if (offline != null) content = offline else error = "Offline chapter file missing."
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

        val dlId = "novel_${d.item.id}_${ch.id}"
        val offline = vm.store.getOfflineNovelChapter(dlId)
        if (offline != null) {
            content = offline
            isLoading = false
            return@LaunchedEffect
        }

        runCatching { MimiRepository.fetchNovelChapter(ch) }
            .onSuccess { c ->
                content = c
                if (c.paragraphs.isEmpty()) error = "No readable text found in this chapter."
            }
            .onFailure { err -> error = err.message ?: "Failed to load novel chapter" }
        isLoading = false
    }

    val (bgColor, fgColor) = when (themeName) {
        "SEPIA" -> Color(0xFFF4ECD8) to Color(0xFF3E2E1E)
        "AMOLED" -> Color(0xFF000000) to Color(0xFFE5E5E5)
        "PAPER" -> Color(0xFFFAFAFA) to Color(0xFF1F1F1F)
        else -> MimiColors.Background to MimiColors.TextPrimary
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        if (isLoading) {
            MascotStateView("Loading chapter...", isLoading = true, modifier = Modifier.align(Alignment.Center))
        } else if (error != null || content == null) {
            MascotStateView(
                message = error ?: "Empty chapter",
                isError = true,
                onRetry = onBack,
                modifier = Modifier.align(Alignment.Center)
            )
        } else {
            val c = content!!
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 72.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showOverlay = !showOverlay }
            ) {
                item {
                    Text(
                        text = c.chapterTitle,
                        color = if (themeName == "VIOLET") MimiColors.PinkSoft else fgColor,
                        fontSize = (fontSize + 4).sp,
                        fontWeight = FontWeight.ExtraBold,
                        lineHeight = (fontSize + 10).sp
                    )
                    Spacer(Modifier.height(8.dp))
                }
                items(c.paragraphs) { para ->
                    Text(
                        text = para,
                        color = fgColor,
                        fontSize = fontSize.sp,
                        lineHeight = (fontSize * 1.55f).sp
                    )
                }
            }
        }

        if (showOverlay) {
            Surface(
                color = MimiColors.Surface.copy(alpha = 0.94f),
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
                        text = content?.chapterTitle ?: activeChap?.title ?: "Novel Reader",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (offlineRecordId == null && detail != null && activeChap != null) {
                        IconButton(onClick = { vm.downloadNovelChapter(detail!!.item, activeChap) }) {
                            Icon(Icons.Default.Download, "Download Chapter", tint = MimiColors.PinkSoft)
                        }
                    }
                }
            }

            Surface(
                color = MimiColors.Surface.copy(alpha = 0.95f),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("VIOLET" to "Violet", "SEPIA" to "Sepia", "AMOLED" to "AMOLED", "PAPER" to "Light")
                            .forEach { (k, lbl) ->
                                NeonFilterChip(lbl, themeName == k, { vm.setNovelTheme(k) })
                            }
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "A-",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable { vm.setNovelFontSize(fontSize - 2) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                        Text(
                            text = "A+",
                            color = MimiColors.PinkSoft,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable { vm.setNovelFontSize(fontSize + 2) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    if (offlineRecordId == null && chapters.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { if (currentChapIdx > 0) currentChapIdx-- },
                                enabled = currentChapIdx > 0
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Prev", tint = Color.White)
                            }
                            Text(
                                text = "Ch ${activeChap?.number ?: (currentChapIdx + 1)} / ${chapters.size}",
                                color = MimiColors.PinkSoft,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            IconButton(
                                onClick = { if (currentChapIdx + 1 < chapters.size) currentChapIdx++ },
                                enabled = currentChapIdx + 1 < chapters.size
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next", tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}
