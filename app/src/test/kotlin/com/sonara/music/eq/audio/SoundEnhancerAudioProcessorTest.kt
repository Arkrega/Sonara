package com.sonara.music.eq.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.sonara.music.eq.data.EnhancerConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class SoundEnhancerAudioProcessorTest {
    @Test
    fun `enhancer disabled passes audio unmodified`() {
        val processor = createProcessor(EnhancerConfig(enabled = false, bassDb = 8f, compressor = true))
        val input = stereoBuffer(2048) { i -> ((i % 2000) - 1000).toShort() }
        val original = input.toByteArrayCopy()

        processor.queueInput(input)
        val output = processor.output
        val bytes = output.toByteArrayCopy()

        assertEquals(original.size, bytes.size)
        assertTrue(original.contentEquals(bytes))
    }

    @Test
    fun `enabled neutral config is a bit-exact passthrough`() {
        val processor = createProcessor(EnhancerConfig(enabled = true))
        val input = stereoBuffer(1024) { i -> ((i * 37) % 30000 - 15000).toShort() }
        val original = input.toByteArrayCopy()

        processor.queueInput(input)
        assertTrue(original.contentEquals(processor.output.toByteArrayCopy()))
    }

    @Test
    fun `direct output buffer is reused across queueInput calls`() {
        val processor = createProcessor(EnhancerConfig(enabled = true, bassDb = 6f))
        processor.queueInput(stereoBuffer(512) { 1000 })
        val first = processor.output
        processor.queueInput(stereoBuffer(512) { 2000 })
        assertSame(first, processor.output)
    }

    @Test
    fun `bass boost raises low frequencies more than high frequencies`() {
        val low = process(EnhancerConfig(enabled = true, bassDb = 12f), 48_000, 2, 48_000, 60.0, 0.2)
        val high = process(EnhancerConfig(enabled = true, bassDb = 12f), 48_000, 2, 48_000, 6_000.0, 0.2)

        val lowRatio = rms(low, channel = 0, skipFrames = 12_000) / rms(sineFrames(48_000, 2, 48_000, 60.0, 0.2), 0, 12_000)
        val highRatio = rms(high, channel = 0, skipFrames = 12_000) / rms(sineFrames(48_000, 2, 48_000, 6_000.0, 0.2), 0, 12_000)

        assertTrue("low ratio = $lowRatio", lowRatio > 2.5f && lowRatio < 4.5f)
        assertTrue("high ratio = $highRatio", abs(highRatio - 1f) < 0.15f)
    }

    @Test
    fun `clarity boost raises treble`() {
        val out = process(EnhancerConfig(enabled = true, clarityDb = 12f), 48_000, 2, 48_000, 10_000.0, 0.15)
        val ratio = rms(out, 0, 12_000) / rms(sineFrames(48_000, 2, 48_000, 10_000.0, 0.15), 0, 12_000)
        assertTrue("clarity ratio = $ratio", ratio > 2.5f)
    }

    @Test
    fun `zero width collapses stereo to mono`() {
        val frames = 4_800
        val leftOnly = leftOnlyBuffer(frames, 48_000, 1_000.0, 0.4)
        val processor = createProcessor(EnhancerConfig(enabled = true, width = 0f))
        processor.queueInput(leftOnly)
        val out = processor.output.toShortArrayCopy()

        var maxDiff = 0
        for (f in 0 until frames) {
            maxDiff = maxOf(maxDiff, abs(out[f * 2].toInt() - out[f * 2 + 1].toInt()))
        }
        assertTrue("max channel diff = $maxDiff", maxDiff <= 1)
    }

    @Test
    fun `wide stereo expands side signal`() {
        val frames = 4_800
        val leftOnly = leftOnlyBuffer(frames, 48_000, 1_000.0, 0.3)
        val inputRms = rms(leftOnly.toShortArrayCopy(), 0, 0)
        val processor = createProcessor(EnhancerConfig(enabled = true, width = 1.5f))
        processor.queueInput(leftOnly)
        val out = processor.output.toShortArrayCopy()

        val leftRatio = rms(out, 0, 0) / inputRms
        val rightRatio = rms(out, 1, 0) / inputRms
        assertTrue("left ratio = $leftRatio", abs(leftRatio - 1.25f) < 0.03f)
        assertTrue("right ratio = $rightRatio", abs(rightRatio - 0.25f) < 0.03f)
    }

    @Test
    fun `full right balance mutes right channel`() {
        val frames = 2_400
        val processor = createProcessor(EnhancerConfig(enabled = true, balance = 1f))
        processor.queueInput(sineFrames(frames, 2, 48_000, 800.0, 0.5))
        val out = processor.output.toShortArrayCopy()
        for (f in 0 until frames) {
            assertEquals(0, out[f * 2 + 1].toInt())
        }
        assertTrue(rms(out, 0, 0) > 0.1f)
    }

    @Test
    fun `compressor tames loud audio but leaves quiet audio untouched`() {
        val frames = 48_000
        val loudIn = sineFrames(frames, 2, 48_000, 2_000.0, 0.8)
        val quietIn = sineFrames(frames, 2, 48_000, 2_000.0, 0.05)

        val loudOut = process(EnhancerConfig(enabled = true, compressor = true), 48_000, 2, frames, 2_000.0, 0.8)
        val quietOut = process(EnhancerConfig(enabled = true, compressor = true), 48_000, 2, frames, 2_000.0, 0.05)

        val loudRatio = rms(loudOut, 0, 12_000) / rms(loudIn, 0, 12_000)
        val quietRatio = rms(quietOut, 0, 12_000) / rms(quietIn, 0, 12_000)
        assertTrue("loud ratio = $loudRatio", loudRatio > 0.25f && loudRatio < 0.75f)
        assertTrue("quiet ratio = $quietRatio", abs(quietRatio - 1f) < 0.02f)
        assertTrue(loudRatio < quietRatio - 0.2f)
    }

    @Test
    fun `mono input produces finite mono output`() {
        val processor = createProcessor(EnhancerConfig(enabled = true, bassDb = 12f, clarityDb = 12f, compressor = true), channels = 1)
        processor.queueInput(sineFrames(4_800, 1, 48_000, 100.0, 0.9))
        val out = processor.output.toShortArrayCopy()
        assertEquals(4_800, out.size)
        assertTrue(out.any { it.toInt() != 0 })
    }

    @Test
    fun `extreme boost clamps without integer wrap-around`() {
        val out = process(
            EnhancerConfig(enabled = true, bassDb = 12f, clarityDb = 12f, width = 1.5f, compressor = true),
            sampleRate = 48_000,
            channels = 2,
            frames = 4_800,
            freq = 80.0,
            amp = 0.99,
        )
        for (f in 0 until out.size / 2) {
            val l = out[f * 2].toInt()
            val r = out[f * 2 + 1].toInt()
            assertTrue("L=$l R=$r", abs(l) <= 32767 && abs(r) <= 32767)
        }
        assertTrue(out.any { abs(it.toInt()) > 10_000 })
    }

    @Test
    fun `reset clears filter and compressor state`() {
        val frames = 4_800
        val config = EnhancerConfig(enabled = true, compressor = true)
        val a = createProcessor(config)
        a.queueInput(sineFrames(frames, 2, 48_000, 1_500.0, 0.9))
        a.flush()

        val quietA = sineFrames(frames, 2, 48_000, 1_500.0, 0.04)
        a.queueInput(quietA)
        val outA = a.output.toShortArrayCopy()

        val b = createProcessor(config)
        b.queueInput(sineFrames(frames, 2, 48_000, 1_500.0, 0.04))
        val outB = b.output.toShortArrayCopy()

        assertTrue(outA.contentEquals(outB))
    }

    @Test
    fun `stereo and mono processing complete well under real-time`() {
        val frames = 48_000
        val processor = createProcessor(
            EnhancerConfig(enabled = true, bassDb = 6f, clarityDb = 4f, width = 1.3f, balance = -0.2f, compressor = true),
        )
        val start = System.nanoTime()
        var remainingFrames = frames
        while (remainingFrames > 0) {
            val chunk = minOf(remainingFrames, 960)
            processor.queueInput(sineFrames(chunk, 2, 48_000, 440.0, 0.5))
            val out = processor.output
            while (out.hasRemaining()) out.get()
            remainingFrames -= chunk
        }
        val elapsedMs = (System.nanoTime() - start) / 1_000_000.0
        assertTrue("processing 1s of audio took $elapsedMs ms", elapsedMs < 1000.0)
    }

    private fun createProcessor(config: EnhancerConfig, channels: Int = 2): SoundEnhancerAudioProcessor {
        val processor = SoundEnhancerAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(48_000, channels, C.ENCODING_PCM_16BIT))
        processor.updateConfig(config)
        processor.flush()
        return processor
    }

    private fun process(
        config: EnhancerConfig,
        sampleRate: Int,
        channels: Int,
        frames: Int,
        freq: Double,
        amp: Double,
    ): ShortArray {
        val processor = SoundEnhancerAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(sampleRate, channels, C.ENCODING_PCM_16BIT))
        processor.updateConfig(config)
        processor.flush()
        processor.queueInput(sineFrames(frames, channels, sampleRate, freq, amp))
        return processor.output.toShortArrayCopy()
    }

    private fun sineFrames(frames: Int, channels: Int, sampleRate: Int, freq: Double, amp: Double): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(frames * channels * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val sample = (sin(2.0 * PI * freq * i / sampleRate) * amp * 32767.0).toInt().toShort()
            repeat(channels) { buf.putShort(sample) }
        }
        buf.flip()
        return buf
    }

    private fun leftOnlyBuffer(frames: Int, sampleRate: Int, freq: Double, amp: Double): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            buf.putShort((sin(2.0 * PI * freq * i / sampleRate) * amp * 32767.0).toInt().toShort())
            buf.putShort(0)
        }
        buf.flip()
        return buf
    }

    private fun stereoBuffer(shorts: Int, generator: (Int) -> Short): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(shorts * 2).order(ByteOrder.LITTLE_ENDIAN)
        repeat(shorts) { buf.putShort(generator(it)) }
        buf.flip()
        return buf
    }

    private fun ByteBuffer.toByteArrayCopy(): ByteArray {
        val dup = duplicate()
        val bytes = ByteArray(dup.remaining())
        dup.get(bytes)
        return bytes
    }

    private fun ByteBuffer.toShortArrayCopy(): ShortArray {
        val dup = duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val out = ShortArray(dup.remaining() / 2)
        for (i in out.indices) out[i] = dup.short
        return out
    }

    private fun rms(samples: ShortArray, channel: Int, skipFrames: Int, channels: Int = 2): Float {
        var sum = 0.0
        var count = 0
        var frame = 0
        var index = channel
        while (index < samples.size) {
            if (frame >= skipFrames) {
                val v = samples[index] / 32768.0
                sum += v * v
                count++
            }
            frame++
            index += channels
        }
        return if (count == 0) 0f else sqrt(sum / count).toFloat()
    }

    private fun rms(bytes: ByteBuffer, channel: Int, skipFrames: Int): Float {
        val shorts = bytes.duplicate().order(ByteOrder.LITTLE_ENDIAN).let { dup ->
            ShortArray(dup.remaining() / 2) { dup.short }
        }
        return rms(shorts, channel, skipFrames, 2)
    }
}
