package com.sonara.music.eq.data

import androidx.datastore.preferences.core.Preferences
import com.sonara.music.constants.EnhancerBalanceKey
import com.sonara.music.constants.EnhancerBassKey
import com.sonara.music.constants.EnhancerClarityKey
import com.sonara.music.constants.EnhancerCompressorKey
import com.sonara.music.constants.EnhancerEnabledKey
import com.sonara.music.constants.EnhancerWidthKey
import com.sonara.music.constants.ReverbDampingKey
import com.sonara.music.constants.ReverbDecayKey
import com.sonara.music.constants.ReverbDryLevelKey
import com.sonara.music.constants.ReverbEnabledKey
import com.sonara.music.constants.ReverbPresetKey
import com.sonara.music.constants.ReverbRoomSizeKey
import com.sonara.music.constants.ReverbWetLevelKey
import com.sonara.music.constants.ReverbWidthKey

/**
 * Maps persisted preferences to the DSP configuration consumed by the
 * Sound Enhancer and Reverb engines. Shared by MusicService (cold-start
 * hydration + live updates) and the Equalizer screen.
 */
fun Preferences.toEnhancerConfig(): EnhancerConfig =
    EnhancerConfig(
        enabled = this[EnhancerEnabledKey] ?: false,
        bassDb = this[EnhancerBassKey] ?: 0f,
        clarityDb = this[EnhancerClarityKey] ?: 0f,
        width = this[EnhancerWidthKey] ?: 1f,
        balance = this[EnhancerBalanceKey] ?: 0f,
        compressor = this[EnhancerCompressorKey] ?: false,
    ).sanitized()

fun Preferences.toReverbConfig(): ReverbConfig {
    val preset = ReverbPresetType.fromId(this[ReverbPresetKey] ?: ReverbPresetType.SMALL_ROOM.id)
    val enabled = this[ReverbEnabledKey] ?: false
    return if (preset == ReverbPresetType.CUSTOM) {
        ReverbConfig(
            enabled = enabled,
            presetType = preset,
            roomSize = this[ReverbRoomSizeKey] ?: ReverbConfig.SMALL_ROOM.roomSize,
            damping = this[ReverbDampingKey] ?: ReverbConfig.SMALL_ROOM.damping,
            wetLevel = this[ReverbWetLevelKey] ?: ReverbConfig.SMALL_ROOM.wetLevel,
            dryLevel = this[ReverbDryLevelKey] ?: ReverbConfig.SMALL_ROOM.dryLevel,
            width = this[ReverbWidthKey] ?: ReverbConfig.SMALL_ROOM.width,
            decay = this[ReverbDecayKey] ?: ReverbConfig.SMALL_ROOM.decay,
        )
    } else {
        ReverbConfig.forType(preset).copy(enabled = enabled)
    }
}
