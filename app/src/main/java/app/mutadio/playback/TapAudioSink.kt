package app.mutadio.playback

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer

/**
 * Wraps the real audio sink and copies each decoded PCM buffer into [PcmTap]
 * before delegating. The tap gets a duplicate, so ExoPlayer's buffer position
 * and limit are untouched for AudioTrack.
 *
 * Media3 1.5.1 signatures: `configure(Format, int, int[])` and
 * `handleBuffer(ByteBuffer, long, int)` from [AudioSink].
 */
@OptIn(UnstableApi::class)
class TapAudioSink(
    delegate: AudioSink,
    private val tap: PcmTap,
) : ForwardingAudioSink(delegate) {

    override fun configure(
        format: Format,
        specifiedBufferSize: Int,
        outputChannels: IntArray?,
    ) {
        tap.onFormat(format.sampleRate, format.channelCount, format.pcmEncoding)
        super.configure(format, specifiedBufferSize, outputChannels)
    }

    override fun handleBuffer(
        buffer: ByteBuffer,
        presentationTimeUs: Long,
        encodedAudioBytes: Int,
    ): Boolean {
        // For PCM, Media3 may report encodedAudioBytes=1 even though the whole
        // buffer is decoded audio; tap the duplicate's full remaining range.
        tap.publish(buffer.duplicate(), SystemClock.elapsedRealtime())
        return super.handleBuffer(buffer, presentationTimeUs, encodedAudioBytes)
    }
}
