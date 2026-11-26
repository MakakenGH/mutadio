package app.mutadio.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink

/**
 * Wraps the renderers factory's normal audio sink in a [TapAudioSink] so the
 * visualizer sees decoded PCM. Delegating construction to the superclass keeps
 * future Media3 sink defaults (including offload remaining off by default)
 * intact.
 *
 * Media3 1.5.1 signature:
 * `protected AudioSink buildAudioSink(Context, boolean enableFloatOutput,
 * boolean enableAudioTrackPlaybackParams)`.
 */
@OptIn(UnstableApi::class)
class TapRenderersFactory(
    context: Context,
    private val tap: PcmTap,
) : DefaultRenderersFactory(context) {

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
    ): AudioSink {
        val sink = checkNotNull(
            super.buildAudioSink(context, enableFloatOutput, enableAudioTrackPlaybackParams),
        ) {
            "DefaultRenderersFactory returned no audio sink"
        }
        return TapAudioSink(sink, tap)
    }
}
