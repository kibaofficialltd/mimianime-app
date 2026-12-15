package com.mimianime.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mimianime.app.R
import com.mimianime.app.ui.theme.MimiColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

enum class MimiMood(val label: String) {
    IDLE("Chill"),
    BLINK("Blink"),
    HAPPY("Happy"),
    ENJOY("Enjoying"),
    WINK("Wink"),
    EXCITED("Hype"),
    CURIOUS("Curious"),
    SLEEPY("Sleepy"),
    ANNOYED("Annoyed"),
    DIZZY("Hallucinating")
}

private fun moodDrawable(mood: MimiMood, blinking: Boolean): Int {
    if (blinking && mood == MimiMood.IDLE) return R.drawable.mimi_chibi_blink
    return when (mood) {
        MimiMood.IDLE -> R.drawable.mimi_chibi_open
        MimiMood.BLINK -> R.drawable.mimi_chibi_blink
        MimiMood.HAPPY, MimiMood.ENJOY -> R.drawable.mimi_pet_happy
        MimiMood.WINK -> R.drawable.mimi_pet_wink
        MimiMood.EXCITED -> R.drawable.mimi_pet_excited
        MimiMood.CURIOUS -> R.drawable.mimi_pet_curious
        MimiMood.SLEEPY -> R.drawable.mimi_pet_sleepy
        MimiMood.ANNOYED -> R.drawable.mimi_pet_annoyed
        MimiMood.DIZZY -> R.drawable.mimi_pet_dizzy
    }
}

private val ANNOYED_LINES = listOf(
    "Hmph!! Stop poking me so fast! >.<",
    "Hey! My cheeks aren't stress balls! >︵<",
    "Stop it already!! You're gonna make me bite! 💢",
    "Why do you keep tapping me?! Meanie!!"
)

private val DIZZY_LINES = listOf(
    "Whoa... the whole screen is spinning pink~ @_@",
    "Are those flying sakura cat pins?! Did I hit the wall?! @_@",
    "My head feels like cotton candy... everything is wavy~",
    "Too fast!! I see 5 Miminis floating around~ ★_★"
)

private fun tipForRoute(route: String?, mood: MimiMood): String {
    if (mood == MimiMood.ANNOYED) return ANNOYED_LINES.random()
    if (mood == MimiMood.DIZZY) return DIZZY_LINES.random()
    if (mood == MimiMood.SLEEPY) return "Zzz... tap me anytime if you need help!"
    return when (route) {
        "home" -> "Tap any category chip above to browse Anime, Donghua, Manga, Manhwa, Novels or Asian Dramas!"
        "explore" -> "Search all 7 universes at once, or switch tabs for top Rankings and the 7-day Schedule!"
        "sources" -> "Browse EverythingMoe sites here! When a video plays in my browser, I sniff the stream & CC for you!"
        "downloads" -> "Everything you download lives here offline & in /Downloads/MimiAnime!"
        "library" -> "Login with AniList to sync your lists, or toggle Data Saver & 18+ mode here!"
        else -> "Tap any episode or chapter to start! Use the download icon to save offline."
    }
}

