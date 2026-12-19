package com.kbseyam.soundmeter.core.settings

import javax.inject.Inject

/**
 * Persists the acoustic response mode ([ResponseMode.FAST] or [ResponseMode.SLOW]).
 */
class UpdateResponseModeUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
) {
    suspend operator fun invoke(mode: ResponseMode) {
        settingsRepository.setResponseMode(mode)
    }
}

/**
 * Persists the user calibration offset in dB (sanitized to [CalibrationConfig] bounds).
 */
class UpdateCalibrationUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
) {
    suspend operator fun invoke(offsetDb: Float) {
        settingsRepository.setCalibrationOffsetDb(offsetDb)
    }
}

/**
 * Resets the calibration offset back to `0f` dB.
 */
class ResetCalibrationUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
) {
    suspend operator fun invoke() {
        settingsRepository.resetCalibration()
    }
}

/**
 * Persists the visible time-series graph duration.
 */
class UpdateGraphDurationUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
) {
    suspend operator fun invoke(duration: GraphDuration) {
        settingsRepository.setGraphDuration(duration)
    }
}

/**
 * Persists whether dB readouts display decimals (`true`) or integers (`false`).
 */
class UpdateShowDecimalUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
) {
    suspend operator fun invoke(showDecimal: Boolean) {
        settingsRepository.setShowDecimal(showDecimal)
    }
}

/**
 * Persists the selected app theme mode (`SYSTEM`, `DARK`, or `LIGHT`).
 */
class UpdateThemeModeUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
) {
    suspend operator fun invoke(mode: ThemeMode) {
        settingsRepository.setThemeMode(mode)
    }
}

/**
 * Persists whether the screen should remain awake while the meter is active.
 */
class UpdateKeepScreenOnUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
) {
    suspend operator fun invoke(keepScreenOn: Boolean) {
        settingsRepository.setKeepScreenOn(keepScreenOn)
    }
}
