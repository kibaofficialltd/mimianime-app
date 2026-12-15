package com.mimianime.app

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mimianime.app.data.model.DownloadKind
import com.mimianime.app.data.model.MediaCategory
import com.mimianime.app.data.repository.MimiRepository
import com.mimianime.app.data.source.AniListApi
import com.mimianime.app.ui.MimiViewModel
import com.mimianime.app.ui.components.MimiPetOverlay
import com.mimianime.app.ui.components.MimiTutorialOverlay
import com.mimianime.app.ui.screens.DetailScreen
import com.mimianime.app.ui.screens.DownloadsScreen
import com.mimianime.app.ui.screens.ExploreScreen
import com.mimianime.app.ui.screens.HomeScreen
import com.mimianime.app.ui.screens.LibraryProfileScreen
import com.mimianime.app.ui.screens.MangaReaderScreen
import com.mimianime.app.ui.screens.NovelReaderScreen
import com.mimianime.app.ui.screens.PlayerScreen
import com.mimianime.app.ui.screens.SmartBrowserScreen
import com.mimianime.app.ui.screens.SourcesScreen
import com.mimianime.app.ui.theme.MimiAnimeTheme
import com.mimianime.app.ui.theme.MimiColors

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MimiAnimeTheme {
                MimiRootApp()
            }
        }
    }
}

private data class BottomTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val BOTTOM_TABS = listOf(
    BottomTab("home", "Home", Icons.Default.Home),
    BottomTab("explore", "Explore", Icons.Default.Explore),
    BottomTab("sources", "Sources", Icons.Default.Public),
    BottomTab("downloads", "Vault", Icons.Default.Download),
    BottomTab("library", "Library", Icons.Default.Bookmarks)
)

