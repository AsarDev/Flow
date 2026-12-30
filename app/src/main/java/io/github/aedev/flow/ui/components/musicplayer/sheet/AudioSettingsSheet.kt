package io.github.aedev.flow.ui.components.musicplayer.sheet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.aedev.flow.R
import io.github.aedev.flow.data.local.DEFAULT_MUSIC_LOUDNESS_NORMALIZATION
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.player.EnhancedMusicPlayerManager
import io.github.aedev.flow.player.audio.MusicVolumeBoost
import io.github.aedev.flow.ui.components.equalizer.EqQuickPanel
import io.github.aedev.flow.ui.components.equalizer.PanelRow
import io.github.aedev.flow.ui.components.layout.navigation.LocalMediaNavigator
import io.github.aedev.flow.ui.components.shared.FlowModalSheetDefaults
import io.github.aedev.flow.ui.components.shared.FlowNavRow
import io.github.aedev.flow.ui.components.shared.FlowRowGroup
import io.github.aedev.flow.ui.components.shared.FlowSectionHeader
import io.github.aedev.flow.ui.components.shared.FlowSheetHeader
import io.github.aedev.flow.ui.components.shared.FlowSwitchRow
import io.github.aedev.flow.ui.components.shared.MediaPlaybackSpeedPicker
import io.github.aedev.flow.ui.components.shared.flowRowGroupShape
import io.github.aedev.flow.ui.components.shared.rememberFlowSheetState
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private const val TEMPO_ROWS = 4
private const val OUTPUT_ROWS = 3
private val BOOST_LEVELS = listOf(100, 150, 200, 250, 300)
private const val PITCH_STEPS = 23
private val SliderRowPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)

private enum class AudioVibePreset(
    val labelRes: Int,
    val speed: Float,
    val pitchSemitones: Float,
) {
    NORMAL(R.string.music_preset_normal, 1.0f, 0f),
    SLOWED(R.string.music_preset_slowed, 0.85f, -2f),
    SUPER_SLOWED(R.string.music_preset_super_slowed, 0.72f, -4f),
    NIGHTCORE(R.string.music_preset_nightcore, 1.25f, 3f),
    FAST_BEAT(R.string.music_preset_fast_beat, 1.10f, 1f),
    ;

    fun matches(
        currentSpeed: Float,
        currentPitch: Float,
    ): Boolean = abs(currentSpeed - speed) < 0.02f && abs(currentPitch - pitchSemitones) < 0.25f
}

