package app.mutadio.playback

import com.google.common.truth.Truth.assertThat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.math.abs
import org.junit.Test

class PcmTapTest {

    private val pcm16 = 2

    @Test
    fun `snapshot is null until a format and frame exist`() {
        val tap = PcmTap()

        assertThat(tap.snapshot(0)).isNull()

        tap.onFormat(48_000, 1, pcm16)
        assertThat(tap.snapshot(0)).isNull()
    }

    @Test
    fun `published audio slides in as the latest window`() {
        val tap = PcmTap()
        tap.onFormat(48_000, 1, pcm16)

        tap.publish(pcm16Mono(FloatArray(1024) { 0.25f }), 100)
        var frame = tap.snapshot(100)!!
        assertThat(frame.samples).hasLength(2048)
        assertThat(frame.sampleRateHz).isEqualTo(48_000)
        assertThat(frame.capturedAtMs).isEqualTo(100)
        assertThat(frame.samples[0]).isWithin(1e-4f).of(0f)
        assertThat(frame.samples[1023]).isWithin(1e-4f).of(0f)
        assertThat(frame.samples[1024]).isWithin(1e-4f).of(0.25f)
        assertThat(frame.samples[2047]).isWithin(1e-4f).of(0.25f)

        tap.publish(pcm16Mono(FloatArray(1024) { 0.5f }), 200)
        frame = tap.snapshot(200)!!
        assertThat(frame.samples[0]).isWithin(1e-4f).of(0.25f)
        assertThat(frame.samples[1023]).isWithin(1e-4f).of(0.25f)
        assertThat(frame.samples[1024]).isWithin(1e-4f).of(0.5f)
        assertThat(frame.samples[2047]).isWithin(1e-4f).of(0.5f)
    }

    @Test
    fun `publish leaves the input buffer position and limit unchanged`() {
        val tap = PcmTap()
        tap.onFormat(48_000, 1, pcm16)
        val buffer = pcm16Mono(FloatArray(1024) { 0.25f })
        buffer.position(4)
        val beforePosition = buffer.position()
        val beforeLimit = buffer.limit()

        tap.publish(buffer, 100)

        assertThat(buffer.position()).isEqualTo(beforePosition)
        assertThat(buffer.limit()).isEqualTo(beforeLimit)
        assertThat(tap.snapshot(100)!!.samples).hasLength(2048)
    }

    @Test
    fun `a buffer longer than the window keeps the newest samples`() {
        val tap = PcmTap()
        tap.onFormat(48_000, 1, pcm16)

        val samples = FloatArray(3072)
        for (index in 0 until 1024) samples[index] = 0.1f
        for (index in 1024 until 2048) samples[index] = 0.2f
        for (index in 2048 until 3072) samples[index] = 0.3f
        tap.publish(pcm16Mono(samples), 100)

        val frame = tap.snapshot(100)!!
        assertThat(frame.samples).hasLength(2048)
        assertThat(frame.samples[0]).isWithin(1e-4f).of(0.2f)
        assertThat(frame.samples[1023]).isWithin(1e-4f).of(0.2f)
        assertThat(frame.samples[1024]).isWithin(1e-4f).of(0.3f)
        assertThat(frame.samples[2047]).isWithin(1e-4f).of(0.3f)
    }

    @Test
    fun `format change clears the window and exposes the new rate`() {
        val tap = PcmTap()
        tap.onFormat(48_000, 1, pcm16)
        tap.publish(pcm16Mono(FloatArray(2048) { 0.5f }), 100)

        tap.onFormat(44_100, 2, pcm16)

        assertThat(tap.sampleRateHz).isEqualTo(44_100)
        assertThat(tap.snapshot(100)).isNull()

        tap.publish(pcm16Stereo(FloatArray(1024) { 0.25f }), 200)
        val frame = tap.snapshot(200)!!
        assertThat(frame.sampleRateHz).isEqualTo(44_100)
        assertThat(frame.samples[1024]).isWithin(1e-4f).of(0.25f)
    }

    @Test
    fun `reconfiguring with the same format also resets the window`() {
        val tap = PcmTap()
        tap.onFormat(48_000, 1, pcm16)
        tap.publish(pcm16Mono(FloatArray(2048) { 0.5f }), 100)
        assertThat(tap.snapshot(100)).isNotNull()

        tap.onFormat(48_000, 1, pcm16)

        assertThat(tap.sampleRateHz).isEqualTo(48_000)
        assertThat(tap.lastCapturedAtMs).isEqualTo(0)
        assertThat(tap.snapshot(100)).isNull()
    }

