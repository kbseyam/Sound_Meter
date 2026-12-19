package com.kbseyam.soundmeter.feature.settings.ui

import com.kbseyam.soundmeter.core.settings.AppSettings
import com.kbseyam.soundmeter.core.settings.CalibrationConfig
import com.kbseyam.soundmeter.core.settings.GraphDuration

/**
 * Immutable UI state for the Settings screen.
 *
 * Exposes persisted [settings], calibration bounds/step metadata, available graph duration
 * options, and [isCalibrationAtZero] (used to disable the reset-calibration button at `0 dB`).
 */
data class SettingsUiState(
    val settings: AppSettings = AppSettings.DEFAULT,
    val minCalibrationOffsetDb: Float = CalibrationConfig.MIN_OFFSET_DB,
    val maxCalibrationOffsetDb: Float = CalibrationConfig.MAX_OFFSET_DB,
    val calibrationStepDb: Float = CalibrationConfig.STEP_DB,
    val graphDurationOptions: List<GraphDuration> = GraphDuration.entries,
) {
    val isCalibrationAtZero: Boolean
        get() = CalibrationConfig.sanitize(settings.calibrationOffsetDb) ==
            CalibrationConfig.DEFAULT_OFFSET_DB
}
