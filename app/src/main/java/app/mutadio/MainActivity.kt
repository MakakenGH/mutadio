package app.mutadio

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import app.mutadio.core.model.Station
import app.mutadio.playback.PlaybackService
import app.mutadio.ui.shell.MutadioApp

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val graph = (application as MutadioApplication).graph
        setContent {
            MutadioApp(graph = graph)
        }
        if (BuildConfig.DEBUG && savedInstanceState == null) {
            tuneDebugStationFromIntent(intent, graph)
        }
    }

    /**
     * Debug-only hook for `scripts/check_background.sh`: a launch intent can
     * name a station and an HTTP(S) stream so the script does not depend on UI
     * taps. Release builds never read these extras.
     */
    private fun tuneDebugStationFromIntent(intent: Intent?, graph: AppGraph) {
        val url = intent?.getStringExtra(EXTRA_DEBUG_STREAM_URL)
            ?.trim()
            ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
            ?: return
        val name = intent.getStringExtra(EXTRA_DEBUG_STATION_NAME)
            ?.trim()
            ?.takeIf(String::isNotEmpty)
            ?: "MUTADIO TEST SIGNAL"
        graph.playbackRepository.tune(
            Station(
                id = PlaybackService.DEBUG_TEST_STATION_ID,
                name = name,
                url = url,
                resolvedUrl = null,
                homepage = null,
                faviconUrl = null,
                tags = emptyList(),
                country = "Test",
                countryCode = "ZZ",
                languages = emptyList(),
                votes = 0,
                codec = "MP3",
                bitrateKbps = 128,
                isHls = false,
                lastCheckOk = true,
                clickTrend = 0,
                latitude = null,
                longitude = null,
            ),
        )
    }

    companion object {
        /** Debug-only extra keys used by `scripts/check_background.sh`. */
        const val EXTRA_DEBUG_STATION_NAME = "app.mutadio.debug.STATION_NAME"
        const val EXTRA_DEBUG_STREAM_URL = "app.mutadio.debug.STREAM_URL"
    }
}
