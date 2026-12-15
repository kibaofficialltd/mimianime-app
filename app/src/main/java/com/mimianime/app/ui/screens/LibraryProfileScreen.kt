package com.mimianime.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.mimianime.app.data.model.LibraryStatus
import com.mimianime.app.data.model.MediaItem
import com.mimianime.app.data.source.AniListApi
import com.mimianime.app.ui.MimiViewModel
import com.mimianime.app.ui.components.MascotStateView
import com.mimianime.app.ui.components.MediaPosterCard
import com.mimianime.app.ui.components.MimiTopBar
import com.mimianime.app.ui.components.NeonFilterChip
import com.mimianime.app.ui.theme.MimiColors

private const val WHATSAPP_COMMUNITY_URL = "https://chat.whatsapp.com/F2xx3ceRh3AGJi1o9QzQLI"

@Composable
fun LibraryProfileScreen(
    vm: MimiViewModel,
    onOpenDetail: (MediaItem) -> Unit,
    onOpenOAuthLogin: () -> Unit
) {
    val library by vm.library.collectAsState()
    val anilistUser by vm.anilistUser.collectAsState()
    val showAdult by vm.showAdult.collectAsState()
    val preferredAudio by vm.preferredAudio.collectAsState()
    val webtoonMode by vm.webtoonMode.collectAsState()
    val dataSaver by vm.dataSaverMode.collectAsState()
    val mimiPetEnabled by vm.mimiPetEnabled.collectAsState()
    val context = LocalContext.current

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var statusFilter by remember { mutableStateOf<LibraryStatus?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MimiColors.Background)
    ) {
        MimiTopBar(title = "Library & Profile", subtitle = "Watchlist • AniList Sync • Settings")

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MimiColors.Surface,
            contentColor = MimiColors.Pink,
            indicator = { pos ->
                SecondaryIndicator(Modifier.tabIndicatorOffset(pos[selectedTab]), color = MimiColors.Pink)
            }
        ) {
            listOf("Watchlist", "Profile & Settings").forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = {
                        Text(
                            label,
                            fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium,
                            color = if (selectedTab == idx) MimiColors.PinkSoft else MimiColors.TextMuted
                        )
                    }
                )
            }
        }

        if (selectedTab == 0) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    NeonFilterChip("All (${library.size})", statusFilter == null, { statusFilter = null })
                }
                items(LibraryStatus.entries) { st ->
                    val count = library.count { it.status == st }
                    NeonFilterChip(
                        label = "${st.label} ($count)",
                        selected = statusFilter == st,
                        onClick = { statusFilter = st }
                    )
                }
            }

            val itemsList = remember(library, statusFilter) {
                if (statusFilter == null) library else library.filter { it.status == statusFilter }
            }

            if (itemsList.isEmpty()) {
                MascotStateView(
                    message = "Your watchlist is empty. Tap 'Save' on any title to track it here!",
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
                    items(itemsList, key = { it.key }) { entry ->
                        MediaPosterCard(
                            item = entry.item,
                            badgeOverride = entry.status.name.take(5),
                            onClick = { onOpenDetail(entry.item) }
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MimiColors.Surface),
                        border = BorderStroke(1.dp, MimiColors.Pink.copy(alpha = 0.35f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            if (anilistUser != null) {
                                val u = anilistUser!!
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AsyncImage(
                                        model = u.avatarUrl.ifBlank { null },
                                        contentDescription = u.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(58.dp)
                                            .clip(CircleShape)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(u.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                        Text(
                                            "${u.animeCount} Anime • ${u.episodesWatched} Eps • ${u.mangaCount} Manga",
                                            color = MimiColors.PinkSoft,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { vm.syncAnilistLists() },
                                        colors = ButtonDefaults.buttonColors(containerColor = MimiColors.Pink),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Sync, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Sync Lists", color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = { vm.logoutAnilist() },
                                        border = BorderStroke(1.dp, MimiColors.Border)
                                    ) {
                                        Text("Logout", color = MimiColors.TextMuted)
                                    }
                                }
                            } else {
                                Text("AniList Account", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Connect your AniList account (Client #${AniListApi.CLIENT_ID}) to sync anime, manga & novels.",
                                    color = MimiColors.TextMuted,
                                    fontSize = 12.sp
                                )
                                Spacer(Modifier.height(10.dp))
                                Button(
                                    onClick = onOpenOAuthLogin,
                                    colors = ButtonDefaults.buttonColors(containerColor = MimiColors.Pink),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Login with AniList", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                item {
                    SettingToggleCard(
                        title = "Mimi Screen Pet",
                        subtitle = "Floating chibi Mimi with expressions & tips (auto-hides while watching/reading).",
                        checked = mimiPetEnabled,
                        onCheckedChange = { vm.setMimiPetEnabled(it) }
                    )
                }

                item {
                    OutlinedButton(
                        onClick = { vm.startTutorial() },
                        border = BorderStroke(1.dp, MimiColors.Pink.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Replay Mimi's App Guide Tutorial", color = MimiColors.PinkSoft, fontWeight = FontWeight.Bold)
                    }
                }

                item {
                    SettingToggleCard(
                        title = "Data Saver Mode",
                        subtitle = "Reduces mobile data by ~75% (compressed MangaDex scans & 720p max video).",
                        checked = dataSaver,
                        onCheckedChange = { vm.setDataSaverMode(it) }
                    )
                }

                item {
                    SettingToggleCard(
                        title = "Show 18+ / Adult Content",
                        subtitle = "Hidden by default. Toggle to include mature anime, manga & sites.",
                        checked = showAdult,
                        onCheckedChange = { vm.toggleAdult(it) }
                    )
                }

                item {
                    SettingToggleCard(
                        title = "Webtoon Vertical Scroll Mode",
                        subtitle = "Continuous vertical scrolling for Manga, Manhwa & Manhua.",
                        checked = webtoonMode,
                        onCheckedChange = { vm.setWebtoonMode(it) }
                    )
                }

                item {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MimiColors.Surface),
                        border = BorderStroke(1.dp, MimiColors.Border)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("Default Anime Audio", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                NeonFilterChip("Sub (Japanese)", preferredAudio == "sub", { vm.setPreferredAudio("sub") })
                                NeonFilterChip("Dub (English)", preferredAudio == "dub", { vm.setPreferredAudio("dub") })
                            }
                        }
                    }
                }

                item {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MimiColors.Surface),
                        border = BorderStroke(1.dp, Color(0xFF25D366).copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("MimiAnime Community", color = Color.White, fontWeight = FontWeight.Bold)
                                Text("Join our official WhatsApp community", color = MimiColors.TextMuted, fontSize = 12.sp)
                            }
                            Button(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(WHATSAPP_COMMUNITY_URL)))
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366))
                            ) {
                                Text("Join", color = Color.Black, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingToggleCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MimiColors.Surface),
        border = BorderStroke(1.dp, MimiColors.Border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Spacer(Modifier.height(2.dp))
                Text(subtitle, color = MimiColors.TextMuted, fontSize = 12.sp)
            }
            Spacer(Modifier.width(10.dp))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = MimiColors.Pink
                )
            )
        }
    }
}
