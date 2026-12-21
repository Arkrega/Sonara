package com.sonara.music.eq.data

import kotlin.math.abs

const val ENHANCER_MAX_BASS_DB = 12f
const val ENHANCER_MAX_CLARITY_DB = 12f
const val ENHANCER_MAX_WIDTH = 1.5f
const val ENHANCER_MAX_BALANCE = 1f
const val ENHANCER_ACTIVE_EPSILON = 0.01f

/**
 * Sound Enhancer parameters processed natively in Rust (with a Kotlin fallback).
 */
data class EnhancerConfig(
    val enabled: Boolean = false,
    val bassDb: Float = 0f,
    val clarityDb: Float = 0f,
    val width: Float = 1f,
    val balance: Float = 0f,
    val compressor: Boolean = false,
) {
    val isNeutral: Boolean
        get() = bassDb <= ENHANCER_ACTIVE_EPSILON &&
            clarityDb <= ENHANCER_ACTIVE_EPSILON &&
            abs(width - 1f) <= ENHANCER_ACTIVE_EPSILON &&
            abs(balance) <= ENHANCER_ACTIVE_EPSILON &&
            !compressor

    val isProcessing: Boolean
        get() = enabled && !isNeutral

    fun sanitized(): EnhancerConfig =
        copy(
            bassDb = bassDb.finiteOr(0f).coerceIn(0f, ENHANCER_MAX_BASS_DB),
            clarityDb = clarityDb.finiteOr(0f).coerceIn(0f, ENHANCER_MAX_CLARITY_DB),
            width = width.finiteOr(1f).coerceIn(0f, ENHANCER_MAX_WIDTH),
            balance = balance.finiteOr(0f).coerceIn(-ENHANCER_MAX_BALANCE, ENHANCER_MAX_BALANCE),
        )

    private fun Float.finiteOr(fallback: Float): Float = if (isFinite()) this else fallback
}

/**
 * One-tap Sound Enhancer presets. Balance is always centered when a preset is applied.
 */
enum class EnhancerPreset(
    val bassDb: Float,
    val clarityDb: Float,
    val width: Float,
    val compressor: Boolean,
) {
    FLAT(0f, 0f, 1f, false),
    BASS_BOOST(6f, 1.5f, 1f, false),
    VOCAL_CLARITY(1f, 4.5f, 1f, false),
    LIVE_STAGE(5f, 3f, 1.35f, true),
    NIGHT_MODE(2f, 2f, 1f, true),
    WIDE_STEREO(0f, 0f, 1.4f, false),
    ;

    fun matches(config: EnhancerConfig): Boolean =
        abs(config.bassDb - bassDb) <= 0.05f &&
            abs(config.clarityDb - clarityDb) <= 0.05f &&
            abs(config.width - width) <= 0.005f &&
            config.compressor == compressor &&
            abs(config.balance) <= 0.02f

    fun applyTo(config: EnhancerConfig): EnhancerConfig =
        config.copy(
            bassDb = bassDb,
            clarityDb = clarityDb,
            width = width,
            balance = 0f,
            compressor = compressor,
        )
}
