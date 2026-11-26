package app.mutadio.playback

import androidx.media3.common.Format
import androidx.media3.exoplayer.audio.AudioSink
import com.google.common.truth.Truth.assertThat
import java.lang.reflect.Proxy
import org.junit.Test

/**
 * The configure half of the tap boundary: a tap failure must not abort audio
 * configuration, and the delegate must still receive the format.
 */
class TapAudioSinkTest {

    @Test
    fun `a failing tap format is contained and the delegate still configures`() {
        val failingTap = object : PcmTap() {
            override fun onFormat(sampleRateHz: Int, channelCount: Int, encoding: Int) {
                throw IllegalStateException("tap format failure")
            }
        }
        var configurations = 0
        val delegate = Proxy.newProxyInstance(
            AudioSink::class.java.classLoader,
            arrayOf(AudioSink::class.java),
        ) { _, method, _ ->
            if (method.name == "configure") configurations += 1
            defaultValue(method.returnType)
        } as AudioSink
        val failures = mutableListOf<Throwable>()

        val sink = TapAudioSink(delegate, failingTap) { failures += it }
        sink.configure(
            Format.Builder()
                .setSampleRate(48_000)
                .setChannelCount(2)
                .setPcmEncoding(2)
                .build(),
            specifiedBufferSize = 0,
            outputChannels = null,
        )

        assertThat(configurations).isEqualTo(1)
        assertThat(failures).hasSize(1)
        assertThat(failures.single()).hasMessageThat().isEqualTo("tap format failure")
    }

    private fun defaultValue(type: Class<*>): Any? = when (type) {
        java.lang.Boolean.TYPE -> false
        java.lang.Integer.TYPE -> 0
        java.lang.Long.TYPE -> 0L
        java.lang.Float.TYPE -> 0f
        java.lang.Double.TYPE -> 0.0
        java.lang.Byte.TYPE -> 0.toByte()
        java.lang.Short.TYPE -> 0.toShort()
        java.lang.Character.TYPE -> '\u0000'
        else -> null
    }
}
