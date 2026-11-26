package app.mutadio.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink

/**
 * Builds the normal Media3 audio sink inside a [TapAudioSink]. Offload is left
 * at DefaultAudioSink's default (off) so decoded PCM always reaches the sink
 * and therefore the visualizer tap.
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
        val sink = DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .build()
        return TapAudioSink(sink, tap)
    }
}
