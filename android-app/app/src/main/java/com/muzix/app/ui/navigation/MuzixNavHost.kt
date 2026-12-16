package com.muzix.app.ui.navigation

import android.content.Intent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import com.muzix.app.ui.components.MiniPlayer
import com.muzix.app.ui.screens.album.AlbumScreen
import com.muzix.app.ui.screens.artist.ArtistScreen
import com.muzix.app.ui.screens.browse.BrowseScreen
import com.muzix.app.ui.screens.home.HomeScreen
import com.muzix.app.ui.screens.library.LibraryScreen
import com.muzix.app.ui.screens.notfound.NotFoundScreen
import com.muzix.app.ui.screens.nowplaying.NowPlayingSheet
import com.muzix.app.ui.screens.playlist.PlaylistScreen
import com.muzix.app.ui.screens.profile.ProfileScreen
import com.muzix.app.ui.screens.queue.QueuePanel
import com.muzix.app.ui.screens.search.SearchScreen
import com.muzix.app.ui.theme.MuzixColors

/**
 * App root: bottom tabs for the four top-level destinations, detail routes on top, and
 * the global player surfaces (MiniPlayer above the bar, NowPlaying and Queue sheets)
 * hosted once here so every screen shares them.
 */
@Composable
fun MuzixApp(
    deepLinkIntent: Intent? = null,
    onDeepLinkHandled: () -> Unit = {},
) {
    val navController = rememberNavController()
    val host: PlayerHostViewModel = hiltViewModel()
    val playerState by host.playerState.collectAsStateWithLifecycle()
    val lyrics by host.lyrics.collectAsStateWithLifecycle()

    var showNowPlaying by rememberSaveable { mutableStateOf(false) }
    var showQueue by rememberSaveable { mutableStateOf(false) }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    // Search carries an optional query argument, so compare the route without it.
    val baseRoute = currentRoute?.substringBefore("?")
    val showBottomBar = TopLevelDestinations.any { it.route == baseRoute }
    val showMiniPlayer = playerState.current != null && currentRoute != Routes.NOW_PLAYING

    LaunchedEffect(deepLinkIntent) {
        deepLinkIntent?.let {
            val handled = navController.handleDeepLink(it)
            if (!handled) navController.navigate(Routes.NOT_FOUND)
            onDeepLinkHandled()
        }
    }

    Scaffold(
        containerColor = MuzixColors.Bg,
        bottomBar = {
            Column {
                if (showMiniPlayer) {
                    MiniPlayer(
                        state = playerState,
                        onOpen = { showNowPlaying = true },
                        onPlayPause = host::togglePlayPause,
                        onNext = host::next,
                        onPrevious = host::previous,
                    )
                }
                if (showBottomBar) {
                    NavigationBar(containerColor = MuzixColors.Surface) {
                        TopLevelDestinations.forEach { destination ->
                            NavigationBarItem(
                                selected = baseRoute == destination.route,
                                onClick = {
                                    navController.navigate(destination.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(destination.icon, contentDescription = destination.label) },
                                label = { Text(destination.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MuzixColors.Accent,
                                    selectedTextColor = MuzixColors.Accent,
                                    indicatorColor = MuzixColors.SurfaceIcon,
                                    unselectedIconColor = MuzixColors.TextMuted,
                                    unselectedTextColor = MuzixColors.TextMuted,
                                ),
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        MuzixNavHost(
            navController = navController,
            onOpenNowPlaying = { showNowPlaying = true },
            modifier = Modifier.padding(innerPadding),
        )
    }

    NowPlayingSheet(
        state = playerState,
        visible = showNowPlaying,
        lyrics = lyrics,
        onDismiss = { showNowPlaying = false },
        onPlayPause = host::togglePlayPause,
        onNext = host::next,
        onPrevious = host::previous,
        onSeek = host::seekTo,
        onToggleShuffle = host::toggleShuffle,
        onCycleRepeat = host::cycleRepeat,
        onToggleLike = { playerState.current?.let { host.toggleLike(it.videoId) } },
        onOpenQueue = {
            showNowPlaying = false
            showQueue = true
        },
        onVolume = host::setVolume,
    )

    QueuePanel(
        state = playerState,
        visible = showQueue,
        onDismiss = { showQueue = false },
        onPlay = host::playAt,
        onRemove = host::removeFromQueue,
        onReorder = host::reorderQueue,
        onClear = host::clearQueue,
        onSleepTimer = host::setSleepTimer,
        onToggleAutoplay = host::toggleAutoplay,
    )
}

@Composable
fun MuzixNavHost(
    navController: NavHostController,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        modifier = modifier,
        // Material fade-through: short, state-conveying motion, never choreography.
        enterTransition = {
            fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 16 }
        },
        exitTransition = { fadeOut(tween(160)) },
        popEnterTransition = { fadeIn(tween(220)) },
        popExitTransition = {
            fadeOut(tween(160)) + slideOutHorizontally(tween(220)) { it / 16 }
        },
    ) {
        composable(
            Routes.HOME,
            deepLinks = listOf(navDeepLink { uriPattern = "muzix://home" }),
        ) {
            HomeScreen(onBrowse = { navController.navigate(Routes.BROWSE) })
        }

        composable(
            Routes.SEARCH_WITH_QUERY,
            arguments = listOf(
                navArgument(Routes.ARG_QUERY) {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
            deepLinks = listOf(navDeepLink { uriPattern = "muzix://search" }),
        ) { entry ->
            SearchScreen(
                initialQuery = entry.arguments?.getString(Routes.ARG_QUERY).orEmpty(),
                onOpenAlbum = { navController.navigate(Routes.album(it)) },
                onOpenArtist = { navController.navigate(Routes.artist(it)) },
                onBrowse = { navController.navigate(Routes.BROWSE) },
            )
        }

        composable(
            Routes.LIBRARY,
            deepLinks = listOf(navDeepLink { uriPattern = "muzix://library" }),
        ) {
            LibraryScreen(onOpenPlaylist = { navController.navigate(Routes.playlist(it)) })
        }

        composable(
            Routes.PROFILE,
            deepLinks = listOf(navDeepLink { uriPattern = "muzix://profile" }),
        ) {
            ProfileScreen()
        }

        // The NowPlaying sheet is hosted globally above; this route only exists for its deep link.
        composable(
            Routes.NOW_PLAYING,
            deepLinks = listOf(navDeepLink { uriPattern = "muzix://now-playing" }),
        ) {
            LaunchedEffect(Unit) {
                onOpenNowPlaying()
                navController.popBackStack()
            }
        }

        composable(
            Routes.PLAYLIST,
            arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.StringType }),
            deepLinks = listOf(navDeepLink { uriPattern = "muzix://playlist/{${Routes.ARG_ID}}" }),
        ) {
            PlaylistScreen(onBack = { navController.popBackStack() })
        }

        composable(
            Routes.ALBUM,
            arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.StringType }),
            deepLinks = listOf(navDeepLink { uriPattern = "muzix://album/{${Routes.ARG_ID}}" }),
        ) {
            AlbumScreen(onBack = { navController.popBackStack() })
        }

        composable(
            Routes.ARTIST,
            arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.StringType }),
            deepLinks = listOf(navDeepLink { uriPattern = "muzix://artist/{${Routes.ARG_ID}}" }),
        ) {
            ArtistScreen(onBack = { navController.popBackStack() })
        }

        composable(
            Routes.BROWSE,
            deepLinks = listOf(navDeepLink { uriPattern = "muzix://browse" }),
        ) {
            BrowseScreen(
                onSearch = { query ->
                    navController.navigate(Routes.search(query)) { launchSingleTop = true }
                },
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            Routes.NOT_FOUND,
            deepLinks = listOf(navDeepLink { uriPattern = "muzix://not-found" }),
        ) {
            NotFoundScreen(
                onHome = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(navController.graph.findStartDestination().id) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }
    }
}
