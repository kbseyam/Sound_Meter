package com.kbseyam.soundmeter.core.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Preferences DataStore-backed implementation of [SettingsRepository].
 *
 * All reads catch [IOException] and fall back to [emptyPreferences], and persisted values
 * are sanitized on read so corrupt or outdated values never crash or violate invariants.
 */
@Singleton
class DataStoreSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<AppSettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences -> preferences.toAppSettings() }
        .distinctUntilChanged()

    override suspend fun setResponseMode(mode: ResponseMode) {
        dataStore.edit { preferences ->
            preferences[Keys.RESPONSE_MODE] = mode.name
        }
    }

    override suspend fun setCalibrationOffsetDb(offsetDb: Float) {
        val sanitized = CalibrationConfig.sanitize(offsetDb)
        dataStore.edit { preferences ->
            preferences[Keys.CALIBRATION_OFFSET_DB] = sanitized
        }
    }

    override suspend fun resetCalibration() {
        dataStore.edit { preferences ->
            preferences[Keys.CALIBRATION_OFFSET_DB] = CalibrationConfig.DEFAULT_OFFSET_DB
        }
    }

    override suspend fun setGraphDuration(duration: GraphDuration) {
        dataStore.edit { preferences ->
            preferences[Keys.GRAPH_DURATION_SECONDS] = duration.seconds
        }
    }

    override suspend fun setShowDecimal(showDecimal: Boolean) {
        dataStore.edit { preferences ->
            preferences[Keys.SHOW_DECIMAL] = showDecimal
        }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { preferences ->
            preferences[Keys.THEME_MODE] = mode.name
        }
    }

    override suspend fun setKeepScreenOn(keepScreenOn: Boolean) {
        dataStore.edit { preferences ->
            preferences[Keys.KEEP_SCREEN_ON] = keepScreenOn
        }
    }

    private fun Preferences.toAppSettings(): AppSettings = AppSettings(
        responseMode = ResponseMode.fromStorageValue(this[Keys.RESPONSE_MODE]),
        calibrationOffsetDb = CalibrationConfig.sanitize(
            this[Keys.CALIBRATION_OFFSET_DB] ?: CalibrationConfig.DEFAULT_OFFSET_DB,
        ),
        graphDuration = GraphDuration.fromSeconds(this[Keys.GRAPH_DURATION_SECONDS]),
        showDecimal = this[Keys.SHOW_DECIMAL] ?: AppSettings.DEFAULT_SHOW_DECIMAL,
        themeMode = ThemeMode.fromStorageValue(this[Keys.THEME_MODE]),
        keepScreenOn = this[Keys.KEEP_SCREEN_ON] ?: AppSettings.DEFAULT_KEEP_SCREEN_ON,
    )

    internal object Keys {
        val RESPONSE_MODE = stringPreferencesKey("response_mode")
        val CALIBRATION_OFFSET_DB = floatPreferencesKey("calibration_offset_db")
        val GRAPH_DURATION_SECONDS = intPreferencesKey("graph_duration_seconds")
        val SHOW_DECIMAL = booleanPreferencesKey("show_decimal")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
    }
}
