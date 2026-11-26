package app.mutadio.ui.shell

import android.content.Intent
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.mutadio.AppGraph
import app.mutadio.BuildConfig
import app.mutadio.core.data.Settings
import app.mutadio.core.model.Station
import app.mutadio.playback.PcmTap
import app.mutadio.ui.explore.ExploreViewModel
import app.mutadio.ui.library.LibraryViewModel
import app.mutadio.ui.player.PlayerViewModel
import app.mutadio.ui.settings.SettingsSheet
import app.mutadio.ui.theme.LocalMutadioPalette
import app.mutadio.ui.theme.MutadioTheme
import app.mutadio.ui.theme.MutadioType
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect

@Composable
fun MutadioApp(graph: AppGraph) {
    val settings by graph.settingsRepository.settings.collectAsStateWithLifecycle()

    MutadioTheme(accent = settings.accent) {
        MutadioShell(graph, settings)
    }
}

@Composable
private fun MutadioShell(graph: AppGraph, settings: Settings) {
    val palette = LocalMutadioPalette.current
    val navController = rememberNavController()
    val context = LocalContext.current

    val exploreViewModel: ExploreViewModel = viewModel(
        factory = remember(graph) {
            viewModelFactory {
                initializer {
                    ExploreViewModel(graph.exploreRepository, graph.settingsRepository)
                }
            }
        },
    )
    val libraryViewModel: LibraryViewModel = viewModel(
        factory = remember(graph) {
            viewModelFactory {
                initializer { LibraryViewModel(graph.libraryRepository) }
            }
        },
    )
    val playerViewModel: PlayerViewModel = viewModel(
        factory = remember(graph) {
            viewModelFactory {
                initializer {
                    PlayerViewModel(
                        playback = graph.playbackRepository,
                        library = graph.libraryRepository,
                        settings = graph.settingsRepository,
                    )
                }
            }
        },
    )
    val exploreState by exploreViewModel.state.collectAsStateWithLifecycle()
    val libraryState by libraryViewModel.state.collectAsStateWithLifecycle()
    val playerState by playerViewModel.state.collectAsStateWithLifecycle()

    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    val requestNotifications = rememberNotificationPermissionRequest()
    val tuneStation: (Station, List<Station>) -> Unit = remember(graph, requestNotifications) {
        { station, queue ->
            // Ask on the first UI tune of the process; playback starts either
            // way, so a denied prompt never blocks the radio.
            requestNotifications()
            graph.playbackRepository.tune(station, queue)
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route
    val selectedTab = tabForRoute(route)
    val fullScreen = route == Routes.MAP

    // The spin collector starts once, so read the latest visible list rather
    // than the Explore state captured when the effect launched.
    val latestExploreState by rememberUpdatedState(exploreState)

    val exportLibrary: () -> Unit = remember(libraryViewModel, context) {
        {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Mutadio library")
                putExtra(Intent.EXTRA_TEXT, libraryViewModel.exportJson())
            }
            context.startActivity(Intent.createChooser(intent, "Export library"))
        }
    }

    LaunchedEffect(graph.playbackRepository) {
        graph.playbackRepository.connect()
    }

    LaunchedEffect(exploreViewModel, tuneStation) {
        exploreViewModel.spins.collect { station ->
            tuneStation(
                station,
                StationQueues.explore(
                    query = latestExploreState.query,
                    results = latestExploreState.results,
                    home = latestExploreState.home,
                    tuned = station,
                ),
            )
            navController.navigate(Routes.PLAYER) { launchSingleTop = true }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = palette.background,
    ) {
        // The map is edge-to-edge and handles its own status/navigation bar
        // insets; every other surface stays inside the safe drawing area.
        val shellInsets = if (fullScreen) {
            Modifier
        } else {
            Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(shellInsets),
        ) {
            if (!fullScreen) {
                WordmarkBar(tap = graph.pcmTap, onOpenSettings = { settingsOpen = true })
            }

            Box(modifier = Modifier.weight(1f)) {
                MutadioNavHost(
                    navController = navController,
                    graph = graph,
                    exploreViewModel = exploreViewModel,
                    exploreState = exploreState,
                    libraryViewModel = libraryViewModel,
                    libraryState = libraryState,
                    playerViewModel = playerViewModel,
                    playerState = playerState,
                    accent = settings.accent,
                    reduceMotion = settings.reduceMotion,
                    onExport = exportLibrary,
                    onTuneStation = tuneStation,
                )
            }

            if (!fullScreen) {
                if (selectedTab == Tab.EXPLORE || selectedTab == Tab.LIBRARY) {
                    MiniPlayerSlot(
                        state = playerState.playback,
                        onOpen = {
                            navController.navigate(Routes.PLAYER) { launchSingleTop = true }
                        },
                        onTogglePlay = playerViewModel::togglePlay,
                    )
                }
                MutadioTabBar(
                    selectedTab = selectedTab,
                    onSelect = { tab ->
                        // Top-level tabs replace the current destination. The
                        // saved-stack form restored PLAYER on top of Explore
                        // after a station had been opened from there.
                        navController.navigate(tab.route) {
                            popUpTo(navController.graph.findStartDestination().id)
                            launchSingleTop = true
                        }
                    },
                )
            }
        }
    }

    if (settingsOpen) {
        SettingsSheet(
            settings = settings,
            onAccentChange = { accent ->
                graph.settingsRepository.update { it.copy(accent = accent) }
            },
            onMinBitrateChange = { kbps ->
                graph.settingsRepository.update { it.copy(minBitrateKbps = kbps) }
            },
            onHttpsOnlyChange = { httpsOnly ->
                graph.settingsRepository.update { it.copy(httpsOnly = httpsOnly) }
            },
            onReduceMotionChange = { reduce ->
                graph.settingsRepository.update { it.copy(reduceMotion = reduce) }
            },
            onReceiverChange = { receiverId ->
                graph.settingsRepository.update { it.copy(receiverId = receiverId) }
            },
            exportJson = graph.libraryRepository::exportJson,
            onDismiss = { settingsOpen = false },
        )
    }
}

@Composable
internal fun WordmarkBar(tap: PcmTap, onOpenSettings: () -> Unit) {
    val palette = LocalMutadioPalette.current
    val settingsInteraction = remember { MutableInteractionSource() }
    val settingsPressed by settingsInteraction.collectIsPressedAsState()
    var diagnosticsVisible by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .testTag("wordmark-bar")
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "MUTADIO",
                style = MutadioType.display.copy(fontWeight = FontWeight.Bold),
                color = palette.accent,
                modifier = Modifier
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onLongPress = {
                                if (BuildConfig.DEBUG) {
                                    diagnosticsVisible = !diagnosticsVisible
                                }
                            },
                        )
                    }
                    .semantics { contentDescription = "MUTADIO" },
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "v${BuildConfig.VERSION_NAME}",
                style = MutadioType.micro,
                color = palette.dim,
                modifier = Modifier.padding(top = 8.dp),
            )
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .semantics { contentDescription = "Settings" }
                    .testTag("settings-open")
                    .background(
                        if (settingsPressed) {
                            palette.accent.copy(alpha = 0.06f)
                        } else {
                            Color.Transparent
                        },
                    )
                    .clickable(
                        interactionSource = settingsInteraction,
                        indication = null,
                        onClick = onOpenSettings,
                    )
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "SET",
                    style = MutadioType.meta,
                    color = palette.mid,
                )
            }
        }

        if (BuildConfig.DEBUG && diagnosticsVisible) {
            TapDiagnostics(tap)
        }
    }
}

