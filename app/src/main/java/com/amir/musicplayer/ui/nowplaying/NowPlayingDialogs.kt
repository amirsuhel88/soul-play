package com.amir.musicplayer.ui.nowplaying

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.amir.musicplayer.R
import com.amir.musicplayer.playback.SleepTimerState
import com.amir.musicplayer.playback.SleepTimerTarget
import com.amir.musicplayer.playback.TransitionFadeEngine
import com.amir.musicplayer.ui.library.formatDurationMs
import com.amir.musicplayer.ui.theme.SoulPlayTheme
import kotlin.math.roundToInt

private val SLEEP_PRESET_MINUTES = listOf(15, 30, 45, 60)
private val SPEED_PRESETS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
private const val MAX_CUSTOM_MINUTES = 180
private const val MAX_CUSTOM_MINUTES_DIGITS = 3
private const val MILLIS_PER_MINUTE = 60_000L
private const val SPEED_STEP_DIVISOR = 20f
private const val SPEED_SLIDER_STEPS = 29
private const val DIALOG_SPACING_DP = 12
private const val CHIP_SPACING_DP = 8

/**
 * Dialog allowing users to schedule a sleep timer countdown, custom duration, or end-of-track pause.
 */
@Composable
fun SleepTimerDialog(
    sleepTimerState: SleepTimerState,
    onSelectTarget: (SleepTimerTarget) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(text = stringResource(R.string.sleep_timer_title)) },
        text = {
            SleepTimerDialogBody(
                sleepTimerState = sleepTimerState,
                onSelectTarget = { target ->
                    onSelectTarget(target)
                    onDismiss()
                },
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.settings_dialog_close))
            }
        },
        dismissButton =
            if (sleepTimerState != SleepTimerState.Off) {
                {
                    TextButton(
                        onClick = {
                            onSelectTarget(SleepTimerTarget.Off)
                            onDismiss()
                        },
                    ) {
                        Text(text = stringResource(R.string.sleep_timer_cancel))
                    }
                }
            } else {
                null
            },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SleepTimerDialogBody(
    sleepTimerState: SleepTimerState,
    onSelectTarget: (SleepTimerTarget) -> Unit,
) {
    var customMinutesInput by remember { mutableStateOf("") }
    val parsedCustomMinutes =
        customMinutesInput.trim().toIntOrNull()?.takeIf { it in 1..MAX_CUSTOM_MINUTES }

    Column(verticalArrangement = Arrangement.spacedBy(DIALOG_SPACING_DP.dp)) {
        SleepTimerActiveStatusBanner(sleepTimerState = sleepTimerState)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(CHIP_SPACING_DP.dp),
            verticalArrangement = Arrangement.spacedBy(CHIP_SPACING_DP.dp),
        ) {
            SLEEP_PRESET_MINUTES.forEach { minutes ->
                OutlinedButton(
                    onClick = { onSelectTarget(SleepTimerTarget.Countdown(minutes * MILLIS_PER_MINUTE)) },
                ) {
                    Text(text = stringResource(R.string.sleep_timer_preset_minutes, minutes))
                }
            }
            OutlinedButton(onClick = { onSelectTarget(SleepTimerTarget.EndOfTrack) }) {
                Text(text = stringResource(R.string.sleep_timer_end_of_track))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CHIP_SPACING_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = customMinutesInput,
                onValueChange = { input ->
                    customMinutesInput = input.filter { it.isDigit() }.take(MAX_CUSTOM_MINUTES_DIGITS)
                },
                label = { Text(text = stringResource(R.string.sleep_timer_custom_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            Button(
                enabled = parsedCustomMinutes != null,
                onClick = {
                    parsedCustomMinutes?.let { minutes ->
                        onSelectTarget(SleepTimerTarget.Countdown(minutes * MILLIS_PER_MINUTE))
                    }
                },
            ) {
                Text(text = stringResource(R.string.sleep_timer_start_custom))
            }
        }
    }
}

@Composable
private fun SleepTimerActiveStatusBanner(sleepTimerState: SleepTimerState) {
    val label =
        when (sleepTimerState) {
            SleepTimerState.Off -> null
            SleepTimerState.EndOfTrack -> stringResource(R.string.sleep_timer_active_end_of_track)
            is SleepTimerState.Countdown ->
                stringResource(
                    R.string.sleep_timer_active_countdown,
                    formatDurationMs(sleepTimerState.remainingMs),
                )
        }
    if (label != null) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * Dialog providing playback speed presets and fine sliders for speed and pitch (`0.5x..2.0x`).
 */
@Composable
fun PlaybackSpeedDialog(
    currentSpeed: Float,
    currentPitch: Float,
    onApplyParameters: (speed: Float, pitch: Float) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var speed by remember(currentSpeed) { mutableFloatStateOf(currentSpeed) }
    var pitch by remember(currentPitch) { mutableFloatStateOf(currentPitch) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(text = stringResource(R.string.playback_speed_title)) },
        text = {
            PlaybackSpeedDialogBody(
                speed = speed,
                pitch = pitch,
                onSpeedChanged = { nextSpeed ->
                    speed = nextSpeed
                    onApplyParameters(speed, pitch)
                },
                onSliderSpeedChanged = { speed = it },
                onSliderPitchChanged = { pitch = it },
                onSliderFinished = { onApplyParameters(speed, pitch) },
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.settings_dialog_close))
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    speed = TransitionFadeEngine.DEFAULT_PLAYBACK_SPEED
                    pitch = TransitionFadeEngine.DEFAULT_PLAYBACK_PITCH
                    onApplyParameters(speed, pitch)
                },
            ) {
                Text(text = stringResource(R.string.playback_speed_reset))
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaybackSpeedDialogBody(
    speed: Float,
    pitch: Float,
    onSpeedChanged: (Float) -> Unit,
    onSliderSpeedChanged: (Float) -> Unit,
    onSliderPitchChanged: (Float) -> Unit,
    onSliderFinished: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DIALOG_SPACING_DP.dp)) {
        Text(
            text = stringResource(R.string.playback_speed_value, speed),
            style = MaterialTheme.typography.titleSmall,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(CHIP_SPACING_DP.dp),
            verticalArrangement = Arrangement.spacedBy(CHIP_SPACING_DP.dp),
        ) {
            SPEED_PRESETS.forEach { preset ->
                val isSelected =
                    (speed * SPEED_STEP_DIVISOR).roundToInt() == (preset * SPEED_STEP_DIVISOR).roundToInt()
                FilterChip(
                    selected = isSelected,
                    onClick = { onSpeedChanged(preset) },
                    label = { Text(text = "${preset}x") },
                )
            }
        }
        Slider(
            value = speed,
            onValueChange = { raw ->
                onSliderSpeedChanged((raw * SPEED_STEP_DIVISOR).roundToInt() / SPEED_STEP_DIVISOR)
            },
            onValueChangeFinished = onSliderFinished,
            valueRange = TransitionFadeEngine.MIN_PLAYBACK_SPEED..TransitionFadeEngine.MAX_PLAYBACK_SPEED,
            steps = SPEED_SLIDER_STEPS,
        )
        Text(
            text = stringResource(R.string.playback_pitch_value, pitch),
            style = MaterialTheme.typography.titleSmall,
        )
        Slider(
            value = pitch,
            onValueChange = { raw ->
                onSliderPitchChanged((raw * SPEED_STEP_DIVISOR).roundToInt() / SPEED_STEP_DIVISOR)
            },
            onValueChangeFinished = onSliderFinished,
            valueRange = TransitionFadeEngine.MIN_PLAYBACK_PITCH..TransitionFadeEngine.MAX_PLAYBACK_PITCH,
            steps = SPEED_SLIDER_STEPS,
        )
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large Font", fontScale = 2.0f)
@Composable
private fun SleepTimerDialogPreview() {
    SoulPlayTheme {
        SleepTimerDialog(
            sleepTimerState = SleepTimerState.Countdown(600_000L, 900_000L, 600_000L),
            onSelectTarget = {},
            onDismiss = {},
            modifier = Modifier.padding(8.dp),
        )
    }
}

@Preview(name = "Speed Light")
@Composable
private fun PlaybackSpeedDialogPreview() {
    SoulPlayTheme {
        PlaybackSpeedDialog(
            currentSpeed = 1.25f,
            currentPitch = 1.0f,
            onApplyParameters = { _, _ -> },
            onDismiss = {},
            modifier = Modifier.padding(8.dp),
        )
    }
}
