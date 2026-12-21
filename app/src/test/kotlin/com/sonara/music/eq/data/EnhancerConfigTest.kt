package com.sonara.music.eq.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhancerConfigTest {
    @Test
    fun `default config is neutral and not processing`() {
        val config = EnhancerConfig()
        assertTrue(config.isNeutral)
        assertFalse(config.isProcessing)
        assertTrue(EnhancerPreset.FLAT.matches(config))
    }

    @Test
    fun `enabled non-neutral config reports processing`() {
        val config = EnhancerConfig(enabled = true, bassDb = 3f)
        assertFalse(config.isNeutral)
        assertTrue(config.isProcessing)
        assertFalse(config.copy(enabled = false).isProcessing)
    }

    @Test
    fun `sanitized clamps out of range and non-finite values`() {
        val config = EnhancerConfig(
            bassDb = 99f,
            clarityDb = -5f,
            width = 4f,
            balance = -3f,
        ).sanitized()
        assertEquals(ENHANCER_MAX_BASS_DB, config.bassDb, 0.0001f)
        assertEquals(0f, config.clarityDb, 0.0001f)
        assertEquals(ENHANCER_MAX_WIDTH, config.width, 0.0001f)
        assertEquals(-ENHANCER_MAX_BALANCE, config.balance, 0.0001f)

        val nan = EnhancerConfig(bassDb = Float.NaN, clarityDb = Float.POSITIVE_INFINITY, width = Float.NaN, balance = Float.NaN).sanitized()
        assertEquals(0f, nan.bassDb, 0.0001f)
        assertEquals(0f, nan.clarityDb, 0.0001f)
        assertEquals(1f, nan.width, 0.0001f)
        assertEquals(0f, nan.balance, 0.0001f)
        assertTrue(nan.isNeutral)
    }

    @Test
    fun `presets apply to config and match back`() {
        for (preset in EnhancerPreset.entries) {
            val applied = preset.applyTo(EnhancerConfig(enabled = true, bassDb = 1f, clarityDb = 2f, width = 0.8f, balance = 0.5f, compressor = false))
            assertTrue("$preset should match", preset.matches(applied))
            assertTrue(applied.enabled)
            assertEquals(0f, applied.balance, 0.0001f)
        }
    }

    @Test
    fun `changing a slider breaks the preset match`() {
        val live = EnhancerPreset.LIVE_STAGE.applyTo(EnhancerConfig(enabled = true))
        assertTrue(EnhancerPreset.LIVE_STAGE.matches(live))
        assertFalse(EnhancerPreset.LIVE_STAGE.matches(live.copy(bassDb = live.bassDb + 1f)))
        assertFalse(EnhancerPreset.LIVE_STAGE.matches(live.copy(balance = 0.3f)))
        assertFalse(EnhancerPreset.LIVE_STAGE.matches(live.copy(compressor = false)))
    }
}
