package com.sonara.music.ui.screens.equalizer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonara.music.R
import com.sonara.music.constants.EnhancerBalanceKey
import com.sonara.music.constants.EnhancerBassKey
import com.sonara.music.constants.EnhancerClarityKey
import com.sonara.music.constants.EnhancerCompressorKey
import com.sonara.music.constants.EnhancerEnabledKey
import com.sonara.music.constants.EnhancerWidthKey
import com.sonara.music.eq.audio.SoundEnhancerManager
import com.sonara.music.eq.data.ENHANCER_MAX_BALANCE
import com.sonara.music.eq.data.ENHANCER_MAX_BASS_DB
import com.sonara.music.eq.data.ENHANCER_MAX_CLARITY_DB
import com.sonara.music.eq.data.ENHANCER_MAX_WIDTH
import com.sonara.music.eq.data.EnhancerConfig
import com.sonara.music.eq.data.EnhancerPreset
import com.sonara.music.ui.component.glass.SonaraSwitch
import com.sonara.music.ui.theme.RegaColor
import com.sonara.music.utils.dataStore
import com.sonara.music.utils.safeDataStoreEdit
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Sonara Sound Enhancer card shown inside the Equalizer screen.
 * Every change is applied immediately to the native DSP and persisted to
 * DataStore in a single atomic snapshot so cold starts restore the same sound.
 */
@Composable
fun EnhancerSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val config by SoundEnhancerManager.config.collectAsStateWithLifecycle()
    val isProcessing by SoundEnhancerManager.isProcessing.collectAsStateWithLifecycle()

    fun apply(updated: EnhancerConfig) {
        val sanitized = updated.sanitized()
        SoundEnhancerManager.applyConfig(sanitized)
        scope.launch {
            context.safeDataStoreEdit { prefs ->
                prefs[EnhancerEnabledKey] = sanitized.enabled
                prefs[EnhancerBassKey] = sanitized.bassDb
                prefs[EnhancerClarityKey] = sanitized.clarityDb
                prefs[EnhancerWidthKey] = sanitized.width
                prefs[EnhancerBalanceKey] = sanitized.balance
                prefs[EnhancerCompressorKey] = sanitized.compressor
            }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(10.dp),
        color = RegaColor.Surface,
        border = BorderStroke(1.dp, RegaColor.BorderSubtle),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.enhancer_title),
                        style = MaterialTheme.typography.bodyLarge,
                        color = RegaColor.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.enhancer_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = RegaColor.TextSecondary,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                SonaraSwitch(
                    checked = config.enabled,
                    onCheckedChange = { checked -> apply(config.copy(enabled = checked)) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = RegaColor.OnAccent,
                        checkedTrackColor = RegaColor.PrimaryAccent,
                        uncheckedThumbColor = RegaColor.TextSecondary,
                        uncheckedTrackColor = RegaColor.SurfaceContainerHighest,
                    ),
                    thumbContent = {
                        Icon(
                            painter = painterResource(
                                id = if (config.enabled) R.drawable.check else R.drawable.close,
                            ),
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize),
                        )
                    },
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EnhancerPreset.entries.forEach { preset ->
                    val selected = preset.matches(config)
                    FilterChip(
                        selected = selected,
                        onClick = { apply(preset.applyTo(config)) },
                        label = { Text(stringResource(preset.labelRes())) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RegaColor.PrimaryAccent,
                            selectedLabelColor = RegaColor.OnAccent,
                            containerColor = RegaColor.SurfaceContainer,
                            labelColor = RegaColor.TextPrimary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = if (selected) Color.Transparent else RegaColor.BorderSubtle,
                        ),
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            EnhancerSliderRow(
                label = stringResource(R.string.enhancer_bass),
                value = config.bassDb,
                valueText = formatDb(config.bassDb),
                valueRange = 0f..ENHANCER_MAX_BASS_DB,
                onChange = { apply(config.copy(bassDb = it)) },
            )
            EnhancerSliderRow(
                label = stringResource(R.string.enhancer_clarity),
                value = config.clarityDb,
                valueText = formatDb(config.clarityDb),
                valueRange = 0f..ENHANCER_MAX_CLARITY_DB,
                onChange = { apply(config.copy(clarityDb = it)) },
            )
            EnhancerSliderRow(
                label = stringResource(R.string.enhancer_width),
                value = config.width,
                valueText = "${(config.width * 100f).roundToInt()}%",
                valueRange = 0f..ENHANCER_MAX_WIDTH,
                onChange = { apply(config.copy(width = it)) },
            )
            EnhancerSliderRow(
                label = stringResource(R.string.enhancer_balance),
                value = config.balance,
                valueText = formatBalance(config.balance),
                valueRange = -ENHANCER_MAX_BALANCE..ENHANCER_MAX_BALANCE,
                onChange = { apply(config.copy(balance = it)) },
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.enhancer_compressor),
                        style = MaterialTheme.typography.bodyMedium,
                        color = RegaColor.TextPrimary,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = stringResource(R.string.enhancer_compressor_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = RegaColor.TextSecondary,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                SonaraSwitch(
                    checked = config.compressor,
                    onCheckedChange = { checked -> apply(config.copy(compressor = checked)) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = RegaColor.OnAccent,
                        checkedTrackColor = RegaColor.PrimaryAccent,
                        uncheckedThumbColor = RegaColor.TextSecondary,
                        uncheckedTrackColor = RegaColor.SurfaceContainerHighest,
                    ),
                    thumbContent = {
                        Icon(
                            painter = painterResource(
                                id = if (config.compressor) R.drawable.check else R.drawable.close,
                            ),
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize),
                        )
                    },
                )
            }

            if (config.enabled && isProcessing) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.enhancer_active),
                    style = MaterialTheme.typography.labelSmall,
                    color = RegaColor.PrimaryAccent,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                )
            } else if (config.enabled && !isProcessing) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.enhancer_idle),
                    style = MaterialTheme.typography.labelSmall,
                    color = RegaColor.TextSecondary,
                    letterSpacing = 0.5.sp,
                )
            }
        }
    }
}

