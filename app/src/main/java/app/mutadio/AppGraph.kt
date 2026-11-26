package app.mutadio

import android.content.Context
import android.util.Log
import app.mutadio.core.data.DirectoryCache
import app.mutadio.core.data.LibraryRepository
import app.mutadio.core.data.SettingsRepository
import app.mutadio.core.explore.ExploreRepository
import app.mutadio.core.geo.WorldDots
import app.mutadio.core.net.HttpFactory
import app.mutadio.core.net.RadioBrowserClient
import app.mutadio.playback.PcmTap
import app.mutadio.playback.PlaybackRepository
import app.mutadio.viz.SyntheticSpectrum
import app.mutadio.viz.VisualizerSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.Response
import java.io.File
import java.io.IOException

/**
 * Manual dependency graph for the single-module app. Cache data lives under
 * `cacheDir`, user data under `filesDir`; one directory client is shared so
 * the polite request spacing applies to every screen.
 */
class AppGraph(context: Context) {

    val appContext: Context = context.applicationContext

    val settingsRepository = SettingsRepository(File(appContext.filesDir, "settings.json"))

    val libraryRepository = LibraryRepository(File(appContext.filesDir, "library.json"))

    /**
     * Debug-only network trace for the DoD: host and path, never headers or
     * bodies. Release builds use OkHttp's no-op listener.
     */
    private val httpEventListener: EventListener = if (BuildConfig.DEBUG) {
        object : EventListener() {
            override fun callStart(call: Call) {
                val url = call.request().url
                Log.d(TAG, "HTTP ${call.request().method} ${url.host}${url.encodedPath}")
            }

            override fun responseHeadersEnd(call: Call, response: Response) {
                val url = call.request().url
                Log.d(TAG, "HTTP ${response.code} ${url.host}${url.encodedPath}")
            }

            override fun callFailed(call: Call, ioe: IOException) {
                val url = call.request().url
                Log.d(
                    TAG,
                    "HTTP failed ${url.host}${url.encodedPath}: ${ioe.javaClass.simpleName}",
                )
            }
        }
    } else {
        EventListener.NONE
    }

    val directory = RadioBrowserClient(
        cache = DirectoryCache(File(appContext.cacheDir, "directory-cache")),
        httpClient = HttpFactory.create(
            cacheDirectory = File(appContext.cacheDir, "http-cache"),
            eventListener = httpEventListener,
        ),
    )

    val exploreRepository = ExploreRepository(directory)

    /**
     * The baked half-degree land field, parsed once and shared by the Explore
     * preview and the full map. A missing or corrupt packaged asset must not
     * crash the app: the map still renders station clusters over empty sea.
     */
    val worldDots: WorldDots by lazy {
        try {
            appContext.assets.open(WORLD_DOTS_ASSET).use { input ->
                WorldDots.parse(input.readBytes())
            }
        } catch (e: Exception) {
            Log.e(TAG, "world dots asset unavailable", e)
            WorldDots(ByteArray(WorldDots.DEFAULT_WIDTH * WorldDots.DEFAULT_HEIGHT / 8))
        }
    }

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

    private companion object {
        const val TAG = "AppGraph"
        const val WORLD_DOTS_ASSET = "world_dots.bin"
    }
}