@Composable
private fun MimiRootApp() {
    val vm: MimiViewModel = viewModel()
    val navController = rememberNavController()
    val context = LocalContext.current

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in BOTTOM_TABS.map { it.route }
    val mimiPetEnabled by vm.mimiPetEnabled.collectAsState()
    val showTutorial by vm.showTutorial.collectAsState()
    val isWatchingOrReading = currentRoute != null && (
        currentRoute.startsWith("player") ||
            currentRoute.startsWith("manga_reader") ||
            currentRoute.startsWith("novel_reader") ||
            currentRoute.startsWith("browser")
        )

    fun navigateToDetail(item: com.mimianime.app.data.model.MediaItem) {
        MimiRepository.cacheItems(listOf(item))
        navController.navigate("detail/${item.category.name}/${Uri.encode(item.id)}")
    }

    Box {
        Scaffold(
            containerColor = MimiColors.Background,
            bottomBar = {
                if (showBottomBar) {
                    NavigationBar(
                        containerColor = MimiColors.Surface,
                        contentColor = MimiColors.TextPrimary
                    ) {
                        BOTTOM_TABS.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        navController.navigate(tab.route) {
                                            popUpTo("home") { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = {
                                    Text(
                                        text = tab.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MimiColors.PinkSoft,
                                    selectedTextColor = MimiColors.PinkSoft,
                                    indicatorColor = MimiColors.Pink.copy(alpha = 0.18f),
                                    unselectedIconColor = MimiColors.TextMuted,
                                    unselectedTextColor = MimiColors.TextMuted
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            NavHost(navController = navController, startDestination = "home") {
                composable("home") {
                    HomeScreen(
                        vm = vm,
                        onOpenDetail = ::navigateToDetail,
                        onOpenSearch = {
                            navController.navigate("explore") {
                                popUpTo("home") { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onExploreCategory = { cat ->
                            vm.selectExploreCategory(cat)
                            navController.navigate("explore") {
                                popUpTo("home") { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }

                composable("explore") {
                    ExploreScreen(vm = vm, onOpenDetail = ::navigateToDetail)
                }

                composable("sources") {
                    SourcesScreen(
                        vm = vm,
                        onOpenUrl = { url, title ->
                            navController.navigate(
                                "browser?url=${Uri.encode(url)}&title=${Uri.encode(title)}&oauth=false"
                            )
                        }
                    )
                }

                composable("downloads") {
                    DownloadsScreen(
                        vm = vm,
                        onOpenOffline = { rec ->
                            when (rec.kind) {
                                DownloadKind.VIDEO -> navController.navigate(
                                    "player?epIdx=0&offlineId=${Uri.encode(rec.id)}"
                                )
                                DownloadKind.MANGA_CHAPTER -> navController.navigate(
                                    "manga_reader?chIdx=0&offlineId=${Uri.encode(rec.id)}"
                                )
                                DownloadKind.NOVEL_CHAPTER -> navController.navigate(
                                    "novel_reader?chIdx=0&offlineId=${Uri.encode(rec.id)}"
                                )
                            }
                        }
                    )
                }

                composable("library") {
                    LibraryProfileScreen(
                        vm = vm,
                        onOpenDetail = ::navigateToDetail,
                        onOpenOAuthLogin = {
                            navController.navigate(
                                "browser?url=${Uri.encode(AniListApi.OAUTH_URL)}&title=${Uri.encode("AniList Login")}&oauth=true"
                            )
                        }
                    )
                }

                composable(
                    route = "detail/{category}/{id}",
                    arguments = listOf(
                        navArgument("category") { type = NavType.StringType },
                        navArgument("id") { type = NavType.StringType }
                    )
                ) { backStack ->
                    val cat = MediaCategory.fromName(backStack.arguments?.getString("category"))
                    val id = Uri.decode(backStack.arguments?.getString("id").orEmpty())
                    DetailScreen(
                        vm = vm,
                        category = cat,
                        mediaId = id,
                        onBack = { navController.popBackStack() },
                        onOpenDetail = ::navigateToDetail,
                        onPlayEpisode = { _, epIdx ->
                            navController.navigate("player?epIdx=$epIdx")
                        },
                        onReadMangaChapter = { _, chIdx ->
                            navController.navigate("manga_reader?chIdx=$chIdx")
                        },
                        onReadNovelChapter = { _, chIdx ->
                            navController.navigate("novel_reader?chIdx=$chIdx")
                        },
                        onOpenTrailer = { url, title ->
                            navController.navigate(
                                "browser?url=${Uri.encode(url)}&title=${Uri.encode(title)}&oauth=false"
                            )
                        }
                    )
                }

                composable(
                    route = "player?epIdx={epIdx}&offlineId={offlineId}&streamUrl={streamUrl}&title={title}",
                    arguments = listOf(
                        navArgument("epIdx") { type = NavType.IntType; defaultValue = 0 },
                        navArgument("offlineId") { type = NavType.StringType; nullable = true },
                        navArgument("streamUrl") { type = NavType.StringType; nullable = true },
                        navArgument("title") { type = NavType.StringType; nullable = true }
                    )
                ) { backStack ->
                    val epIdx = backStack.arguments?.getInt("epIdx") ?: 0
                    val offlineId = backStack.arguments?.getString("offlineId")?.let { Uri.decode(it) }
                    val streamUrl = backStack.arguments?.getString("streamUrl")?.let { Uri.decode(it) }
                    val title = backStack.arguments?.getString("title")?.let { Uri.decode(it) }
                    PlayerScreen(
                        vm = vm,
                        initialEpisodeIndex = epIdx,
                        offlineRecordId = offlineId,
                        directStreamUrl = streamUrl,
                        directStreamTitle = title,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = "manga_reader?chIdx={chIdx}&offlineId={offlineId}",
                    arguments = listOf(
                        navArgument("chIdx") { type = NavType.IntType; defaultValue = 0 },
                        navArgument("offlineId") { type = NavType.StringType; nullable = true }
                    )
                ) { backStack ->
                    val chIdx = backStack.arguments?.getInt("chIdx") ?: 0
                    val offlineId = backStack.arguments?.getString("offlineId")?.let { Uri.decode(it) }
                    MangaReaderScreen(
                        vm = vm,
                        initialChapterIndex = chIdx,
                        offlineRecordId = offlineId,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = "novel_reader?chIdx={chIdx}&offlineId={offlineId}",
                    arguments = listOf(
                        navArgument("chIdx") { type = NavType.IntType; defaultValue = 0 },
                        navArgument("offlineId") { type = NavType.StringType; nullable = true }
                    )
                ) { backStack ->
                    val chIdx = backStack.arguments?.getInt("chIdx") ?: 0
                    val offlineId = backStack.arguments?.getString("offlineId")?.let { Uri.decode(it) }
                    NovelReaderScreen(
                        vm = vm,
                        initialChapterIndex = chIdx,
                        offlineRecordId = offlineId,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = "browser?url={url}&title={title}&oauth={oauth}",
                    arguments = listOf(
                        navArgument("url") { type = NavType.StringType },
                        navArgument("title") { type = NavType.StringType; defaultValue = "" },
                        navArgument("oauth") { type = NavType.BoolType; defaultValue = false }
                    )
                ) { backStack ->
                    val url = Uri.decode(backStack.arguments?.getString("url").orEmpty())
                    val title = Uri.decode(backStack.arguments?.getString("title").orEmpty())
                    val isOAuth = backStack.arguments?.getBoolean("oauth") ?: false
                    SmartBrowserScreen(
                        initialUrl = url,
                        title = title,
                        isAnilistOAuth = isOAuth,
                        onAnilistTokenCaptured = { tok -> vm.onAnilistTokenReceived(tok) },
                        onPlaySniffedStream = { sUrl, sTitle ->
                            navController.navigate(
                                "player?epIdx=0&streamUrl=${Uri.encode(sUrl)}&title=${Uri.encode(sTitle)}"
                            )
                        },
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
        }

        if (mimiPetEnabled && !isWatchingOrReading && !showTutorial) {
            MimiPetOverlay(
                currentRoute = currentRoute,
                onStartTutorial = { vm.startTutorial() },
                onHidePet = { vm.setMimiPetEnabled(false) }
            )
        }

        if (showTutorial) {
            MimiTutorialOverlay(
                onSwitchTab = { tabRoute ->
                    navController.navigate(tabRoute) {
                        popUpTo("home") { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onFinish = { vm.finishTutorial() }
            )
        }
    }
}