@Composable
private fun EnhancerSliderRow(
    label: String,
    value: Float,
    valueText: String,
    valueRange: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = RegaColor.TextSecondary,
            modifier = Modifier.width(96.dp),
        )
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onChange,
            valueRange = valueRange,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
            colors = SliderDefaults.colors(
                thumbColor = RegaColor.PrimaryAccent,
                activeTrackColor = RegaColor.PrimaryAccent,
                inactiveTrackColor = RegaColor.SurfaceContainerHighest,
            ),
        )
        Box(
            modifier = Modifier
                .width(52.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(RegaColor.SurfaceContainer)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall,
                color = RegaColor.PrimaryAccent,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun EnhancerPreset.labelRes(): Int = when (this) {
    EnhancerPreset.FLAT -> R.string.enhancer_preset_flat
    EnhancerPreset.BASS_BOOST -> R.string.enhancer_preset_bass
    EnhancerPreset.VOCAL_CLARITY -> R.string.enhancer_preset_vocal
    EnhancerPreset.LIVE_STAGE -> R.string.enhancer_preset_live
    EnhancerPreset.NIGHT_MODE -> R.string.enhancer_preset_night
    EnhancerPreset.WIDE_STEREO -> R.string.enhancer_preset_wide
}

private fun formatDb(value: Float): String {
    val rounded = (value * 10f).roundToInt() / 10f
    return if (rounded <= 0.05f) "0 dB" else "+${rounded} dB"
}

private fun formatBalance(value: Float): String {
    val percent = (value * 100f).roundToInt()
    return when {
        abs(percent) <= 2 -> "C"
        percent < 0 -> "L${abs(percent)}"
        else -> "R$percent"
    }
}