    @Test
    fun `frames and last capture are readable for diagnostics`() {
        val tap = PcmTap()
        assertThat(tap.framesPublished).isEqualTo(0)
        assertThat(tap.lastCapturedAtMs).isEqualTo(0)

        tap.onFormat(48_000, 1, pcm16)
        tap.publish(pcm16Mono(FloatArray(256) { 0.5f }), 1_234)
        assertThat(tap.framesPublished).isEqualTo(1)
        assertThat(tap.lastCapturedAtMs).isEqualTo(1_234)

        tap.publish(pcm16Mono(FloatArray(256) { 0.5f }), 1_300)
        assertThat(tap.framesPublished).isEqualTo(2)
        assertThat(tap.lastCapturedAtMs).isEqualTo(1_300)
    }

    @Test(timeout = 10_000)
    fun `publish drops instead of waiting when the snapshot lock is held`() {
        val lock = ReentrantLock()
        val tap = PcmTap(lock)
        tap.onFormat(48_000, 1, pcm16)
        tap.publish(pcm16Mono(FloatArray(2048) { 0.25f }), 100)
        assertThat(tap.framesPublished).isEqualTo(1)

        val held = CountDownLatch(1)
        val release = CountDownLatch(1)
        val holder = thread(name = "snapshot-lock-holder") {
            lock.lock()
            try {
                held.countDown()
                release.await()
            } finally {
                lock.unlock()
            }
        }

        assertThat(held.await(5, TimeUnit.SECONDS)).isTrue()
        try {
            // If publish waited for the lock, this would deadlock until the
            // rollout timeout instead of incrementing the drop counter.
            tap.publish(pcm16Mono(FloatArray(2048) { 0.5f }), 200)

            assertThat(tap.framesPublished).isEqualTo(1)
            assertThat(tap.framesDropped).isEqualTo(1)
        } finally {
            release.countDown()
            holder.join(5_000)
        }

        tap.publish(pcm16Mono(FloatArray(2048) { 0.75f }), 300)
        assertThat(tap.framesPublished).isEqualTo(2)
        assertThat(tap.framesDropped).isEqualTo(1)
        assertThat(tap.snapshot(300)!!.samples[0]).isWithin(1e-4f).of(0.75f)
    }

    @Test(timeout = 10_000)
    fun `concurrent publish and snapshot never returns a torn frame`() {
        val tap = PcmTap()
        tap.onFormat(48_000, 1, pcm16)

        val buffer = ByteBuffer.allocateDirect(2048 * 2).order(ByteOrder.LITTLE_ENDIAN)
        val start = CountDownLatch(1)
        val publishing = AtomicBoolean(true)
        val failure = AtomicReference<Throwable?>(null)
        var snapshots = 0

        val publisher = thread(name = "pcm-publisher") {
            try {
                start.await()
                repeat(2_000) { generation ->
                    val raw = (generation % 100 + 1) * 100
                    buffer.clear()
                    repeat(2048) { buffer.putShort(raw.toShort()) }
                    buffer.flip()
                    tap.publish(buffer, generation.toLong())
                }
            } catch (error: Throwable) {
                failure.compareAndSet(null, error)
            } finally {
                publishing.set(false)
            }
        }

        val consumer = thread(name = "pcm-consumer") {
            try {
                start.await()
                while (publishing.get()) {
                    val frame = tap.snapshot(0) ?: continue
                    checkFrame(frame)
                    snapshots += 1
                }
                repeat(50) {
                    val frame = tap.snapshot(0) ?: error("no frame after publishing")
                    checkFrame(frame)
                    snapshots += 1
                }
            } catch (error: Throwable) {
                failure.compareAndSet(null, error)
            }
        }

        start.countDown()
        publisher.join()
        consumer.join()

        assertThat(failure.get()).isNull()
        assertThat(snapshots).isAtLeast(1)
        assertThat(tap.framesPublished).isAtLeast(1)
        assertThat(tap.framesPublished + tap.framesDropped).isEqualTo(2_000)
    }

    private fun checkFrame(frame: PcmFrame) {
        val samples = frame.samples
        check(samples.size == 2048) { "frame length ${samples.size}" }
        val first = samples[0]
        check(first.isFinite()) { "non-finite sample $first" }
        for (sample in samples) {
            check(sample.isFinite()) { "non-finite sample $sample" }
            check(abs(sample - first) < 1e-6f) { "torn frame: $first vs $sample" }
        }
    }

    private fun pcm16Mono(samples: FloatArray): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (sample in samples) {
            buffer.putShort((sample.coerceIn(-1f, 1f) * 32767f).toInt().toShort())
        }
        buffer.position(0)
        return buffer
    }

    private fun pcm16Stereo(samples: FloatArray): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(samples.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (sample in samples) {
            val raw = (sample.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
            buffer.putShort(raw)
            buffer.putShort(raw)
        }
        buffer.position(0)
        return buffer
    }
}
