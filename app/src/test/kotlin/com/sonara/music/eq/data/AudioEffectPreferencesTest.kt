package com.sonara.music.eq.data

import androidx.datastore.preferences.core.mutablePreferencesOf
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioEffectPreferencesTest {
    @Test
    fun `empty preferences map to disabled neutral enhancer`() {
        val config = mutablePreferencesOf().toEnhancerConfig()
        assertFalse(config.enabled)
        assertTrue(config.isNeutral)
    }

    @Test
    fun `enhancer preferences map and sanitize`() {
        val prefs = mutablePreferencesOf(
            EnhancerEnabledKey to true,
            EnhancerBassKey to 20f,
            EnhancerClarityKey to 3.5f,
            EnhancerWidthKey to 1.2f,
            EnhancerBalanceKey to -0.4f,
            EnhancerCompressorKey to true,
        )
        val config = prefs.toEnhancerConfig()
        assertTrue(config.enabled)
        assertEquals(ENHANCER_MAX_BASS_DB, config.bassDb, 0.0001f)
        assertEquals(3.5f, config.clarityDb, 0.0001f)
        assertEquals(1.2f, config.width, 0.0001f)
        assertEquals(-0.4f, config.balance, 0.0001f)
        assertTrue(config.compressor)
    }

    @Test
    fun `empty preferences map to disabled default reverb`() {
        val config = mutablePreferencesOf().toReverbConfig()
        assertFalse(config.enabled)
        assertEquals(ReverbPresetType.SMALL_ROOM, config.presetType)
        assertEquals(ReverbConfig.SMALL_ROOM.roomSize, config.roomSize, 0.0001f)
    }

    @Test
    fun `named reverb preset ignores stale custom slider values`() {
        val prefs = mutablePreferencesOf(
            ReverbEnabledKey to true,
            ReverbPresetKey to ReverbPresetType.LARGE_HALL.id,
            ReverbRoomSizeKey to 0.99f,
            ReverbDampingKey to 0.01f,
            ReverbWetLevelKey to 0.9f,
            ReverbDryLevelKey to 0.1f,
            ReverbWidthKey to 0.2f,
            ReverbDecayKey to 0.95f,
        )
        val config = prefs.toReverbConfig()
        assertTrue(config.enabled)
        assertEquals(ReverbPresetType.LARGE_HALL, config.presetType)
        assertEquals(ReverbConfig.LARGE_HALL.roomSize, config.roomSize, 0.0001f)
        assertEquals(ReverbConfig.LARGE_HALL.wetLevel, config.wetLevel, 0.0001f)
        assertEquals(ReverbConfig.LARGE_HALL.decay, config.decay, 0.0001f)
    }

    @Test
    fun `custom reverb preset restores every slider value`() {
        val prefs = mutablePreferencesOf(
            ReverbEnabledKey to true,
            ReverbPresetKey to ReverbPresetType.CUSTOM.id,
            ReverbRoomSizeKey to 0.61f,
            ReverbDampingKey to 0.22f,
            ReverbWetLevelKey to 0.44f,
            ReverbDryLevelKey to 0.77f,
            ReverbWidthKey to 0.88f,
            ReverbDecayKey to 0.66f,
        )
        val config = prefs.toReverbConfig()
        assertEquals(ReverbPresetType.CUSTOM, config.presetType)
        assertTrue(config.enabled)
        assertEquals(0.61f, config.roomSize, 0.0001f)
        assertEquals(0.22f, config.damping, 0.0001f)
        assertEquals(0.44f, config.wetLevel, 0.0001f)
        assertEquals(0.77f, config.dryLevel, 0.0001f)
        assertEquals(0.88f, config.width, 0.0001f)
        assertEquals(0.66f, config.decay, 0.0001f)
    }

    @Test
    fun `custom reverb preset without slider values falls back to small room defaults`() {
        val prefs = mutablePreferencesOf(
            ReverbPresetKey to ReverbPresetType.CUSTOM.id,
        )
        val config = prefs.toReverbConfig()
        assertFalse(config.enabled)
        assertEquals(ReverbConfig.SMALL_ROOM.roomSize, config.roomSize, 0.0001f)
        assertEquals(ReverbConfig.SMALL_ROOM.decay, config.decay, 0.0001f)
    }
}
