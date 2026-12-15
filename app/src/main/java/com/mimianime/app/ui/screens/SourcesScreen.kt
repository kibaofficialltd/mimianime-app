package com.mimianime.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.mimianime.app.ui.MimiViewModel
import com.mimianime.app.ui.components.MascotStateView
import com.mimianime.app.ui.components.MimiTopBar
import com.mimianime.app.ui.components.NeonFilterChip
import com.mimianime.app.ui.theme.MimiColors

private val EM_TYPES = listOf(
    "all" to "All",
    "anime" to "Anime",
    "donghua" to "Donghua",
    "manga" to "Manga",
    "manhwa" to "Manhwa",
    "novel" to "Novel",
    "drama" to "Asian Drama",
    "download" to "Download",
    "apps" to "Apps"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SourcesScreen(
    vm: MimiViewModel,
    onOpenUrl: (url: String, title: String) -> Unit
) {
    val state by vm.sourcesState.collectAsState()
    val showAdult by vm.showAdult.collectAsState()

    LaunchedEffect(Unit) {
        if (state.entries.isEmpty() && !state.isLoading) {
            vm.loadEverythingMoe(force = false)
        }
    }

    val filtered = remember(state.entries, state.selectedType, state.query, showAdult) {
        state.entries.filter { entry ->
            val adultBlocked = !showAdult && (
                entry.type.contains("hentai", true) ||
                    entry.tags.contains("18+", true) ||
                    entry.title.contains("hentai", true)
                )
            if (adultBlocked) return@filter false

            val typeOk = state.selectedType == "all" || entry.type.equals(state.selectedType, true)
            val q = state.query.trim()
            val qOk = q.isBlank() ||
                entry.title.contains(q, true) ||
                entry.link.contains(q, true) ||
                entry.type.contains(q, true)
            typeOk && qOk
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MimiColors.Background)
    ) {
        MimiTopBar(
            title = "EverythingMoe Index",
            subtitle = "Curated sites with ad-block & stream sniffer",
            trailingAction = {
                IconButton(onClick = { vm.loadEverythingMoe(force = true) }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = MimiColors.TextMuted)
                }
            }
        )

        OutlinedTextField(
            value = state.query,
            onValueChange = { vm.updateEverythingMoeQuery(it) },
            placeholder = { Text("Filter sites (e.g. Miruro, MangaDex, KissKh, Novel)...", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = MimiColors.PinkSoft) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MimiColors.Pink,
                unfocusedBorderColor = MimiColors.Border,
                focusedContainerColor = MimiColors.Surface,
                unfocusedContainerColor = MimiColors.Surface
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(EM_TYPES) { (key, label) ->
                NeonFilterChip(
                    label = label,
                    selected = state.selectedType == key,
                    onClick = { vm.selectEverythingMoeType(key) }
                )
            }
        }

        if (state.isLoading && state.entries.isEmpty()) {
            MascotStateView("Loading EverythingMoe index...", isLoading = true, modifier = Modifier.weight(1f))
        } else if (state.error != null && state.entries.isEmpty()) {
            MascotStateView(
                message = state.error ?: "Failed to load EverythingMoe",
                isError = true,
                onRetry = { vm.loadEverythingMoe(force = true) },
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(filtered.take(150), key = { "${it.type}_${it.id}_${it.link}" }) { entry ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenUrl(entry.link, entry.title) },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MimiColors.Surface),
                        border = BorderStroke(1.dp, MimiColors.Border)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AsyncImage(
                                    model = entry.iconUrl.ifBlank { null },
                                    contentDescription = entry.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MimiColors.SurfaceElevated)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = entry.title,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (entry.rank.isNotBlank()) {
                                            Spacer(Modifier.width(8.dp))
                                            Surface(
                                                color = MimiColors.Pink.copy(alpha = 0.20f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = "#${entry.rank}",
                                                    color = MimiColors.PinkSoft,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = entry.link,
                                        color = MimiColors.Cyan,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Open",
                                    tint = MimiColors.PinkSoft,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            if (entry.positives.isNotEmpty() || entry.negatives.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    entry.positives.take(3).forEach { pos ->
                                        Surface(
                                            color = MimiColors.Green.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "+ $pos",
                                                color = MimiColors.Green,
                                                fontSize = 11.sp,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    entry.negatives.take(2).forEach { neg ->
                                        Surface(
                                            color = MimiColors.Red.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "- $neg",
                                                color = MimiColors.Red,
                                                fontSize = 11.sp,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (entry.mirrors.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    entry.mirrors.take(3).forEach { (lbl, mUrl) ->
                                        Surface(
                                            onClick = { onOpenUrl(mUrl, "${entry.title} ($lbl)") },
                                            color = MimiColors.SurfaceElevated,
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, MimiColors.Border)
                                        ) {
                                            Text(
                                                text = lbl,
                                                color = MimiColors.TextPrimary,
                                                fontSize = 11.sp,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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
    }
}
