package com.sonara.music.eq.audio

import androidx.media3.common.util.UnstableApi
import com.sonara.music.eq.data.EnhancerConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Collections

/**
 * Keeps every active SoundEnhancerAudioProcessor (one per ExoPlayer instance)
 * in sync with the persisted enhancer configuration.
 */
@UnstableApi
object SoundEnhancerManager {
    private val lock = Any()
    private val activeProcessors = Collections.synchronizedList(mutableListOf<SoundEnhancerAudioProcessor>())

    private val _config = MutableStateFlow(EnhancerConfig())
    val config: StateFlow<EnhancerConfig> = _config.asStateFlow()

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    fun addAudioProcessor(processor: SoundEnhancerAudioProcessor) {
        synchronized(lock) {
            if (!activeProcessors.contains(processor)) {
                activeProcessors.add(processor)
                processor.updateConfig(_config.value)
                _isProcessing.value = _config.value.isProcessing && activeProcessors.isNotEmpty()
            }
        }
    }

    fun removeAudioProcessor(processor: SoundEnhancerAudioProcessor) {
        synchronized(lock) {
            activeProcessors.remove(processor)
            _isProcessing.value = _config.value.isProcessing && activeProcessors.isNotEmpty()
        }
    }

    fun applyConfig(newConfig: EnhancerConfig) {
        val sanitized = newConfig.sanitized()
        synchronized(lock) {
            if (_config.value == sanitized) return
            _config.value = sanitized
            activeProcessors.forEach { it.updateConfig(sanitized) }
            _isProcessing.value = sanitized.isProcessing && activeProcessors.isNotEmpty()
        }
    }

    fun release() {
        synchronized(lock) {
            activeProcessors.clear()
            _isProcessing.value = false
        }
    }
}
