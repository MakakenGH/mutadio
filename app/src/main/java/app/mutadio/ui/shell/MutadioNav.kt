package app.mutadio.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import app.mutadio.AppGraph
import app.mutadio.core.model.Accent
import app.mutadio.core.model.Station
import app.mutadio.playback.PlaybackUiState
import app.mutadio.ui.explore.ExploreScreen
import app.mutadio.ui.explore.ExploreUiState
import app.mutadio.ui.explore.ExploreViewModel
import app.mutadio.ui.library.LibraryScreen
import app.mutadio.ui.library.LibraryUiState
import app.mutadio.ui.library.LibraryViewModel
import app.mutadio.ui.player.NowPlayingScreen
import app.mutadio.ui.player.PlayerUiState
import app.mutadio.ui.player.PlayerViewModel
import app.mutadio.ui.player.ReceiverPanel

enum class Tab {
    EXPLORE,
    NOW,
    LIBRARY,
}

object Routes {
    const val EXPLORE = "explore"
    const val MAP = "map"
    const val PLAYER = "player"
    const val LIBRARY = "library"
}

val Tab.route: String
    get() = when (this) {
        Tab.EXPLORE -> Routes.EXPLORE
        Tab.NOW -> Routes.PLAYER
        Tab.LIBRARY -> Routes.LIBRARY
    }

val Tab.label: String
    get() = when (this) {
        Tab.EXPLORE -> "EXPLORE"
        Tab.NOW -> "NOW"
        Tab.LIBRARY -> "LIBRARY"
    }

val Tab.testTag: String
    get() = when (this) {
        Tab.EXPLORE -> "tab-explore"
        Tab.NOW -> "tab-now"
        Tab.LIBRARY -> "tab-library"
    }

fun tabForRoute(route: String?): Tab? = when (route) {
    Routes.EXPLORE -> Tab.EXPLORE
    Routes.PLAYER -> Tab.NOW
    Routes.LIBRARY -> Tab.LIBRARY
    else -> null
}

@Composable
internal fun MutadioNavHost(
    navController: NavHostController,
    graph: AppGraph,
    exploreViewModel: ExploreViewModel,
    exploreState: ExploreUiState,
    libraryViewModel: LibraryViewModel,
    libraryState: LibraryUiState,
    playerViewModel: PlayerViewModel,
    playerState: PlayerUiState,
    accent: Accent,
    reduceMotion: Boolean,
    onExport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = Routes.EXPLORE,
        modifier = modifier,
    ) {
        composable(Routes.EXPLORE) {
            ExploreScreen(
                state = exploreState,
                onQueryChange = exploreViewModel::setQuery,
                onOpenStation = { station ->
                    navController.openStation(graph, station)
                },
                onToggleFavourite = graph.libraryRepository::toggleFavourite,
                onOpenMap = {
                    navController.navigate(Routes.MAP) { launchSingleTop = true }
                },
                onOpenFilters = exploreViewModel::openFilters,
                onCloseFilters = exploreViewModel::closeFilters,
                onApplyFilters = exploreViewModel::applyFilters,
                onSpin = exploreViewModel::spin,
                favouriteIds = libraryState.favourites.map { it.station.id }.toSet(),
            )
        }
        composable(Routes.MAP) { MapPlaceholder() }
        composable(Routes.PLAYER) {
            NowPlayingScreen(
                state = playerState.playback,
                isFavourite = playerState.isFavourite,
                receiverId = playerState.receiverId,
                visualizer = { modifier ->
                    ReceiverPanel(
                        source = graph.visualizerSource,
                        receiverId = playerState.receiverId,
                        playing = playerState.playback is PlaybackUiState.Playing,
                        accent = accent,
                        animate = !reduceMotion,
                        modifier = modifier,
                    )
                },
                onTogglePlay = playerViewModel::togglePlay,
                onToggleFavourite = playerViewModel::toggleFavourite,
                onSleep = playerViewModel::setSleep,
                onNextReceiver = playerViewModel::nextReceiver,
                onSpin = exploreViewModel::spin,
                sleepActive = playerState.sleepActive,
                sleepRemainingMs = playerState.sleepRemainingMs,
            )
        }
        composable(Routes.LIBRARY) {
            LibraryScreen(
                favourites = libraryState.favourites,
                recents = libraryState.recents,
                onOpenStation = { station ->
                    navController.openStation(graph, station)
                },
                onToggleFavourite = libraryViewModel::toggleFavourite,
                onExport = onExport,
            )
        }
    }
}

private fun NavHostController.openStation(graph: AppGraph, station: Station) {
    graph.playbackRepository.tune(station)
    navigate(Routes.PLAYER) { launchSingleTop = true }
}
