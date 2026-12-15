package com.mimianime.app.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil3.compose.AsyncImage
import com.mimianime.app.R
import com.mimianime.app.data.model.MediaCategory
import com.mimianime.app.data.model.MediaItem
import com.mimianime.app.ui.theme.MimiColors
import java.io.ByteArrayInputStream

@Composable
fun MimiTopBar(
    title: String = "MimiAnime",
    subtitle: String? = null,
    onSearchClick: (() -> Unit)? = null,
    trailingAction: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(MimiColors.Surface, MimiColors.Background.copy(alpha = 0.92f))
                )
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(R.drawable.mimi_logo),
            contentDescription = "MimiAnime Logo",
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp)),
            contentScale = ContentScale.Crop
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MimiColors.TextPrimary
                )
                Spacer(Modifier.width(6.dp))
                Surface(
                    color = MimiColors.Pink.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, MimiColors.Pink.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "HUB",
                        color = MimiColors.PinkSoft,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailingAction != null) {
            trailingAction()
        }
        if (onSearchClick != null) {
            IconButton(
                onClick = onSearchClick,
                modifier = Modifier
                    .size(40.dp)
                    .background(MimiColors.SurfaceElevated, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search",
                    tint = MimiColors.PinkSoft
                )
            }
        }
    }
}

@Composable
fun CategoryChipRow(
    selected: MediaCategory?,
    includeAll: Boolean = true,
    onSelect: (MediaCategory?) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (includeAll) {
            item {
                NeonFilterChip(
                    label = "All",
                    selected = selected == null,
                    onClick = { onSelect(null) }
                )
            }
        }
        items(MediaCategory.entries) { cat ->
            NeonFilterChip(
                label = cat.label,
                selected = selected == cat,
                onClick = { onSelect(cat) }
            )
        }
    }
}

@Composable
fun NeonFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    accent: Color = MimiColors.Pink
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (selected) accent.copy(alpha = 0.22f) else MimiColors.SurfaceElevated,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) accent else MimiColors.Border
        )
    ) {
        Text(
            text = label,
            color = if (selected) MimiColors.TextPrimary else MimiColors.TextMuted,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
        )
    }
}

