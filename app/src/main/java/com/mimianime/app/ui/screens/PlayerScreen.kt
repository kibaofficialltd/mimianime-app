package com.mimianime.app.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.net.Uri
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ClosedCaptionOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.style.TextAlign
import androidx.media3.common.text.CueGroup
import com.mimianime.app.data.model.VttCue
import com.mimianime.app.data.model.VttParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.media3.ui.PlayerView
import com.mimianime.app.data.download.DownloadEngine
import com.mimianime.app.data.model.MediaCategory
import com.mimianime.app.data.model.SkipInterval
import com.mimianime.app.data.model.SourceProvider
import com.mimianime.app.data.model.VideoStreamResult
import com.mimianime.app.data.network.HttpClient
import com.mimianime.app.data.repository.MimiRepository
import com.mimianime.app.ui.MimiViewModel
import com.mimianime.app.ui.components.AdBlockWebView
import com.mimianime.app.ui.components.NeonFilterChip
import com.mimianime.app.ui.components.SpongyBlinkingChibi
import com.mimianime.app.ui.theme.MimiColors
import kotlinx.coroutines.delay
import java.io.File

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    vm: MimiViewModel,
    initialEpisodeIndex: Int,
    offlineRecordId: String? = null,
    directStreamUrl: String? = null,
    directStreamTitle: String? = null,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val detail by vm.activeDetail.collectAsState()
    val preferredAudio by vm.preferredAudio.collectAsState()
    val dataSaver by vm.dataSaverMode.collectAsState()

    var currentEpisodeIdx by remember { mutableIntStateOf(initialEpisodeIndex) }
    var audioTrack by remember { mutableStateOf(preferredAudio) }
    var selectedServerId by remember { mutableStateOf("") }
    var maxVideoHeight by remember { mutableIntStateOf(if (dataSaver) 720 else Int.MAX_VALUE) }
    var isLoadingStream by remember { mutableStateOf(true) }
    var streamResult by remember { mutableStateOf<VideoStreamResult?>(null) }
    var sniffedStreamUrl by remember { mutableStateOf<String?>(null) }
    var sniffedHeaders by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var sniffedSubtitles by remember { mutableStateOf<List<com.mimianime.app.data.model.SubtitleTrack>>(emptyList()) }
    var skipInterval by remember { mutableStateOf<SkipInterval?>(null) }
    var streamError by remember { mutableStateOf<String?>(null) }

    var isFullscreen by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(true) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var downloadFeedback by remember { mutableStateOf(false) }

    var ccEnabled by remember { mutableStateOf(true) }
    var showCcDialog by remember { mutableStateOf(false) }
    var selectedSubIndex by remember { mutableIntStateOf(-1) }
    var vttCues by remember { mutableStateOf<List<VttCue>>(emptyList()) }
    var exoCueText by remember { mutableStateOf("") }
    var selectedTextTrackKey by remember { mutableStateOf<String?>(null) }
    var availableTextTracks by remember { mutableStateOf<List<Triple<String, String, Tracks.Group?>>>(emptyList()) }

    val offlineRecord = remember(offlineRecordId) {
        offlineRecordId?.let { vm.store.getDownload(it) }
    }

    val activeDetail = detail
    val episodes = activeDetail?.episodes.orEmpty()
    val currentEp = episodes.getOrNull(currentEpisodeIdx)

    // Restore orientation & system bars on exit
    DisposableEffect(isFullscreen) {
        if (activity != null) {
            val win = activity.window
            val ctrl = WindowCompat.getInsetsController(win, win.decorView)
            if (isFullscreen) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                ctrl.hide(WindowInsetsCompat.Type.systemBars())
                ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                ctrl.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            if (activity != null) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val win = activity.window
                WindowCompat.getInsetsController(win, win.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Resolve stream whenever episode, server, or track changes
    LaunchedEffect(currentEpisodeIdx, selectedServerId, audioTrack, offlineRecordId, directStreamUrl) {
        sniffedStreamUrl = null
        sniffedSubtitles = emptyList()
        streamError = null
        skipInterval = null
        downloadFeedback = false

        if (offlineRecord != null && offlineRecord.localPath.isNotBlank()) {
            val file = File(offlineRecord.localPath)
            val subs = if (offlineRecord.subtitlePath.isNotBlank()) {
                listOf(
                    com.mimianime.app.data.model.SubtitleTrack(
                        lang = "en",
                        label = "Offline Sub",
                        url = Uri.fromFile(File(offlineRecord.subtitlePath)).toString(),
                        isDefault = true
                    )
                )
            } else emptyList()
            streamResult = VideoStreamResult(
                streamUrl = Uri.fromFile(file).toString(),
                downloadUrl = "",
                isHls = false,
                isIframeOnly = false,
                serverLabel = "Offline Vault",
                subtitles = subs
            )
            isLoadingStream = false
            return@LaunchedEffect
        }

        if (!directStreamUrl.isNullOrBlank()) {
            streamResult = VideoStreamResult(
                streamUrl = directStreamUrl,
                downloadUrl = directStreamUrl,
                isHls = directStreamUrl.contains(".m3u8"),
                isIframeOnly = false,
                serverLabel = "Sniffed Native Stream"
            )
            isLoadingStream = false
            return@LaunchedEffect
        }

        val d = activeDetail
        val ep = currentEp
        if (d == null || ep == null) {
            isLoadingStream = false
            streamError = "Episode info unavailable."
            return@LaunchedEffect
        }

        isLoadingStream = true
        vm.store.recordHistory(d.item, "Ep ${ep.number.toInt()}")

        runCatching {
            MimiRepository.resolveEpisodeStream(d, ep, selectedServerId, audioTrack)
        }.onSuccess { res ->
            streamResult = res
            if (res.streamUrl.isBlank() && res.embedUrl.isBlank()) {
                streamError = "No playable stream returned by this server. Try switching servers."
            }
        }.onFailure { err ->
            streamError = err.message ?: "Failed to resolve stream"
        }

        skipInterval = MimiRepository.fetchSkipTimes(d.item.malId, ep.number.toInt())
        isLoadingStream = false
    }

    val effectiveNativeUrl = sniffedStreamUrl ?: streamResult?.streamUrl?.takeIf { it.isNotBlank() }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build()
    }

    val allSubtitles = remember(streamResult?.subtitles, sniffedSubtitles) {
        (streamResult?.subtitles.orEmpty() + sniffedSubtitles).distinctBy { it.url }
    }

    // Auto-select best English/default subtitle index when stream or sniffed subtitles load
    LaunchedEffect(allSubtitles) {
        if (selectedSubIndex < 0 || selectedSubIndex >= allSubtitles.size) {
            selectedSubIndex = VttParser.pickBestDefaultIndex(allSubtitles)
        }
        if (allSubtitles.isEmpty()) {
            vttCues = emptyList()
            exoCueText = ""
        }
    }

    // Fetch & parse selected VTT/SRT subtitle file cleanly
    LaunchedEffect(allSubtitles, selectedSubIndex, ccEnabled) {
        if (!ccEnabled) return@LaunchedEffect
        val sub = allSubtitles.getOrNull(selectedSubIndex) ?: return@LaunchedEffect
        val hdrs = if (sniffedStreamUrl != null) sniffedHeaders else (streamResult?.headers ?: emptyMap())
        val parsed = runCatching {
            withContext(Dispatchers.IO) {
                val text = if (sub.url.startsWith("file://")) {
                    File(Uri.parse(sub.url).path.orEmpty()).readText()
                } else {
                    HttpClient.getText(sub.url, hdrs)
                }
                VttParser.parse(text)
            }
        }.getOrDefault(emptyList())
        vttCues = parsed
    }

    LaunchedEffect(maxVideoHeight, ccEnabled, selectedTextTrackKey, availableTextTracks) {
        val builder = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setMaxVideoSize(Int.MAX_VALUE, maxVideoHeight)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !ccEnabled)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)

        if (ccEnabled && vttCues.isEmpty()) {
            val chosen = availableTextTracks.firstOrNull { it.first == selectedTextTrackKey }
                ?: availableTextTracks.firstOrNull {
                    (it.second.contains("eng", true) || it.first.startsWith("en", true)) &&
                        !it.second.contains("signs", true)
                }
                ?: availableTextTracks.firstOrNull()
            val grp = chosen?.third
            if (grp != null) {
                val trackIdx = (0 until grp.length).firstOrNull { idx ->
                    val fmt = grp.getTrackFormat(idx)
                    val key = "${fmt.language.orEmpty()}:${fmt.label.orEmpty()}:${grp.mediaTrackGroup.id}"
                    key == chosen.first
                } ?: 0
                builder.addOverride(TrackSelectionOverride(grp.mediaTrackGroup, trackIdx))
            } else {
                builder.setPreferredTextLanguage("en")
            }
        }
        exoPlayer.trackSelectionParameters = builder.build()
    }

    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onCues(cueGroup: CueGroup) {
                exoCueText = cueGroup.cues
                    .mapNotNull { it.text?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                    .joinToString("\n")
            }

            override fun onTracksChanged(tracks: Tracks) {
                val found = mutableListOf<Triple<String, String, Tracks.Group?>>()
                for (grp in tracks.groups) {
                    if (grp.type == C.TRACK_TYPE_TEXT) {
                        for (i in 0 until grp.length) {
                            val fmt = grp.getTrackFormat(i)
                            val lang = fmt.language.orEmpty()
                            val lbl = fmt.label?.takeIf { it.isNotBlank() }
                                ?: lang.uppercase().ifBlank { "Subtitle ${found.size + 1}" }
                            val key = "${lang}:${fmt.label.orEmpty()}:${grp.mediaTrackGroup.id}"
                            if (found.none { it.first == key }) {
                                found.add(Triple(key, lbl, grp))
                            }
                        }
                    }
                }
                availableTextTracks = found
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                if (sniffedStreamUrl != null) {
                    sniffedStreamUrl = null
                    return
                }
                // Automatic fallback to MegaPlay embed if native HLS stream errors out
                val alId = activeDetail?.item?.anilistId
                if (offlineRecord == null && alId != null && selectedServerId != "megaplay") {
                    sniffedStreamUrl = null
                    selectedServerId = "megaplay"
                } else {
                    streamError = "Playback error (${error.errorCodeName}). Try switching servers."
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Load MediaItem into ExoPlayer when native stream URL changes
    LaunchedEffect(effectiveNativeUrl, streamResult?.headers, streamResult?.subtitles) {
        val url = effectiveNativeUrl ?: return@LaunchedEffect
        val hdrs = if (sniffedStreamUrl != null) sniffedHeaders else (streamResult?.headers ?: emptyMap())
        val httpFactory = OkHttpDataSource.Factory(HttpClient.client)
            .setUserAgent(HttpClient.USER_AGENT)
            .apply {
                if (hdrs.isNotEmpty()) setDefaultRequestProperties(hdrs)
            }
        val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)
        exoPlayer.setMediaSource(
            DefaultMediaSourceFactory(dataSourceFactory).createMediaSource(
                MediaItem.Builder().apply {
                    setUri(url)
                    if (url.contains(".m3u8", ignoreCase = true) || url.contains("/proxy/hls", ignoreCase = true)) {
                        setMimeType(MimeTypes.APPLICATION_M3U8)
                    }
                    // Keep media item pure HLS/MP4; VTT subtitles are rendered cleanly via VttParser overlay
                }.build()
            )
        )
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    LaunchedEffect(exoPlayer, effectiveNativeUrl) {
        while (true) {
            currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            delay(120L)
        }
    }

    val titleHeader = when {
        offlineRecord != null -> "${offlineRecord.mediaTitle} — ${offlineRecord.itemTitle}"
        !directStreamTitle.isNullOrBlank() -> directStreamTitle
        activeDetail != null && currentEp != null -> "${activeDetail.item.title} • Ep ${currentEp.number.toInt()}"
        else -> "MimiAnime Player"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Video Viewport
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isFullscreen) Modifier.weight(1f) else Modifier.aspectRatio(16f / 9f))
                .background(Color.Black)
        ) {
            if (isLoadingStream) {
                Box(modifier = Modifier.align(Alignment.Center)) {
                    SpongyBlinkingChibi(size = 64.dp, showRing = true)
                }
            } else if (effectiveNativeUrl != null) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { showControls = !showControls },
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            player = exoPlayer
                            this.resizeMode = resizeMode
                            subtitleView?.visibility = android.view.View.GONE
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    update = { pv ->
                        pv.resizeMode = resizeMode
                    }
                )

                // Crisp Compose Subtitle Overlay (VTT + ExoPlayer onCues fallback)
                val activeCaption = remember(ccEnabled, vttCues, currentPosMs, exoCueText) {
                    if (!ccEnabled) ""
                    else if (vttCues.isNotEmpty()) VttParser.activeTextAt(vttCues, currentPosMs)
                    else exoCueText
                }
                if (activeCaption.isNotBlank()) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.74f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(
                                start = 18.dp,
                                end = 18.dp,
                                bottom = if (showControls) 56.dp else 16.dp
                            )
                    ) {
                        Text(
                            text = activeCaption,
                            color = Color.White,
                            fontSize = if (isFullscreen) 17.sp else 13.5.sp,
                            lineHeight = if (isFullscreen) 23.sp else 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }

                // AniSkip Intro Button
                val sk = skipInterval
                val posSec = currentPosMs / 1000.0
                if (sk != null && posSec >= sk.startSeconds && posSec < sk.endSeconds) {
                    Button(
                        onClick = { exoPlayer.seekTo((sk.endSeconds * 1000).toLong()) },
                        colors = ButtonDefaults.buttonColors(containerColor = MimiColors.Pink),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = 58.dp)
                    ) {
                        Text("Skip Intro", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                // Custom MimiAnime Controls Overlay
                if (showControls) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp)
                                .align(Alignment.TopCenter),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = {
                                if (isFullscreen) isFullscreen = false else onBack()
                            }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
                            }
                            Text(
                                text = titleHeader,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { showCcDialog = true }) {
                                Icon(
                                    imageVector = if (ccEnabled) Icons.Default.ClosedCaption else Icons.Default.ClosedCaptionOff,
                                    contentDescription = "Subtitles (CC)",
                                    tint = if (ccEnabled) MimiColors.PinkSoft else Color.White
                                )
                            }
                            IconButton(onClick = {
                                playbackSpeed = when (playbackSpeed) {
                                    1f -> 1.25f
                                    1.25f -> 1.5f
                                    1.5f -> 2f
                                    else -> 1f
                                }
                                exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
                            }) {
                                Text("${playbackSpeed}x", color = MimiColors.PinkSoft, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            IconButton(onClick = {
                                resizeMode = if (resizeMode == AspectRatioFrameLayout.RESIZE_MODE_FIT) {
                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                } else AspectRatioFrameLayout.RESIZE_MODE_FIT
                            }) {
                                Icon(Icons.Default.AspectRatio, "Aspect", tint = Color.White)
                            }
                        }

                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (currentEpisodeIdx > 0) {
                                IconButton(onClick = { currentEpisodeIdx-- }) {
                                    Icon(Icons.Default.SkipPrevious, "Prev", tint = Color.White, modifier = Modifier.size(32.dp))
                                }
                            }
                            IconButton(onClick = { exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)) }) {
                                Icon(Icons.Default.FastRewind, "-10s", tint = Color.White, modifier = Modifier.size(32.dp))
                            }
                            IconButton(
                                onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                                modifier = Modifier
                                    .size(56.dp)
                                    .background(MimiColors.Pink, CircleShape)
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Play/Pause",
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                            IconButton(onClick = { exoPlayer.seekTo(exoPlayer.currentPosition + 10_000L) }) {
                                Icon(Icons.Default.FastForward, "+10s", tint = Color.White, modifier = Modifier.size(32.dp))
                            }
                            if (currentEpisodeIdx + 1 < episodes.size) {
                                IconButton(onClick = { currentEpisodeIdx++ }) {
                                    Icon(Icons.Default.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(32.dp))
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(formatMs(currentPosMs), color = Color.White, fontSize = 11.sp)
                            Slider(
                                value = if (durationMs > 0) currentPosMs.toFloat() / durationMs.toFloat() else 0f,
                                onValueChange = { frac ->
                                    if (durationMs > 0) exoPlayer.seekTo((frac * durationMs).toLong())
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = MimiColors.Pink,
                                    activeTrackColor = MimiColors.Pink
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 8.dp)
                            )
                            Text(formatMs(durationMs), color = Color.White, fontSize = 11.sp)
                            IconButton(onClick = { isFullscreen = !isFullscreen }) {
                                Icon(
                                    imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                    contentDescription = "Fullscreen",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }
            } else if (!streamResult?.embedUrl.isNullOrBlank()) {
                val embed = streamResult!!.embedUrl
                AdBlockWebView(
                    url = embed,
                    modifier = Modifier.fillMaxSize(),
                    isEmbedPlayer = true,
                    onStreamSniffed = { sUrl, hdrs ->
                        sniffedStreamUrl = sUrl
                        sniffedHeaders = hdrs
                    },
                    onSubtitleSniffed = { subUrl ->
                        if (sniffedSubtitles.none { it.url == subUrl }) {
                            val label = "Captured Sub ${sniffedSubtitles.size + 1}"
                            sniffedSubtitles = sniffedSubtitles + com.mimianime.app.data.model.SubtitleTrack(
                                lang = "en",
                                label = label,
                                url = subUrl,
                                isDefault = true
                            )
                        }
                    }
                )
                IconButton(
                    onClick = { if (isFullscreen) isFullscreen = false else onBack() },
                    modifier = Modifier
                        .padding(8.dp)
                        .align(Alignment.TopStart)
                        .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
                }
                Row(
                    modifier = Modifier
                        .padding(8.dp)
                        .align(Alignment.TopEnd),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { showCcDialog = true },
                        modifier = Modifier.background(Color.Black.copy(alpha = 0.55f), CircleShape)
                    ) {
                        Icon(
                            imageVector = if (ccEnabled) Icons.Default.ClosedCaption else Icons.Default.ClosedCaptionOff,
                            contentDescription = "Subtitles (CC)",
                            tint = if (ccEnabled) MimiColors.PinkSoft else Color.White
                        )
                    }
                    IconButton(
                        onClick = { isFullscreen = !isFullscreen },
                        modifier = Modifier.background(Color.Black.copy(alpha = 0.55f), CircleShape)
                    ) {
                        Icon(
                            if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                            "Fullscreen",
                            tint = Color.White
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(streamError ?: "Unable to load video stream.", color = MimiColors.Red, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = onBack,
                        colors = ButtonDefaults.buttonColors(containerColor = MimiColors.Pink)
                    ) {
                        Text("Go Back", color = Color.White)
                    }
                }
            }
        }

        // Below-player control deck (hidden in fullscreen)
        if (!isFullscreen && offlineRecord == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(MimiColors.Background)
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = titleHeader,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Server: ${streamResult?.serverLabel ?: "Auto"}",
                            color = MimiColors.PinkSoft,
                            fontSize = 12.sp
                        )
                    }
                    val dlUrl = sniffedStreamUrl ?: streamResult?.downloadUrl?.takeIf { it.isNotBlank() } ?: effectiveNativeUrl
                    if (!dlUrl.isNullOrBlank()) {
                        Button(
                            onClick = {
                                val targetItem = activeDetail?.item ?: com.mimianime.app.data.model.MediaItem(
                                    id = "stream_${dlUrl.hashCode()}",
                                    title = titleHeader,
                                    category = MediaCategory.ANIME,
                                    source = SourceProvider.LOCAL
                                )
                                val bestSub = allSubtitles.getOrNull(selectedSubIndex)
                                    ?: allSubtitles.getOrNull(VttParser.pickBestDefaultIndex(allSubtitles))
                                DownloadEngine.enqueueVideoDownload(
                                    context = context,
                                    item = targetItem,
                                    episodeTitle = currentEp?.title ?: titleHeader,
                                    streamUrl = dlUrl,
                                    subtitleUrl = bestSub?.url.orEmpty(),
                                    headers = if (sniffedStreamUrl != null) sniffedHeaders else (streamResult?.headers ?: emptyMap())
                                )
                                downloadFeedback = true
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (downloadFeedback) MimiColors.Green else MimiColors.Pink
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Download, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (downloadFeedback) "Queued" else "Download",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Sub / Dub + CC + Data Saver Quality Cap
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        NeonFilterChip(
                            label = if (ccEnabled) "CC: On" else "CC: Off",
                            selected = ccEnabled,
                            onClick = { showCcDialog = true },
                            accent = MimiColors.Pink
                        )
                    }
                    item { NeonFilterChip("Sub", audioTrack == "sub", { audioTrack = "sub" }) }
                    item { NeonFilterChip("Dub", audioTrack == "dub", { audioTrack = "dub" }) }
                    item { NeonFilterChip("480p", maxVideoHeight == 480, { maxVideoHeight = 480 }, accent = MimiColors.Cyan) }
                    item { NeonFilterChip("720p", maxVideoHeight == 720, { maxVideoHeight = 720 }, accent = MimiColors.Cyan) }
                    item { NeonFilterChip("Auto", maxVideoHeight == Int.MAX_VALUE, { maxVideoHeight = Int.MAX_VALUE }, accent = MimiColors.Cyan) }
                }

                Spacer(Modifier.height(10.dp))

                // Server switcher
                val srvList = streamResult?.servers.orEmpty()
                if (srvList.isNotEmpty()) {
                    Text("Switch Server", color = MimiColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(srvList, key = { it.id }) { sv ->
                            NeonFilterChip(
                                label = sv.label,
                                selected = selectedServerId == sv.id,
                                onClick = {
                                    val knownIds = setOf(
                                        "anifam", "mirudl", "megaplay", "donghuastream",
                                        "asianc", "autoembed", "nontongo", "vidsrcsu", "garageband"
                                    )
                                    if (sv.embedUrl.isNotBlank() && sv.id !in knownIds) {
                                        streamResult = streamResult?.copy(
                                            streamUrl = "",
                                            embedUrl = sv.embedUrl,
                                            isIframeOnly = true,
                                            serverLabel = sv.label
                                        )
                                    } else {
                                        selectedServerId = sv.id
                                    }
                                },
                                accent = MimiColors.Violet
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                if (episodes.isNotEmpty()) {
                    Text("Episodes", color = MimiColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        items(episodes.indices.toList()) { idx ->
                            val ep = episodes[idx]
                            val active = idx == currentEpisodeIdx
                            Surface(
                                onClick = { currentEpisodeIdx = idx },
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) MimiColors.Pink else MimiColors.SurfaceElevated,
                                border = BorderStroke(1.dp, if (active) MimiColors.Pink else MimiColors.Border)
                            ) {
                                Text(
                                    text = "Ep ${if (ep.number == ep.number.toLong().toDouble()) ep.number.toLong() else ep.number}",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCcDialog) {
        val subsList = allSubtitles
        AlertDialog(
            onDismissRequest = { showCcDialog = false },
            containerColor = MimiColors.Surface,
            title = {
                Text("Subtitles (CC)", color = Color.White, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                ccEnabled = false
                                showCcDialog = false
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Off",
                            color = if (!ccEnabled) MimiColors.PinkSoft else Color.White,
                            fontWeight = if (!ccEnabled) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f)
                        )
                        if (!ccEnabled) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = MimiColors.PinkSoft, modifier = Modifier.size(18.dp))
                        }
                    }

                    if (subsList.isNotEmpty()) {
                        subsList.forEachIndexed { idx, sub ->
                            val selected = ccEnabled && selectedSubIndex == idx
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        ccEnabled = true
                                        selectedSubIndex = idx
                                        showCcDialog = false
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = sub.label.ifBlank { sub.lang.uppercase() },
                                    color = if (selected) MimiColors.PinkSoft else Color.White,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f)
                                )
                                if (selected) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = MimiColors.PinkSoft, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    } else if (availableTextTracks.isNotEmpty()) {
                        availableTextTracks.forEach { (key, label, _) ->
                            val selected = ccEnabled && (selectedTextTrackKey == key ||
                                (selectedTextTrackKey == null && availableTextTracks.firstOrNull()?.first == key))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        ccEnabled = true
                                        selectedTextTrackKey = key
                                        showCcDialog = false
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) MimiColors.PinkSoft else Color.White,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f)
                                )
                                if (selected) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = MimiColors.PinkSoft, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "No separate CC tracks provided for this episode (it may be hardcoded).",
                            color = MimiColors.TextMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCcDialog = false }) {
                    Text("Close", color = MimiColors.PinkSoft)
                }
            }
        )
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
}