/** The music player's audio settings: the equalizer panel, tempo and pitch, loudness normalisation and offload. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AudioSettingsSheet(onDismiss: () -> Unit) {
    val speed by EnhancedMusicPlayerManager.playbackSpeed.collectAsState()
    val pitch by EnhancedMusicPlayerManager.playbackPitch.collectAsState()
    val boostPercent by MusicVolumeBoost.percent.collectAsState()
    val navigator = LocalMediaNavigator.current
    val context = LocalContext.current
    val preferences = remember { PlayerPreferences(context) }
    val normalizationEnabled by preferences.musicLoudnessNormalizationEnabled.collectAsState(initial = DEFAULT_MUSIC_LOUDNESS_NORMALIZATION)
    val offloadEnabled by preferences.musicAudioOffloadEnabled.collectAsState(initial = false)
    val customSpeedsEnabled by preferences.customSpeedsEnabled.collectAsState(initial = false)
    val customSpeedPresetsRaw by preferences.customSpeedPresets.collectAsState(initial = "")
    val scope = rememberCoroutineScope()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberFlowSheetState(),
        modifier = FlowModalSheetDefaults.modifier,
        contentWindowInsets = FlowModalSheetDefaults.contentWindowInsets,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 24.dp),
        ) {
            FlowSheetHeader(title = stringResource(R.string.audio_settings_title), onClose = onDismiss, showDragHandle = false)

            FlowSectionHeader(stringResource(R.string.equalizer))
            EqQuickPanel(
                onEdit = {
                    onDismiss()
                    navigator.openEqualizer()
                },
            )

            FlowSectionHeader(stringResource(R.string.label_tempo_pitch))
            FlowRowGroup {
                PanelRow(shape = flowRowGroupShape(0, TEMPO_ROWS)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(SliderRowPadding)) {
                        Text(
                            text = stringResource(R.string.music_audio_presets_header),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            AudioVibePreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = preset.matches(speed, pitch),
                                    onClick = {
                                        EnhancedMusicPlayerManager.setPlaybackSpeed(preset.speed)
                                        EnhancedMusicPlayerManager.setPlaybackPitch(preset.pitchSemitones)
                                    },
                                    label = { Text(stringResource(preset.labelRes)) },
                                )
                            }
                        }
                    }
                }
                PanelRow(shape = flowRowGroupShape(1, TEMPO_ROWS)) {
                    MediaPlaybackSpeedPicker(
                        currentSpeed = speed,
                        sliderEnabled = true,
                        customSpeedsEnabled = customSpeedsEnabled,
                        customSpeedPresetsRaw = customSpeedPresetsRaw,
                        onSpeedSelected = { EnhancedMusicPlayerManager.setPlaybackSpeed(it, persist = false) },
                        onSliderSelectionFinished = { EnhancedMusicPlayerManager.setPlaybackSpeed(it) },
                    )
                }
                PanelRow(shape = flowRowGroupShape(2, TEMPO_ROWS)) {
                    SliderRow(
                        label = stringResource(R.string.template_pitch, pitch.roundToInt()),
                        value = pitch,
                        onValueChange = { EnhancedMusicPlayerManager.setPlaybackPitch(it, persist = false) },
                        onValueChangeFinished = {
                            EnhancedMusicPlayerManager.setPlaybackPitch(
                                EnhancedMusicPlayerManager.playbackPitch.value,
                            )
                        },
                        range = -12f..12f,
                        steps = PITCH_STEPS,
                    )
                }
                FlowNavRow(
                    title = stringResource(R.string.action_reset),
                    onClick = {
                        EnhancedMusicPlayerManager.setPlaybackSpeed(1f)
                        EnhancedMusicPlayerManager.setPlaybackPitch(0f)
                    },
                    leadingIcon = Icons.Filled.Refresh,
                    showChevron = false,
                    shape = flowRowGroupShape(3, TEMPO_ROWS),
                )
            }

            FlowRowGroup(modifier = Modifier.padding(top = 16.dp)) {
                PanelRow(shape = flowRowGroupShape(0, OUTPUT_ROWS)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(SliderRowPadding)) {
                        Text(
                            text = stringResource(R.string.music_volume_boost_header),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            BOOST_LEVELS.forEach { level ->
                                val label =
                                    if (level == 100) {
                                        stringResource(R.string.music_volume_boost_off)
                                    } else {
                                        stringResource(R.string.music_volume_boost_percent, level)
                                    }
                                FilterChip(
                                    selected = boostPercent == level,
                                    onClick = { MusicVolumeBoost.setPercent(level) },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                }
                FlowSwitchRow(
                    title = stringResource(R.string.music_normalize_volume_title),
                    supportingText = stringResource(R.string.music_normalize_volume_desc),
                    checked = normalizationEnabled,
                    onCheckedChange = { enabled -> scope.launch { preferences.setMusicLoudnessNormalizationEnabled(enabled) } },
                    leadingIcon = Icons.Filled.GraphicEq,
                    shape = flowRowGroupShape(1, OUTPUT_ROWS),
                )
                FlowSwitchRow(
                    title = stringResource(R.string.music_audio_offload_title),
                    supportingText = stringResource(R.string.music_audio_offload_desc),
                    checked = offloadEnabled,
                    onCheckedChange = { enabled -> scope.launch { preferences.setMusicAudioOffloadEnabled(enabled) } },
                    leadingIcon = Icons.Filled.BatterySaver,
                    shape = flowRowGroupShape(2, OUTPUT_ROWS),
                )
            }
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(SliderRowPadding)) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = range,
            steps = steps,
        )
    }
}
