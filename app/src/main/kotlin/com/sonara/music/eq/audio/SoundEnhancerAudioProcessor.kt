package com.sonara.music.eq.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.sonara.music.eq.data.ENHANCER_ACTIVE_EPSILON
import com.sonara.music.eq.data.EnhancerConfig
import com.sonara.music.utils.SonaraNativeCore
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Sonara Sound Enhancer: bass shelf, clarity shelf, M/S stereo width, balance and
 * a feed-forward compressor. Processing runs natively in Rust when available and
 * falls back to an equivalent Kotlin implementation otherwise.
 */
@UnstableApi
class SoundEnhancerAudioProcessor : BaseAudioProcessor() {
    @Volatile
    private var currentConfig: EnhancerConfig = EnhancerConfig()

    private var sampleRate = 0
    private var channelCount = 0
    private var nativeHandle = 0L
    private var useNative = false

    private var configuredBassDb = 0f
    private var configuredClarityDb = 0f
    private var bassActive = false
    private var clarityActive = false
    private var bassL: BiquadState? = null
    private var bassR: BiquadState? = null
    private var clarityL: BiquadState? = null
    private var clarityR: BiquadState? = null
    private var compressor: FallbackCompressor? = null

    fun updateConfig(config: EnhancerConfig) {
        val sanitized = config.sanitized()
        currentConfig = sanitized
        if (sampleRate > 0) {
            applyConfigToDsp(sanitized)
        }
    }

    fun getConfig(): EnhancerConfig = currentConfig

    fun isProcessorEnabled(): Boolean = currentConfig.isProcessing