@Composable
fun MediaPosterCard(
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeOverride: String? = null
) {
    Card(
        modifier = modifier
            .width(136.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MimiColors.Surface),
        border = BorderStroke(1.dp, MimiColors.Border)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.70f)
                    .background(MimiColors.SurfaceElevated)
            ) {
                AsyncImage(
                    model = item.coverUrl.ifBlank { null },
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                // Gradient bottom scrim
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                            )
                        )
                )
                // Category badge top-left
                Surface(
                    color = categoryBadgeColor(item.category).copy(alpha = 0.88f),
                    shape = RoundedCornerShape(7.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = badgeOverride ?: item.category.badge,
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                // Score top-right
                item.score?.let { sc ->
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(7.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = MimiColors.Gold,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                text = String.format("%.1f", sc),
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                // Episode / Chapter count bottom-left
                item.episodesOrChapters?.let { count ->
                    Text(
                        text = if (item.category.isVideo) "$count EP" else "$count CH",
                        color = MimiColors.PinkSoft,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
                Text(
                    text = item.title,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MimiColors.TextPrimary,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

fun categoryBadgeColor(category: MediaCategory): Color = when (category) {
    MediaCategory.ANIME -> Color(0xFFE11D74)
    MediaCategory.DONGHUA -> Color(0xFF0EA5E9)
    MediaCategory.MANGA -> Color(0xFF9333EA)
    MediaCategory.MANHWA -> Color(0xFF10B981)
    MediaCategory.MANHUA -> Color(0xFFF59E0B)
    MediaCategory.NOVEL -> Color(0xFF6366F1)
    MediaCategory.ASIAN_DRAMA -> Color(0xFFEC4899)
    MediaCategory.MOVIES -> Color(0xFFEF4444)
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(20.dp)
                .background(MimiColors.Pink, RoundedCornerShape(2.dp))
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    fontSize = 11.sp
                )
            }
        }
        if (actionLabel != null && onAction != null) {
            Text(
                text = actionLabel,
                color = MimiColors.PinkSoft,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
fun SpongyBlinkingChibi(
    size: Dp = 80.dp,
    showRing: Boolean = true
) {
    var isBlinking by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        var cycle = 0
        while (true) {
            delay(2300L)
            isBlinking = true
            delay(130L)
            isBlinking = false
            cycle++
            if (cycle % 3 == 0) {
                delay(150L)
                isBlinking = true
                delay(110L)
                isBlinking = false
            }
        }
    }

    val transition = rememberInfiniteTransition(label = "mimi_spongy")

    // Spongy squash-and-stretch anchored at bottom
    val scaleX by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 1400
                1.00f at 0 using FastOutSlowInEasing
                1.08f at 260 using FastOutSlowInEasing   // gentle squish down
                0.95f at 620 using FastOutSlowInEasing   // spring up stretch
                1.02f at 980 using FastOutSlowInEasing   // soft settle bounce
                1.00f at 1400
            }
        ),
        label = "spongy_sx"
    )
    val scaleY by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 1400
                1.00f at 0 using FastOutSlowInEasing
                0.91f at 260 using FastOutSlowInEasing
                1.07f at 620 using FastOutSlowInEasing
                0.98f at 980 using FastOutSlowInEasing
                1.00f at 1400
            }
        ),
        label = "spongy_sy"
    )
    val bobY by transition.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 1400
                2f at 0 using FastOutSlowInEasing
                4f at 260 using FastOutSlowInEasing
                -9f at 620 using FastOutSlowInEasing
                0f at 980 using FastOutSlowInEasing
                2f at 1400
            }
        ),
        label = "spongy_y"
    )
    val tilt by transition.animateFloat(
        initialValue = -2f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "spongy_tilt"
    )
    val ringRotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing)
        ),
        label = "ring_rot"
    )

    Box(
        modifier = Modifier.size(size + 24.dp),
        contentAlignment = Alignment.Center
    ) {
        // Subtle pink/violet glow behind chibi
        Box(
            modifier = Modifier
                .size(size + 16.dp)
                .background(
                    Brush.radialGradient(
                        listOf(
                            MimiColors.Pink.copy(alpha = 0.22f),
                            MimiColors.Violet.copy(alpha = 0.08f),
                            Color.Transparent
                        )
                    ),
                    CircleShape
                )
        )

        if (showRing) {
            Canvas(
                modifier = Modifier
                    .size(size + 14.dp)
                    .graphicsLayer { rotationZ = ringRotation }
            ) {
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(
                            Color.Transparent,
                            MimiColors.Violet.copy(alpha = 0.55f),
                            MimiColors.Pink,
                            MimiColors.PinkSoft
                        )
                    ),
                    startAngle = 0f,
                    sweepAngle = 240f,
                    useCenter = false,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        Image(
            painter = painterResource(
                if (isBlinking) R.drawable.mimi_chibi_blink else R.drawable.mimi_chibi_open
            ),
            contentDescription = "MimiAnime Mascot",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    this.scaleX = scaleX
                    this.scaleY = scaleY
                    this.translationY = bobY
                    this.rotationZ = tilt
                    this.transformOrigin = TransformOrigin(0.5f, 0.92f)
                }
        )
    }
}

@Composable
private fun LoadingDotsWave() {
    val transition = rememberInfiniteTransition(label = "dots_wave")
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val colors = listOf(MimiColors.Pink, MimiColors.PinkSoft, MimiColors.Violet)
        colors.forEachIndexed { idx, col ->
            val offset by transition.animateFloat(
                initialValue = 0f,
                targetValue = 0f,
                animationSpec = infiniteRepeatable(
                    animation = keyframes {
                        durationMillis = 900
                        0f at 0
                        -6f at (180 + idx * 130) using FastOutSlowInEasing
                        0f at (360 + idx * 130) using FastOutSlowInEasing
                        0f at 900
                    }
                ),
                label = "dot_$idx"
            )
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .graphicsLayer { translationY = offset }
                    .background(col, CircleShape)
            )
        }
    }
}