@Composable
fun MimiPetOverlay(
    currentRoute: String?,
    onStartTutorial: () -> Unit,
    onHidePet: () -> Unit
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    var mood by remember { mutableStateOf(MimiMood.HAPPY) }
    var isBlinking by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var showBubble by remember { mutableStateOf(false) }
    var bubbleText by remember { mutableStateOf("Hi! I'm Mimi~ Drag me around or tap for tips!") }
    var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var lockedMoodUntilMs by remember { mutableLongStateOf(0L) }
    val tapTimestamps = remember { mutableStateListOf<Long>() }

    val tapSquish = remember { Animatable(1f) }
    val shakeX = remember { Animatable(0f) }
    var flingJob by remember { mutableStateOf<Job?>(null) }

    // Natural blink & idle mood lifecycle (respecting locked reactive moods like Annoyed / Dizzy)
    LaunchedEffect(Unit) {
        var tick = 0
        while (true) {
            delay(2400L)
            isBlinking = true
            delay(130L)
            isBlinking = false
            tick++
            val now = System.currentTimeMillis()
            if (isDragging || now < lockedMoodUntilMs) continue

            val idleSec = (now - lastInteractionMs) / 1000L
            if (idleSec > 26L && !showBubble) {
                mood = MimiMood.SLEEPY
            } else if (mood == MimiMood.ANNOYED || mood == MimiMood.DIZZY || (tick % 4 == 0 && !showBubble)) {
                val idleMoods = listOf(MimiMood.IDLE, MimiMood.HAPPY, MimiMood.WINK, MimiMood.CURIOUS)
                mood = idleMoods[(tick / 4) % idleMoods.size]
            }
        }
    }

    // Auto-dismiss speech bubble
    LaunchedEffect(showBubble, bubbleText) {
        if (showBubble) {
            delay(6500L)
            showBubble = false
        }
    }

    val transition = rememberInfiniteTransition(label = "mimi_pet_loop")
    val idleScaleX by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 1600
                1.00f at 0 using FastOutSlowInEasing
                1.06f at 400 using FastOutSlowInEasing
                0.96f at 850 using FastOutSlowInEasing
                1.00f at 1600
            }
        ),
        label = "pet_sx"
    )
    val idleScaleY by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 1600
                1.00f at 0 using FastOutSlowInEasing
                0.93f at 400 using FastOutSlowInEasing
                1.05f at 850 using FastOutSlowInEasing
                1.00f at 1600
            }
        ),
        label = "pet_sy"
    )
    val floatY by transition.animateFloat(
        initialValue = 0f,
        targetValue = -6f,
        animationSpec = infiniteRepeatable(
            animation = tween(1050, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pet_y"
    )
    val dizzyAngle by transition.animateFloat(
        initialValue = -10f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dizzy_wobble"
    )
    val orbitPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing)
        ),
        label = "dizzy_orbit"
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val petSizePx = with(density) { 68.dp.toPx() }
        val maxX = (constraints.maxWidth - petSizePx - with(density) { 10.dp.toPx() }).coerceAtLeast(0f)
        val minX = with(density) { 10.dp.toPx() }
        val maxY = (constraints.maxHeight - petSizePx - with(density) { 92.dp.toPx() }).coerceAtLeast(0f)
        val minY = with(density) { 74.dp.toPx() }

        var offsetX by remember(constraints.maxWidth) { mutableFloatStateOf(maxX) }
        var offsetY by remember(constraints.maxHeight) { mutableFloatStateOf(maxY) }

        val onRightHalf = offsetX > constraints.maxWidth * 0.45f

        // Speech Bubble anchored near Mimi
        AnimatedVisibility(
            visible = showBubble && !isDragging,
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f),
            modifier = Modifier
                .offset {
                    val bubbleX = if (onRightHalf) {
                        (offsetX - with(density) { 175.dp.toPx() }).coerceAtLeast(minX)
                    } else {
                        (offsetX + petSizePx * 0.25f).coerceAtMost(constraints.maxWidth - with(density) { 245.dp.toPx() })
                    }
                    val bubbleY = (offsetY - with(density) { 126.dp.toPx() }).coerceAtLeast(minY)
                    IntOffset(bubbleX.roundToInt(), bubbleY.roundToInt())
                }
        ) {
            Surface(
                color = MimiColors.Surface.copy(alpha = 0.96f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    1.2.dp,
                    when (mood) {
                        MimiMood.ANNOYED -> MimiColors.Red.copy(alpha = 0.8f)
                        MimiMood.DIZZY -> MimiColors.Cyan.copy(alpha = 0.8f)
                        else -> MimiColors.Pink.copy(alpha = 0.6f)
                    }
                ),
                shadowElevation = 10.dp,
                modifier = Modifier.widthIn(min = 200.dp, max = 240.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Mimi • ${mood.label}",
                            color = when (mood) {
                                MimiMood.ANNOYED -> MimiColors.Red
                                MimiMood.DIZZY -> MimiColors.Cyan
                                else -> MimiColors.PinkSoft
                            },
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = MimiColors.TextMuted,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { showBubble = false }
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = bubbleText,
                        color = MimiColors.TextPrimary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            onClick = {
                                showBubble = false
                                onStartTutorial()
                            },
                            color = MimiColors.Pink.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MimiColors.Pink.copy(alpha = 0.5f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.HelpOutline, null, tint = MimiColors.PinkSoft, modifier = Modifier.size(12.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("Guide", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Surface(
                            onClick = {
                                val cycle = listOf(MimiMood.HAPPY, MimiMood.WINK, MimiMood.EXCITED, MimiMood.CURIOUS, MimiMood.IDLE, MimiMood.SLEEPY)
                                val next = cycle[(cycle.indexOf(mood) + 1).coerceAtLeast(0) % cycle.size]
                                mood = next
                                lockedMoodUntilMs = System.currentTimeMillis() + 5000L
                                bubbleText = tipForRoute(currentRoute, next)
                            },
                            color = MimiColors.Violet.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MimiColors.Violet.copy(alpha = 0.5f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Default.AutoAwesome, null, tint = Color(0xFFE9D5FF), modifier = Modifier.size(12.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("Mood", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Surface(
                            onClick = {
                                showBubble = false
                                onHidePet()
                            },
                            color = MimiColors.SurfaceElevated,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                "Hide",
                                color = MimiColors.TextMuted,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // Floating Draggable + Throwable Spongy Chibi Pet
        Box(
            modifier = Modifier
                .offset { IntOffset((offsetX + shakeX.value).roundToInt(), offsetY.roundToInt()) }
                .size(72.dp)
                .pointerInput(maxX, maxY) {
                    val velocityTracker = VelocityTracker()
                    detectDragGestures(
                        onDragStart = {
                            flingJob?.cancel()
                            velocityTracker.resetTracking()
                            isDragging = true
                            showBubble = false
                            lastInteractionMs = System.currentTimeMillis()
                            mood = MimiMood.ENJOY
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            lastInteractionMs = System.currentTimeMillis()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            offsetX = (offsetX + dragAmount.x).coerceIn(minX, maxX)
                            offsetY = (offsetY + dragAmount.y).coerceIn(minY, maxY)
                            if (mood != MimiMood.ENJOY) mood = MimiMood.ENJOY
                        },
                        onDragEnd = {
                            isDragging = false
                            val vel = velocityTracker.calculateVelocity()
                            val vx = vel.x.coerceIn(-4200f, 4200f)
                            val vy = vel.y.coerceIn(-4200f, 4200f)
                            val speed = hypot(vx, vy)
                            val nearEdgeNow = offsetX <= minX + 12f || offsetX >= maxX - 12f ||
                                offsetY <= minY + 12f || offsetY >= maxY - 12f

                            if (speed > 550f || (nearEdgeNow && speed > 220f)) {
                                flingJob = scope.launch {
                                    var cvx = vx
                                    var cvy = vy
                                    var hitEdge = nearEdgeNow
                                    val dt = 0.016f
                                    repeat(75) {
                                        if (hypot(cvx, cvy) < 40f) return@repeat
                                        var nx = offsetX + cvx * dt
                                        var ny = offsetY + cvy * dt
                                        var bounced = false
                                        if (nx <= minX) {
                                            nx = minX; cvx = abs(cvx) * 0.55f; bounced = true
                                        } else if (nx >= maxX) {
                                            nx = maxX; cvx = -abs(cvx) * 0.55f; bounced = true
                                        }
                                        if (ny <= minY) {
                                            ny = minY; cvy = abs(cvy) * 0.55f; bounced = true
                                        } else if (ny >= maxY) {
                                            ny = maxY; cvy = -abs(cvy) * 0.55f; bounced = true
                                        }
                                        offsetX = nx
                                        offsetY = ny
                                        if (bounced && !hitEdge) {
                                            hitEdge = true
                                            mood = MimiMood.DIZZY
                                            lockedMoodUntilMs = System.currentTimeMillis() + 5000L
                                            bubbleText = DIZZY_LINES.random()
                                            showBubble = true
                                            launch {
                                                tapSquish.snapTo(1.26f)
                                                tapSquish.animateTo(1f, spring(Spring.DampingRatioMediumBouncy))
                                            }
                                        }
                                        cvx *= 0.93f
                                        cvy *= 0.93f
                                        delay(16L)
                                    }
                                    if (hitEdge) {
                                        mood = MimiMood.DIZZY
                                        lockedMoodUntilMs = System.currentTimeMillis() + 5000L
                                        bubbleText = DIZZY_LINES.random()
                                        showBubble = true
                                    } else {
                                        mood = MimiMood.HAPPY
                                        lockedMoodUntilMs = System.currentTimeMillis() + 2500L
                                    }
                                }
                            } else {
                                mood = MimiMood.HAPPY
                                lockedMoodUntilMs = System.currentTimeMillis() + 2500L
                            }
                        },
                        onDragCancel = {
                            isDragging = false
                            mood = MimiMood.IDLE
                        }
                    )
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    val now = System.currentTimeMillis()
                    lastInteractionMs = now
                    tapTimestamps.removeAll { now - it > 2500L }
                    tapTimestamps.add(now)

                    scope.launch {
                        tapSquish.snapTo(1.24f)
                        tapSquish.animateTo(
                            1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        )
                    }

                    if (tapTimestamps.size > 4) {
                        // Annoyed reaction on > 4 rapid taps!
                        mood = MimiMood.ANNOYED
                        lockedMoodUntilMs = now + 4500L
                        bubbleText = ANNOYED_LINES.random()
                        showBubble = true
                        scope.launch {
                            listOf(-12f, 12f, -9f, 9f, -5f, 5f, 0f).forEach { target ->
                                shakeX.animateTo(target, tween(45))
                            }
                        }
                    } else {
                        val reactive = listOf(MimiMood.HAPPY, MimiMood.WINK, MimiMood.EXCITED, MimiMood.CURIOUS)
                        mood = reactive[(reactive.indexOf(mood) + 1).coerceAtLeast(0) % reactive.size]
                        lockedMoodUntilMs = now + 3500L
                        bubbleText = tipForRoute(currentRoute, mood)
                        showBubble = !showBubble
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            // Soft aura glow under Mimi
            Box(
                modifier = Modifier
                    .size(66.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                when (mood) {
                                    MimiMood.ANNOYED -> MimiColors.Red.copy(alpha = 0.34f)
                                    MimiMood.DIZZY -> MimiColors.Cyan.copy(alpha = 0.34f)
                                    else -> MimiColors.Pink.copy(alpha = 0.28f)
                                },
                                MimiColors.Violet.copy(alpha = 0.10f),
                                Color.Transparent
                            )
                        ),
                        CircleShape
                    )
            )
            Image(
                painter = painterResource(moodDrawable(mood, isBlinking)),
                contentDescription = "Mimi Pet",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(64.dp)
                    .graphicsLayer {
                        val dragLift = if (isDragging) 1.09f else 1f
                        val sx = idleScaleX * tapSquish.value * dragLift
                        val sy = idleScaleY * (2f - tapSquish.value) * dragLift
                        scaleX = sx
                        scaleY = sy
                        translationY = if (isDragging) -6f else floatY
                        rotationZ = when {
                            mood == MimiMood.DIZZY -> dizzyAngle
                            isDragging -> (idleScaleX - 1f) * 80f
                            else -> 0f
                        }
                        transformOrigin = TransformOrigin(0.5f, 0.92f)
                    }
            )

            // Enjoying floating heart badge while holding & moving her
            if (isDragging || mood == MimiMood.ENJOY) {
                Surface(
                    color = MimiColors.Pink.copy(alpha = 0.90f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = (-14).dp)
                ) {
                    Text(
                        text = "Wheee~ ♡",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            // Spinning hallucination stars when thrown to edge
            if (mood == MimiMood.DIZZY && !isDragging) {
                val starColors = listOf(MimiColors.Gold, MimiColors.PinkSoft, MimiColors.Cyan)
                starColors.forEachIndexed { idx, col ->
                    val ang = orbitPhase + idx * 2.094f
                    val ox = cos(ang) * 22f
                    val oy = sin(ang) * 7f - 28f
                    Text(
                        text = "★",
                        color = col,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.offset { IntOffset(ox.roundToInt(), oy.roundToInt()) }
                    )
                }
            }

            if (mood == MimiMood.SLEEPY && !isDragging) {
                Text(
                    text = "zZ",
                    color = MimiColors.PinkSoft,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 2.dp)
                )
            }
        }
    }
}

private data class TutorialStep(
    val title: String,
    val body: String,
    val mood: MimiMood,
    val targetTabRoute: String?
)

private val TUTORIAL_STEPS = listOf(
    TutorialStep(
        title = "Hi, I'm Mimi!",
        body = "Welcome to MimiAnime Hub! Hold & move me and I'll enjoy it, tap me too fast (>4x) and I get grumpy, or throw me at the edge to make me dizzy! (I hide when you watch or read!)",
        mood = MimiMood.EXCITED,
        targetTabRoute = "home"
    ),
    TutorialStep(
        title = "7 Universes in One App",
        body = "Browse Anime, Donghua, Manga, Manhwa, Manhua, Light/Web Novels, and Asian Dramas + Movies using the category chips at the top of Home.",
        mood = MimiMood.HAPPY,
        targetTabRoute = "home"
    ),
    TutorialStep(
        title = "Explore, Rankings & Schedule",
        body = "Open Explore to search all categories at once, check top-scored Rankings, or follow the 7-day Airing Schedule.",
        mood = MimiMood.CURIOUS,
        targetTabRoute = "explore"
    ),
    TutorialStep(
        title = "EverythingMoe + Smart Sniffer",
        body = "The Sources tab brings the full EverythingMoe directory into an ad-blocking browser that automatically sniffs video streams and CC subtitles!",
        mood = MimiMood.WINK,
        targetTabRoute = "sources"
    ),
    TutorialStep(
        title = "Offline Downloads Vault",
        body = "Tap Download on any episode, manga chapter, or novel chapter to save it offline to Vault & /Downloads/MimiAnime.",
        mood = MimiMood.EXCITED,
        targetTabRoute = "downloads"
    ),
    TutorialStep(
        title = "CC, Data Saver & AniList Sync",
        body = "Every video server supports CC subtitles! Visit Library to connect AniList, adjust Data Saver, or toggle 18+ content. Have fun!",
        mood = MimiMood.HAPPY,
        targetTabRoute = "library"
    )
)

@Composable
fun MimiTutorialOverlay(
    onSwitchTab: (String) -> Unit,
    onFinish: () -> Unit
) {
    var stepIndex by remember { mutableIntStateOf(0) }
    val step = TUTORIAL_STEPS[stepIndex]

    LaunchedEffect(stepIndex) {
        step.targetTabRoute?.let { onSwitchTab(it) }
    }

    val transition = rememberInfiniteTransition(label = "tut_mimi")
    val bobY by transition.animateFloat(
        initialValue = 0f,
        targetValue = -8f,
        animationSpec = infiniteRepeatable(
            animation = tween(850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tut_bob"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { /* absorb background taps */ }
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Image(
                painter = painterResource(moodDrawable(step.mood, blinking = false)),
                contentDescription = "Mimi Guide",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(116.dp)
                    .graphicsLayer { translationY = bobY }
            )
            Spacer(Modifier.height(10.dp))
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MimiColors.Surface),
                border = BorderStroke(1.5.dp, MimiColors.Pink.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = MimiColors.Pink.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Mimi's Guide • ${stepIndex + 1}/${TUTORIAL_STEPS.size}",
                                color = MimiColors.PinkSoft,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        TextButton(onClick = onFinish, contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Text("Skip", color = MimiColors.TextMuted, fontSize = 12.sp)
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = step.title,
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = step.body,
                        color = MimiColors.TextPrimary,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TUTORIAL_STEPS.indices.forEach { i ->
                            Box(
                                modifier = Modifier
                                    .size(width = if (i == stepIndex) 18.dp else 6.dp, height = 6.dp)
                                    .background(
                                        if (i == stepIndex) MimiColors.Pink else MimiColors.Border,
                                        CircleShape
                                    )
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (stepIndex > 0) {
                            OutlinedButton(
                                onClick = { stepIndex-- },
                                border = BorderStroke(1.dp, MimiColors.Border),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Back", color = MimiColors.TextPrimary)
                            }
                        }
                        Button(
                            onClick = {
                                if (stepIndex + 1 < TUTORIAL_STEPS.size) {
                                    stepIndex++
                                } else {
                                    onSwitchTab("home")
                                    onFinish()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MimiColors.Pink),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1.4f)
                        ) {
                            Text(
                                text = if (stepIndex + 1 < TUTORIAL_STEPS.size) "Next" else "Let's Go!",
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
