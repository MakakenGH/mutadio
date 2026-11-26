package app.mutadio

import android.content.Context
import app.mutadio.core.data.DirectoryCache
import app.mutadio.core.data.LibraryRepository
import app.mutadio.core.data.SettingsRepository
import app.mutadio.core.explore.ExploreRepository
import app.mutadio.core.net.HttpFactory
import app.mutadio.core.net.RadioBrowserClient
import app.mutadio.playback.PcmTap
import app.mutadio.playback.PlaybackRepository
import app.mutadio.viz.SyntheticSpectrum
import app.mutadio.viz.VisualizerSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/**
 * Manual dependency graph for the single-module app. Cache data lives under
 * `cacheDir`, user data under `filesDir`; one directory client is shared so
 * the polite request spacing applies to every screen.
 */
class AppGraph(context: Context) {

    val appContext: Context = context.applicationContext

    val settingsRepository = SettingsRepository(File(appContext.filesDir, "settings.json"))

    val libraryRepository = LibraryRepository(File(appContext.filesDir, "library.json"))

    val directory = RadioBrowserClient(
        cache = DirectoryCache(File(appContext.cacheDir, "directory-cache")),
        httpClient = HttpFactory.create(File(appContext.cacheDir, "http-cache")),
    )

    val exploreRepository = ExploreRepository(directory)

    /**
     * One tap shared by the playback service (audio thread writes) and the NOW
     * screen (UI thread reads), plus the single spectrum source built on it.
     */
    val pcmTap = PcmTap()

    val visualizerSource = VisualizerSource(pcmTap, SyntheticSpectrum())

    private val playbackScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val playbackRepository = PlaybackRepository(
        context = appContext,
        scope = playbackScope,
        directory = directory,
        settings = settingsRepository,
        library = libraryRepository,
    )
}