@Composable
fun MascotStateView(
    message: String,
    isLoading: Boolean = false,
    isError: Boolean = false,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (isError) {
            Image(
                painter = painterResource(R.drawable.splash_flustered),
                contentDescription = null,
                modifier = Modifier.size(84.dp),
                contentScale = ContentScale.Fit
            )
        } else {
            SpongyBlinkingChibi(size = 80.dp, showRing = isLoading)
        }
        Spacer(Modifier.height(10.dp))
        if (isLoading) {
            LoadingDotsWave()
            Spacer(Modifier.height(8.dp))
        }
        Text(
            text = message,
            color = MimiColors.TextMuted,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )
        if (onRetry != null) {
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = MimiColors.Pink)
            ) {
                Text("Retry", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private val AD_HOSTS = setOf(
    "doubleclick.net", "googlesyndication.com", "adnxs.com", "popads.net", "popcash.net",
    "exoclick.com", "juicyads.com", "propellerads.com", "hilltopads.net", "clickadu.com",
    "a-ads.com", "trafficjunky.net", "adsterra.com", "effectivegatecpm.com", "highperformanceformat.com",
    "mc.yandex.ru", "googletagmanager.com", "taboola.com", "outbrain.com",
    "llvpn.com", "quge5.com", "histats.com", "onclickalgo.com", "acscdn.com",
    "tsyndicate.com", "realsrv.com", "magsrv.com", "monetag.com", "wpadmngr.com"
)

private const val MIMI_EMBED_REFERER = "https://mimianime.vercel.app/"

private fun buildIframeHtml(embedUrl: String): String {
    val safe = embedUrl.replace("\"", "&quot;")
    return """
        <!DOCTYPE html>
        <html>
        <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
            <style>
                html, body { margin:0; padding:0; width:100%; height:100%; background:#000; overflow:hidden; }
                iframe { border:0; width:100%; height:100%; display:block; }
            </style>
        </head>
        <body>
            <iframe src="$safe" allowfullscreen allow="autoplay; fullscreen; picture-in-picture; encrypted-media" referrerpolicy="origin"></iframe>
        </body>
        </html>
    """.trimIndent()
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AdBlockWebView(
    url: String,
    modifier: Modifier = Modifier,
    isEmbedPlayer: Boolean = false,
    onStreamSniffed: ((String, Map<String, String>) -> Unit)? = null,
    onSubtitleSniffed: ((String) -> Unit)? = null,
    onUrlChanged: ((String) -> Unit)? = null,
    onPageTitle: ((String) -> Unit)? = null
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    allowFileAccess = true
                    mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    setSupportMultipleWindows(false)
                    javaScriptCanOpenWindowsAutomatically = false
                    userAgentString = com.mimianime.app.data.network.HttpClient.USER_AGENT
                }
                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val reqUrl = request?.url?.toString().orEmpty()
                        val host = request?.url?.host?.lowercase().orEmpty()
                        if (AD_HOSTS.any { host == it || host.endsWith(".$it") }) {
                            return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                        }
                        if (onStreamSniffed != null && isMediaStreamUrl(reqUrl)) {
                            val hdrs = request?.requestHeaders ?: emptyMap()
                            post { onStreamSniffed(reqUrl, hdrs) }
                        }
                        if (onSubtitleSniffed != null && isSubtitleUrl(reqUrl)) {
                            post { onSubtitleSniffed(reqUrl) }
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val target = request?.url?.toString().orEmpty()
                        val host = request?.url?.host?.lowercase().orEmpty()
                        if (AD_HOSTS.any { host == it || host.endsWith(".$it") }) return true
                        if (isEmbedPlayer && request?.isForMainFrame == true) {
                            // Block pop-under redirects out of the embedded player
                            return true
                        }
                        onUrlChanged?.invoke(target)
                        return false
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        super.onPageStarted(view, url, favicon)
                        if (url != null && !url.startsWith("about:") && url != MIMI_EMBED_REFERER) {
                            onUrlChanged?.invoke(url)
                        }
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        view?.title?.let { onPageTitle?.invoke(it) }
                    }
                }
                tag = url
                if (isEmbedPlayer) {
                    loadDataWithBaseURL(MIMI_EMBED_REFERER, buildIframeHtml(url), "text/html", "utf-8", null)
                } else {
                    loadUrl(url)
                }
            }
        },
        update = { wv ->
            if (wv.tag != url) {
                wv.tag = url
                if (isEmbedPlayer) {
                    wv.loadDataWithBaseURL(MIMI_EMBED_REFERER, buildIframeHtml(url), "text/html", "utf-8", null)
                } else {
                    wv.loadUrl(url)
                }
            }
        }
    )
}

private fun isMediaStreamUrl(url: String): Boolean {
    val low = url.lowercase()
    return (low.contains(".m3u8") || low.contains(".mp4")) &&
        !low.contains("thumb") &&
        !low.contains("preview") &&
        !low.contains("blank.mp4")
}

private fun isSubtitleUrl(url: String): Boolean {
    val low = url.lowercase().substringBefore('?')
    return low.endsWith(".vtt") || low.endsWith(".srt") || url.lowercase().contains("/proxy/subtitle")
}
