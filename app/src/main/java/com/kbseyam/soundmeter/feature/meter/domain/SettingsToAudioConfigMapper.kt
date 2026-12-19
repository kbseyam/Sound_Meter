package com.kbseyam.soundmeter.feature.meter.domain

import com.kbseyam.soundmeter.core.audio.AudioConstants
import com.kbseyam.soundmeter.core.audio.AudioEngineConfig
import com.kbseyam.soundmeter.core.audio.AudioResponseMode
import com.kbseyam.soundmeter.core.settings.AppSettings
import com.kbseyam.soundmeter.core.settings.CalibrationConfig
import com.kbseyam.soundmeter.core.settings.ResponseMode
import javax.inject.Inject

/**
 * Pure mapper translating persisted [AppSettings] into [AudioEngineConfig].
 *
 * Keeps `core/audio` completely decoupled from `core/settings`, `SettingsRepository`,
 * and `DataStore`.
 */
class SettingsToAudioConfigMapper @Inject constructor() {

    fun map(settings: AppSettings): AudioEngineConfig = AudioEngineConfig(
        responseMode = when (settings.responseMode) {
            ResponseMode.FAST -> AudioResponseMode.FAST
            ResponseMode.SLOW -> AudioResponseMode.SLOW
        },
        calibrationOffsetDb = CalibrationConfig.sanitize(settings.calibrationOffsetDb),
        graphDurationSeconds = settings.graphDuration.seconds.coerceIn(
            1,
            AudioConstants.MAX_GRAPH_DURATION_SECONDS,
        ),
    )
}