/**
 * Debug-only tap readout, revealed by long-pressing MUTADIO. Release builds
 * never compose it. It reports the audio tap directly, so it does not perturb
 * the visualizer's smoothing or steal its snapshot array.
 */
@Composable
private fun TapDiagnostics(tap: PcmTap) {
    val palette = LocalMutadioPalette.current
    var framesPerSecond by remember { mutableFloatStateOf(0f) }
    var lastFrameAgeMs by remember { mutableLongStateOf(-1L) }
    var droppedFrames by remember { mutableLongStateOf(0L) }
    var synthetic by remember { mutableStateOf(true) }
    var fps by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(tap) {
        var lastCount = tap.framesPublished
        var lastAt = SystemClock.elapsedRealtime()
        while (true) {
            delay(500)
            val now = SystemClock.elapsedRealtime()
            val count = tap.framesPublished
            val elapsed = (now - lastAt).coerceAtLeast(1L)
            framesPerSecond = (count - lastCount) * 1_000f / elapsed
            droppedFrames = tap.framesDropped
            val capturedAt = tap.lastCapturedAtMs
            lastFrameAgeMs = if (capturedAt > 0L) {
                (now - capturedAt).coerceAtLeast(0L)
            } else {
                -1L
            }
            synthetic = lastFrameAgeMs < 0L || lastFrameAgeMs > 2_000L
            lastCount = count
            lastAt = now
        }
    }

    LaunchedEffect(Unit) {
        var frames = 0
        var windowStartNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (windowStartNanos == 0L) windowStartNanos = nanos
                frames += 1
                val elapsed = nanos - windowStartNanos
                if (elapsed >= 1_000_000_000L) {
                    fps = frames * 1_000_000_000f / elapsed
                    frames = 0
                    windowStartNanos = nanos
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface)
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        val age = if (lastFrameAgeMs < 0L) "--" else "$lastFrameAgeMs ms"
        val dropped = if (droppedFrames > 0L) " · DROP $droppedFrames" else ""
        Text(
            text = "BUF/S ${formatRate(framesPerSecond)} · AGE $age$dropped",
            style = MutadioType.micro,
            color = palette.mid,
        )
        Text(
            text = "SYNTHETIC ${if (synthetic) "yes" else "no"} · UI FPS " +
                formatRate(fps),
            style = MutadioType.micro,
            color = if (synthetic) palette.warning else palette.dim,
        )
    }
}

private fun formatRate(value: Float): String = String.format(Locale.US, "%.1f", value)

@Composable
private fun MutadioTabBar(
    selectedTab: Tab?,
    onSelect: (Tab) -> Unit,
) {
    val palette = LocalMutadioPalette.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface),
    ) {
        HorizontalDivider(thickness = 1.dp, color = palette.line)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Tab.entries.forEach { tab ->
                val selected = tab == selectedTab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = selected,
                            onClick = { onSelect(tab) },
                            role = Role.Tab,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        )
                        .semantics { contentDescription = tab.label }
                        .testTag(tab.testTag),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(palette.accent),
                        )
                    }
                    Text(
                        text = tab.label,
                        style = MutadioType.meta.copy(fontWeight = FontWeight.Medium),
                        color = if (selected) palette.accent else palette.dim,
                    )
                }
            }
        }
    }
}
