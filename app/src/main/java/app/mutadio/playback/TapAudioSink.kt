package app.mutadio.playback

import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer

/**
 * Runs the visualizer tap inside playback's exception boundary. A tap defect
 * must never escape into the audio renderer; the first failure is reported,
 * later failures stay quiet to avoid per-buffer log spam.
 */
internal class TapPublishGuard(
    private val onFirstFailure: (Throwable) -> Unit,
) {
    private var reported = false

    inline fun run(block: () -> Unit) {
        try {
            block()
        } catch (failure: Exception) {
            if (!reported) {
                reported = true
                onFirstFailure(failure)
            }
        }
    }
}

/**
 * Wraps the real audio sink and copies each decoded PCM buffer into [PcmTap]
 * before delegating. The tap gets a duplicate, so ExoPlayer's buffer position
 * and limit are untouched for AudioTrack.
 *
 * Media3 1.5.1 signatures: `configure(Format, int, int[])` and
 * `handleBuffer(ByteBuffer, long, int)` from [AudioSink]. The injectable
 * `reportTapFailure` exists so tests can observe the boundary without Android's
 * `Log`.
 */
@OptIn(UnstableApi::class)
class TapAudioSink(
    delegate: AudioSink,
    private val tap: PcmTap,
    reportTapFailure: (Throwable) -> Unit = { failure ->
        Log.e("TapAudioSink", "visualizer tap failed; playback continues", failure)
    },
) : ForwardingAudioSink(delegate) {

    private val publishGuard = TapPublishGuard(reportTapFailure)

    override fun configure(
        format: Format,
        specifiedBufferSize: Int,
        outputChannels: IntArray?,
    ) {
        // A malformed format or a tap defect must not break audio configuration
        // either; this uses the same first-failure boundary as handleBuffer.
        publishGuard.run {
            tap.onFormat(format.sampleRate, format.channelCount, format.pcmEncoding)
        }
        super.configure(format, specifiedBufferSize, outputChannels)
    }

    override fun handleBuffer(
        buffer: ByteBuffer,
        presentationTimeUs: Long,
        encodedAudioBytes: Int,
    ): Boolean {
        // For PCM, Media3 may report encodedAudioBytes=1 even though the whole
        // buffer is decoded audio; tap the duplicate's full remaining range.
        publishGuard.run {
            tap.publish(buffer.duplicate(), SystemClock.elapsedRealtime())
        }
        return super.handleBuffer(buffer, presentationTimeUs, encodedAudioBytes)
    }
}
