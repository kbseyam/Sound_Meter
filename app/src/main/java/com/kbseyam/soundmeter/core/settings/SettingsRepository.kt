package com.kbseyam.soundmeter.core.settings

import kotlinx.coroutines.flow.Flow

/**
 * Boundary contract for persisting and observing user preferences.
 */
interface SettingsRepository {
    val settings: Flow<AppSettings>

    suspend fun setResponseMode(mode: ResponseMode)

    suspend fun setCalibrationOffsetDb(offsetDb: Float)

    suspend fun resetCalibration()

    suspend fun setGraphDuration(duration: GraphDuration)

    suspend fun setShowDecimal(showDecimal: Boolean)

    suspend fun setThemeMode(mode: ThemeMode)

    suspend fun setKeepScreenOn(keepScreenOn: Boolean)
}
