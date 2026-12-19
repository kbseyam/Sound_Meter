package com.kbseyam.soundmeter.core.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class DataStoreSettingsRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createDataStore(
        testScope: TestScope,
        file: File = File(tempFolder.newFolder(), "sound_meter_settings.preferences_pb"),
    ): Pair<DataStore<Preferences>, Job> {
        val job = SupervisorJob()
        val dataStore = PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            scope = TestScope(testScope.testScheduler + job),
            produceFile = { file },
        )
        return dataStore to job
    }

    @Test
    fun emptyStore_emitsConfirmedDefaults() = runTest(StandardTestDispatcher()) {
        val (dataStore, job) = createDataStore(this)
        try {
            val repository = DataStoreSettingsRepository(dataStore)
            val actual = repository.settings.first()

            assertEquals(ResponseMode.FAST, actual.responseMode)
            assertEquals(0f, actual.calibrationOffsetDb, 0f)
            assertEquals(GraphDuration.SECONDS_30, actual.graphDuration)
            assertFalse(actual.showDecimal)
            assertEquals(ThemeMode.SYSTEM, actual.themeMode)
            assertFalse(actual.keepScreenOn)
            assertEquals(AppSettings.DEFAULT, actual)
            assertEquals(60, GraphDuration.MAX_SECONDS)
        } finally {
            job.cancel()
        }
    }

    @Test
    fun updatingEachPreference_persistsAndEmits() = runTest(StandardTestDispatcher()) {
        val (dataStore, job) = createDataStore(this)
        try {
            val repository = DataStoreSettingsRepository(dataStore)

            repository.setResponseMode(ResponseMode.SLOW)
            repository.setCalibrationOffsetDb(-7f)
            repository.setGraphDuration(GraphDuration.SECONDS_60)
            repository.setShowDecimal(true)
            repository.setThemeMode(ThemeMode.DARK)
            repository.setKeepScreenOn(true)

            val actual = repository.settings.first()
            assertEquals(ResponseMode.SLOW, actual.responseMode)
            assertEquals(-7f, actual.calibrationOffsetDb, 0f)
            assertEquals(GraphDuration.SECONDS_60, actual.graphDuration)
            assertTrue(actual.showDecimal)
            assertEquals(ThemeMode.DARK, actual.themeMode)
            assertTrue(actual.keepScreenOn)
        } finally {
            job.cancel()
        }
    }

    @Test
    fun calibrationOffset_isClampedAndSanitizedOnWriteAndRead() = runTest(StandardTestDispatcher()) {
        val (dataStore, job) = createDataStore(this)
        try {
            val repository = DataStoreSettingsRepository(dataStore)

            repository.setCalibrationOffsetDb(45f)
            assertEquals(20f, repository.settings.first().calibrationOffsetDb, 0f)

            repository.setCalibrationOffsetDb(-99f)
            assertEquals(-20f, repository.settings.first().calibrationOffsetDb, 0f)

            repository.setCalibrationOffsetDb(2.6f)
            assertEquals(3f, repository.settings.first().calibrationOffsetDb, 0f)

            repository.setCalibrationOffsetDb(Float.NaN)
            assertEquals(0f, repository.settings.first().calibrationOffsetDb, 0f)

            repository.setCalibrationOffsetDb(Float.POSITIVE_INFINITY)
            assertEquals(0f, repository.settings.first().calibrationOffsetDb, 0f)

            repository.setCalibrationOffsetDb(-0.0f)
            val normalizedZero = repository.settings.first().calibrationOffsetDb
            assertEquals(0f.toRawBits(), normalizedZero.toRawBits())

            // Simulate out-of-range value written directly into preferences storage
            dataStore.edit { prefs ->
                prefs[DataStoreSettingsRepository.Keys.CALIBRATION_OFFSET_DB] = 123.4f
                prefs[DataStoreSettingsRepository.Keys.RESPONSE_MODE] = "UNKNOWN_MODE"
                prefs[DataStoreSettingsRepository.Keys.THEME_MODE] = "LEGACY_THEME"
                prefs[DataStoreSettingsRepository.Keys.GRAPH_DURATION_SECONDS] = 999
            }

            val sanitized = repository.settings.first()
            assertEquals(20f, sanitized.calibrationOffsetDb, 0f)
            assertEquals(ResponseMode.DEFAULT, sanitized.responseMode)
            assertEquals(ThemeMode.DEFAULT, sanitized.themeMode)
            assertEquals(GraphDuration.DEFAULT, sanitized.graphDuration)
        } finally {
            job.cancel()
        }
    }

    @Test
    fun resetCalibration_resetsOffsetToZero() = runTest(StandardTestDispatcher()) {
        val (dataStore, job) = createDataStore(this)
        try {
            val repository = DataStoreSettingsRepository(dataStore)
            repository.setCalibrationOffsetDb(-12f)
            assertEquals(-12f, repository.settings.first().calibrationOffsetDb, 0f)

            repository.resetCalibration()
            assertEquals(0f, repository.settings.first().calibrationOffsetDb, 0f)
        } finally {
            job.cancel()
        }
    }

    @Test
    fun corruptFile_recoversToDefaultsViaCorruptionHandler() = runTest(StandardTestDispatcher()) {
        val corruptFile = File(tempFolder.newFolder(), "sound_meter_settings.preferences_pb")
        corruptFile.writeBytes(byteArrayOf(0x01, 0x02, 0x03, 0x7F, 0x00, 0x55))

        val (dataStore, job) = createDataStore(this, file = corruptFile)
        try {
            val repository = DataStoreSettingsRepository(dataStore)
            assertEquals(AppSettings.DEFAULT, repository.settings.first())
        } finally {
            job.cancel()
        }
    }

    @Test
    fun ioExceptionOnRead_fallsBackToDefaults() = runTest(StandardTestDispatcher()) {
        val failingDataStore = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow {
                throw IOException("Simulated disk read error")
            }

            override suspend fun updateData(
                transform: suspend (t: Preferences) -> Preferences,
            ): Preferences = emptyPreferences()
        }

        val repository = DataStoreSettingsRepository(failingDataStore)
        assertEquals(AppSettings.DEFAULT, repository.settings.first())
    }

    @Test(expected = IllegalStateException::class)
    fun nonIoExceptionOnRead_isRethrown() = runTest(StandardTestDispatcher()) {
        val failingDataStore = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow {
                throw IllegalStateException("Unexpected error")
            }

            override suspend fun updateData(
                transform: suspend (t: Preferences) -> Preferences,
            ): Preferences = emptyPreferences()
        }

        val repository = DataStoreSettingsRepository(failingDataStore)
        repository.settings.first()
    }

    @Test
    fun observeAndUpdateUseCases_delegateToRepository() = runTest(StandardTestDispatcher()) {
        val (dataStore, job) = createDataStore(this)
        try {
            val repository = DataStoreSettingsRepository(dataStore)
            val observe = ObserveSettingsUseCase(repository)

            UpdateResponseModeUseCase(repository)(ResponseMode.SLOW)
            UpdateCalibrationUseCase(repository)(5f)
            UpdateGraphDurationUseCase(repository)(GraphDuration.SECONDS_15)
            UpdateShowDecimalUseCase(repository)(true)
            UpdateThemeModeUseCase(repository)(ThemeMode.LIGHT)
            UpdateKeepScreenOnUseCase(repository)(true)

            val updated = observe().first()
            assertEquals(ResponseMode.SLOW, updated.responseMode)
            assertEquals(5f, updated.calibrationOffsetDb, 0f)
            assertEquals(GraphDuration.SECONDS_15, updated.graphDuration)
            assertTrue(updated.showDecimal)
            assertEquals(ThemeMode.LIGHT, updated.themeMode)
            assertTrue(updated.keepScreenOn)

            ResetCalibrationUseCase(repository)()
            assertEquals(0f, observe().first().calibrationOffsetDb, 0f)
        } finally {
            job.cancel()
        }
    }
}
