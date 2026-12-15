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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.mimianime.app.data.model.DownloadKind
import com.mimianime.app.data.model.DownloadRecord
import com.mimianime.app.data.model.DownloadStatus
import com.mimianime.app.ui.MimiViewModel
import com.mimianime.app.ui.components.MascotStateView
import com.mimianime.app.ui.components.MimiTopBar
import com.mimianime.app.ui.components.NeonFilterChip
import com.mimianime.app.ui.theme.MimiColors

@Composable
fun DownloadsScreen(
    vm: MimiViewModel,
    onOpenOffline: (DownloadRecord) -> Unit
) {
    val downloads by vm.downloads.collectAsState()
    var filter by remember { mutableStateOf<DownloadKind?>(null) }

    val filtered = remember(downloads, filter) {
        if (filter == null) downloads else downloads.filter { it.kind == filter }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MimiColors.Background)
    ) {
        MimiTopBar(
            title = "Offline Vault",
            subtitle = "Saved to Downloads/MimiAnime for offline playback & reading"
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                NeonFilterChip("All (${downloads.size})", filter == null, { filter = null })
            }
            item {
                NeonFilterChip(
                    "Videos",
                    filter == DownloadKind.VIDEO,
                    { filter = DownloadKind.VIDEO }
                )
            }
            item {
                NeonFilterChip(
                    "Manga/Manhwa",
                    filter == DownloadKind.MANGA_CHAPTER,
                    { filter = DownloadKind.MANGA_CHAPTER }
                )
            }
            item {
                NeonFilterChip(
                    "Novels",
                    filter == DownloadKind.NOVEL_CHAPTER,
                    { filter = DownloadKind.NOVEL_CHAPTER }
                )
            }
        }

        if (filtered.isEmpty()) {
            MascotStateView(
                message = "No downloads yet. Tap the download icon on any episode, manga chapter, or novel chapter!",
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(filtered, key = { it.id }) { rec ->
                    DownloadCard(
                        record = rec,
                        onOpen = {
                            if (rec.status == DownloadStatus.COMPLETED) onOpenOffline(rec)
                        },
                        onCancel = { vm.cancelDownload(rec.id) },
                        onDelete = { vm.deleteDownload(rec.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadCard(
    record: DownloadRecord,
    onOpen: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = record.status == DownloadStatus.COMPLETED, onClick = onOpen),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MimiColors.Surface),
        border = BorderStroke(
            1.dp,
            if (record.status == DownloadStatus.COMPLETED) MimiColors.Pink.copy(alpha = 0.35f)
            else MimiColors.Border
        )
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = record.coverUrl.ifBlank { null },
                contentDescription = record.mediaTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 56.dp, height = 78.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MimiColors.SurfaceElevated)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.mediaTitle,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = record.itemTitle,
                    color = MimiColors.PinkSoft,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))

                when (record.status) {
                    DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> {
                        LinearProgressIndicator(
                            progress = { record.progressPercent / 100f },
                            color = MimiColors.Pink,
                            trackColor = MimiColors.SurfaceElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "${record.progressPercent}% • ${formatBytes(record.bytesDownloaded)}",
                            color = MimiColors.TextMuted,
                            fontSize = 11.sp
                        )
                    }
                    DownloadStatus.COMPLETED -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = MimiColors.Green.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "OFFLINE READY • ${formatBytes(record.totalBytes)}",
                                    color = MimiColors.Green,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (record.publicDisplayPath.isNotBlank()) {
                            Text(
                                text = record.publicDisplayPath,
                                color = MimiColors.TextMuted,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                        Text(
                            text = record.errorMessage.ifBlank { record.status.name },
                            color = MimiColors.Red,
                            fontSize = 11.sp,
                            maxLines = 2
                        )
                    }
                }
            }

            when (record.status) {
                DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Default.Close, contentDescription = "Cancel", tint = MimiColors.Red)
                    }
                }
                DownloadStatus.COMPLETED -> {
                    IconButton(onClick = onOpen) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Open", tint = MimiColors.PinkSoft)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MimiColors.TextMuted)
                    }
                }
                else -> {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MimiColors.TextMuted)
                    }
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_048_576L -> String.format("%.1f MB", bytes / 1_048_576.0)
    bytes >= 1024L -> "${bytes / 1024L} KB"
    else -> "$bytes B"
}
