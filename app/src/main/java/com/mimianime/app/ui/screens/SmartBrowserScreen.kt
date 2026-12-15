package com.mimianime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mimianime.app.data.download.DownloadEngine
import com.mimianime.app.data.model.MediaCategory
import com.mimianime.app.data.model.MediaItem
import com.mimianime.app.data.model.SourceProvider
import com.mimianime.app.ui.components.AdBlockWebView
import com.mimianime.app.ui.theme.MimiColors

@Composable
fun SmartBrowserScreen(
    initialUrl: String,
    title: String,
    isAnilistOAuth: Boolean = false,
    onAnilistTokenCaptured: (String) -> Unit = {},
    onPlaySniffedStream: (streamUrl: String, title: String) -> Unit = { _, _ -> },
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var pageTitle by remember { mutableStateOf(title) }
    var sniffedUrl by remember { mutableStateOf<String?>(null) }
    var sniffedHeaders by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var downloadQueuedToast by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MimiColors.Background)
    ) {
        Surface(color = MimiColors.Surface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pageTitle.ifBlank { "MimiAnime Browser" },
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = currentUrl,
                        color = MimiColors.TextMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AdBlockWebView(
                url = initialUrl,
                modifier = Modifier.fillMaxSize(),
                onUrlChanged = { newUrl ->
                    currentUrl = newUrl
                    if (isAnilistOAuth && newUrl.contains("access_token=")) {
                        val token = newUrl.substringAfter("access_token=").substringBefore("&")
                        if (token.isNotBlank()) {
                            onAnilistTokenCaptured(token)
                            onBack()
                        }
                    }
                },
                onPageTitle = { t -> if (t.isNotBlank()) pageTitle = t },
                onStreamSniffed = { streamUrl, hdrs ->
                    sniffedUrl = streamUrl
                    sniffedHeaders = hdrs
                }
            )

            sniffedUrl?.let { sUrl ->
                Surface(
                    color = MimiColors.SurfaceElevated.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(16.dp),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(14.dp)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (downloadQueuedToast) "Download started!" else "Stream Detected!",
                                color = MimiColors.PinkSoft,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = sUrl,
                                color = MimiColors.TextMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = { onPlaySniffedStream(sUrl, pageTitle) },
                            colors = ButtonDefaults.buttonColors(containerColor = MimiColors.Pink),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Play", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Button(
                            onClick = {
                                DownloadEngine.enqueueVideoDownload(
                                    context = context,
                                    item = MediaItem(
                                        id = "web_${sUrl.hashCode()}",
                                        title = pageTitle,
                                        category = MediaCategory.ANIME,
                                        source = SourceProvider.LOCAL
                                    ),
                                    episodeTitle = pageTitle,
                                    streamUrl = sUrl,
                                    headers = sniffedHeaders
                                )
                                downloadQueuedToast = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MimiColors.Violet),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Download, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}
