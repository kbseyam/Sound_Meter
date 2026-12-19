package com.kbseyam.soundmeter.feature.meter.ui

import com.kbseyam.soundmeter.core.audio.AudioSessionStatus
import com.kbseyam.soundmeter.core.audio.AutoPauseReason
import com.kbseyam.soundmeter.core.settings.GraphDuration
import com.kbseyam.soundmeter.core.settings.ResponseMode
import com.kbseyam.soundmeter.feature.meter.domain.MicPermissionState

/**
 * Slow-path immutable UI state for the Meter screen (~1 Hz timer + state transitions).
 *
 * Holds raw numeric values only (`Float.NaN` when no reading has been recorded yet);
 * display formatting (`64 dB` vs `64.2 dB`, `00:00`, `tnum`, BiDi isolation) lives strictly
 * in `feature/meter/ui` composables.
 *
 * High-frequency live gauge, Peak Hold, and graph points travel on the separate
 * fast-path `MeterSnapshot` `StateFlow` so the screen does not recompose every tick.
 */
data class MeterUiState(
    val status: AudioSessionStatus = AudioSessionStatus.Idle,
    val permissionState: MicPermissionState = MicPermissionState.DENIED,
    val minDb: Float = Float.NaN,
    val avgDb: Float = Float.NaN,
    val maxDb: Float = Float.NaN,
    val elapsedActiveMs: Long = 0L,
    val isManuallyPaused: Boolean = false,
    val activeAutoPauseReasons: Set<AutoPauseReason> = emptySet(),
    val hasData: Boolean = false,
    val responseMode: ResponseMode = ResponseMode.DEFAULT,
    val calibrationOffsetDb: Float = 0f,
    val graphDuration: GraphDuration = GraphDuration.DEFAULT,
    val showDecimal: Boolean = false,
    val keepScreenOn: Boolean = false,
) {
    val isPaused: Boolean
        get() = isManuallyPaused || activeAutoPauseReasons.isNotEmpty()
}