    private fun applyConfigToDsp(config: EnhancerConfig) {
        val sr = sampleRate
        if (sr <= 0) return

        val bassChanged = abs(config.bassDb - configuredBassDb) > 1.0e-4f
        bassActive = config.bassDb > ENHANCER_ACTIVE_EPSILON
        if (bassActive) {
            if (bassChanged || bassL == null) {
                val coeffs = BiquadCoeffs.lowShelf(sr, BASS_FREQ_HZ, config.bassDb, SHELF_SLOPE)
                bassL = BiquadState(coeffs)
                bassR = BiquadState(coeffs)
                configuredBassDb = config.bassDb
            }
        } else {
            bassL = null
            bassR = null
            configuredBassDb = 0f
        }

        val clarityChanged = abs(config.clarityDb - configuredClarityDb) > 1.0e-4f
        clarityActive = config.clarityDb > ENHANCER_ACTIVE_EPSILON
        if (clarityActive) {
            if (clarityChanged || clarityL == null) {
                val coeffs = BiquadCoeffs.highShelf(sr, CLARITY_FREQ_HZ, config.clarityDb, SHELF_SLOPE)
                clarityL = BiquadState(coeffs)
                clarityR = BiquadState(coeffs)
                configuredClarityDb = config.clarityDb
            }
        } else {
            clarityL = null
            clarityR = null
            configuredClarityDb = 0f
        }

        val comp = compressor ?: FallbackCompressor(sr).also { compressor = it }
        comp.enabled = config.compressor

        val handle = nativeHandle
        if (useNative && handle != 0L) {
            SonaraNativeCore.setEnhancerParams(
                handle,
                config.bassDb,
                config.clarityDb,
                config.width,
                config.balance,
                config.compressor,
            )
        }
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT ||
            (inputAudioFormat.channelCount != 1 && inputAudioFormat.channelCount != 2)
        ) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }

        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        configuredBassDb = 0f
        configuredClarityDb = 0f
        bassL = null
        bassR = null
        clarityL = null
        clarityR = null
        compressor = null

        if (SonaraNativeCore.isAvailable) {
            val oldHandle = nativeHandle
            if (oldHandle != 0L) {
                nativeHandle = 0L
                SonaraNativeCore.destroyEnhancer(oldHandle)
            }
            val handle = SonaraNativeCore.createEnhancer(sampleRate)
            if (handle != 0L) {
                nativeHandle = handle
                useNative = true
            }
        }

        applyConfigToDsp(currentConfig)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val remaining = inputBuffer.remaining()
        val output = replaceOutputBuffer(remaining)
        val config = currentConfig
        val frameBytes = channelCount * 2

        if (!config.isProcessing || channelCount == 0 || remaining < frameBytes || remaining % frameBytes != 0) {
            output.put(inputBuffer)
            output.flip()
            return
        }

        val frameCount = remaining / frameBytes
        var processed = false
        val handle = nativeHandle
        if (useNative && handle != 0L) {
            val inPos = inputBuffer.position()
            val outPos = output.position()
            processed = SonaraNativeCore.processEnhancerDirect(
                handle = handle,
                input = inputBuffer,
                inputPos = inPos,
                output = output,
                outputPos = outPos,
                frameCount = frameCount,
                channels = channelCount,
            )
            if (processed) {
                inputBuffer.position(inPos + remaining)
                output.position(outPos + remaining)
            }
        }

        if (!processed) {
            processFallback(inputBuffer, output, frameCount, config)
        }
        output.flip()
    }

    private fun processFallback(
        input: ByteBuffer,
        output: ByteBuffer,
        frameCount: Int,
        config: EnhancerConfig,
    ) {
        input.order(ByteOrder.LITTLE_ENDIAN)
        output.order(ByteOrder.LITTLE_ENDIAN)

        val bassLeft = bassL
        val bassRight = bassR
        val clarityLeft = clarityL
        val clarityRight = clarityR
        val comp = compressor
        val useBass = bassActive && bassLeft != null && bassRight != null
        val useClarity = clarityActive && clarityLeft != null && clarityRight != null
        val useCompressor = comp != null && comp.enabled
        val width = config.width.coerceIn(0f, 1.5f)
        val useWidth = abs(width - 1f) > 1.0e-4f
        val balance = config.balance.coerceIn(-1f, 1f)

        if (channelCount == 1) {
            repeat(frameCount) {
                var x = input.short.toFloat() / 32768.0f
                if (!x.isFinite()) x = 0f
                if (useBass) x = bassLeft.process(x)
                if (useClarity) x = clarityLeft.process(x)
                if (useCompressor) x = comp.processMono(x)
                if (balance > 0f) x *= 1f - balance else if (balance < 0f) x *= 1f + balance
                output.putShort(toPcm16(x))
            }
            return
        }

        repeat(frameCount) {
            var l = input.short.toFloat() / 32768.0f
            var r = input.short.toFloat() / 32768.0f
            if (!l.isFinite()) l = 0f
            if (!r.isFinite()) r = 0f
            if (useBass) {
                l = bassLeft.process(l)
                r = bassRight.process(r)
            }
            if (useClarity) {
                l = clarityLeft.process(l)
                r = clarityRight.process(r)
            }
            if (useWidth) {
                val mid = 0.5f * (l + r)
                val side = 0.5f * (l - r) * width
                l = mid + side
                r = mid - side
            }
            if (balance > 0f) {
                r *= 1f - balance
            } else if (balance < 0f) {
                l *= 1f + balance
            }
            if (useCompressor) {
                val gain = comp.processStereoGain(l, r)
                l *= gain
                r *= gain
            }
            output.putShort(toPcm16(l))
            output.putShort(toPcm16(r))
        }
    }

    private fun toPcm16(value: Float): Short {
        val safe = if (value.isFinite()) value else 0f
        return (safe * 32768.0f).coerceIn(-32768.0f, 32767.0f).toInt().toShort()
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        resetDspState()
    }

    @Deprecated("Deprecated in BaseAudioProcessor")
    override fun onFlush() {
        resetDspState()
    }

    private fun resetDspState() {
        SonaraNativeCore.resetEnhancer(nativeHandle)
        bassL?.reset()
        bassR?.reset()
        clarityL?.reset()
        clarityR?.reset()
        compressor?.reset()
    }

    override fun onReset() {
        sampleRate = 0
        channelCount = 0
        val oldHandle = nativeHandle
        if (oldHandle != 0L) {
            nativeHandle = 0L
            SonaraNativeCore.destroyEnhancer(oldHandle)
        }
        useNative = false
        configuredBassDb = 0f
        configuredClarityDb = 0f
        bassActive = false
        clarityActive = false
        bassL = null
        bassR = null
        clarityL = null
        clarityR = null
        compressor = null
    }

    private data class BiquadCoeffs(
        val b0: Float,
        val b1: Float,
        val b2: Float,
        val a1: Float,
        val a2: Float,
    ) {
        companion object {
            val IDENTITY = BiquadCoeffs(1f, 0f, 0f, 0f, 0f)

            fun lowShelf(sampleRate: Int, freqHz: Float, gainDb: Float, slope: Float): BiquadCoeffs {
                val sr = sampleRate.toFloat()
                val a = 10f.pow(gainDb / 40f)
                val w0 = 2f * PI.toFloat() * (freqHz.coerceIn(20f, sr * 0.45f) / sr)
                val cosW0 = cos(w0)
                val sinW0 = sin(w0)
                val alphaArg = ((a + 1f / a) * (1f / slope - 1f) + 2f).coerceAtLeast(0f)
                val alpha = sinW0 * 0.5f * sqrt(alphaArg)
                val twoSqrtAAlpha = 2f * sqrt(a) * alpha
                val a0 = (a + 1f) + (a - 1f) * cosW0 + twoSqrtAAlpha
                if (abs(a0) < 1.0e-9f) return IDENTITY
                return BiquadCoeffs(
                    b0 = a * ((a + 1f) - (a - 1f) * cosW0 + twoSqrtAAlpha) / a0,
                    b1 = 2f * a * ((a - 1f) - (a + 1f) * cosW0) / a0,
                    b2 = a * ((a + 1f) - (a - 1f) * cosW0 - twoSqrtAAlpha) / a0,
                    a1 = -2f * ((a - 1f) + (a + 1f) * cosW0) / a0,
                    a2 = ((a + 1f) + (a - 1f) * cosW0 - twoSqrtAAlpha) / a0,
                )
            }

            fun highShelf(sampleRate: Int, freqHz: Float, gainDb: Float, slope: Float): BiquadCoeffs {
                val sr = sampleRate.toFloat()
                val a = 10f.pow(gainDb / 40f)
                val w0 = 2f * PI.toFloat() * (freqHz.coerceIn(20f, sr * 0.45f) / sr)
                val cosW0 = cos(w0)
                val sinW0 = sin(w0)
                val alphaArg = ((a + 1f / a) * (1f / slope - 1f) + 2f).coerceAtLeast(0f)
                val alpha = sinW0 * 0.5f * sqrt(alphaArg)
                val twoSqrtAAlpha = 2f * sqrt(a) * alpha
                val a0 = (a + 1f) - (a - 1f) * cosW0 + twoSqrtAAlpha
                if (abs(a0) < 1.0e-9f) return IDENTITY
                return BiquadCoeffs(
                    b0 = a * ((a + 1f) + (a - 1f) * cosW0 + twoSqrtAAlpha) / a0,
                    b1 = -2f * a * ((a - 1f) + (a + 1f) * cosW0) / a0,
                    b2 = a * ((a + 1f) + (a - 1f) * cosW0 - twoSqrtAAlpha) / a0,
                    a1 = 2f * ((a - 1f) - (a + 1f) * cosW0) / a0,
                    a2 = ((a + 1f) + (a - 1f) * cosW0 - twoSqrtAAlpha) / a0,
                )
            }
        }
    }

    private class BiquadState(coeffs: BiquadCoeffs) {
        private val b0 = coeffs.b0
        private val b1 = coeffs.b1
        private val b2 = coeffs.b2
        private val a1 = coeffs.a1
        private val a2 = coeffs.a2
        private var z1 = 0f
        private var z2 = 0f

        fun process(x: Float): Float {
            val y = b0 * x + z1
            val nextZ1 = b1 * x - a1 * y + z2
            val nextZ2 = b2 * x - a2 * y
            z1 = if (nextZ1.isFinite()) nextZ1 else 0f
            z2 = if (nextZ2.isFinite()) nextZ2 else 0f
            return if (y.isFinite()) y else 0f
        }

        fun reset() {
            z1 = 0f
            z2 = 0f
        }
    }

    private class FallbackCompressor(sampleRate: Int) {
        var enabled: Boolean = false

        private val thresholdLin = 10f.pow(THRESHOLD_DB / 20f)
        private val slope = 1f - 1f / RATIO
        private val attackCoeff = coefficient(ATTACK_MS, sampleRate)
        private val releaseCoeff = coefficient(RELEASE_MS, sampleRate)
        private var detector = 0f

        fun reset() {
            detector = 0f
        }

        fun processMono(x: Float): Float {
            val level = abs(x)
            updateDetector(level)
            val y = x * gain()
            return if (y.isFinite()) y else 0f
        }

        fun processStereoGain(l: Float, r: Float): Float {
            updateDetector(maxOf(abs(l), abs(r)))
            return gain()
        }

        private fun updateDetector(level: Float) {
            val coeff = if (level > detector) attackCoeff else releaseCoeff
            val next = detector + (level - detector) * coeff
            detector = if (next.isFinite()) next.coerceAtLeast(0f) else 0f
        }

        private fun gain(): Float =
            if (detector > thresholdLin) {
                (thresholdLin / detector).pow(slope)
            } else {
                1f
            }

        private fun coefficient(ms: Float, sampleRate: Int): Float {
            val samples = (ms * 0.001f * sampleRate).coerceAtLeast(1f)
            return 1f - exp(-1f / samples)
        }
    }

    private companion object {
        const val BASS_FREQ_HZ = 110f
        const val CLARITY_FREQ_HZ = 5200f
        const val SHELF_SLOPE = 0.9f
        const val THRESHOLD_DB = -14f
        const val RATIO = 3f
        const val ATTACK_MS = 12f
        const val RELEASE_MS = 140f
    }
}
