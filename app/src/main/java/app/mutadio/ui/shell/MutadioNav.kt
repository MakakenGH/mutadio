package app.mutadio.ui.shell

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import app.mutadio.AppGraph
import app.mutadio.BuildConfig
import app.mutadio.core.model.Accent
import app.mutadio.core.model.Station
import app.mutadio.playback.PlaybackUiState
import app.mutadio.ui.explore.ExploreScreen
import app.mutadio.ui.explore.ExploreUiState
import app.mutadio.ui.explore.ExploreViewModel
import app.mutadio.ui.library.LibraryScreen
import app.mutadio.ui.library.LibraryUiState
import app.mutadio.ui.library.LibraryViewModel
import app.mutadio.ui.map.MapScreen
import app.mutadio.ui.map.MapViewModel
import app.mutadio.ui.player.NowPlayingScreen
import app.mutadio.ui.player.PlayerUiState
import app.mutadio.ui.player.PlayerViewModel
import app.mutadio.ui.player.ReceiverPanel
import app.mutadio.ui.player.shouldAnimateReceiver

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

fun tabForRoute(route: String?): Tab? = Tab.entries.firstOrNull { it.route == route }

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
    onTuneStation: (Station, List<Station>) -> Unit,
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
                    navController.openStation(
                        station = station,
                        queue = StationQueues.explore(
                            query = exploreState.query,
                            results = exploreState.results,
                            home = exploreState.home,
                            tuned = station,
                        ),
                        onTuneStation = onTuneStation,
                    )
                },
                onToggleFavourite = graph.libraryRepository::toggleFavourite,
                onOpenMap = {
                    navController.navigate(Routes.MAP) { launchSingleTop = true }
                },
                onOpenFilters = exploreViewModel::openFilters,
                onCloseFilters = exploreViewModel::closeFilters,
                onApplyFilters = exploreViewModel::applyFilters,
                onSpin = exploreViewModel::spin,
                worldDots = graph.worldDots,
                favouriteIds = libraryState.favourites.map { it.station.id }.toSet(),
            )
        }
        composable(Routes.MAP) {
            val mapViewModel: MapViewModel = viewModel(
                factory = remember(graph) {
                    viewModelFactory {
                        initializer {
                            MapViewModel(
                                directory = graph.directory,
                                settings = graph.settingsRepository,
                                log = { message ->
                                    if (BuildConfig.DEBUG) Log.d("MapViewModel", message)
                                },
                            )
                        }
                    }
                },
            )
            val mapState by mapViewModel.state.collectAsStateWithLifecycle()

            MapScreen(
                state = mapState,
                dots = graph.worldDots,
                onLoad = mapViewModel::load,
                onViewportChange = mapViewModel::setViewport,
                onSelect = mapViewModel::select,
                onClearSelection = mapViewModel::clearSelection,
                onOpenStation = { station, queue ->
                    onTuneStation(station, queue)
                    mapViewModel.clearSelection()
                    navController.navigate(Routes.PLAYER) { launchSingleTop = true }
                },
                onClose = { navController.popBackStack() },
            )
        }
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
                        animate = shouldAnimateReceiver(
                            reduceMotion = reduceMotion,
                            playback = playerState.playback,
                        ),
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
                    navController.openStation(
                        station = station,
                        queue = StationQueues.library(
                            favourites = libraryState.favourites.map { it.station },
                            recents = libraryState.recents.map { it.station },
                            tuned = station,
                        ),
                        onTuneStation = onTuneStation,
                    )
                },
                onToggleFavourite = libraryViewModel::toggleFavourite,
                onExport = onExport,
            )
        }
    }
}

private fun NavHostController.openStation(
    station: Station,
    queue: List<Station>,
    onTuneStation: (Station, List<Station>) -> Unit,
) {
    onTuneStation(station, queue)
    navigate(Routes.PLAYER) { launchSingleTop = true }
}
