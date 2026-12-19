package com.kbseyam.soundmeter.feature.settings.ui

import com.kbseyam.soundmeter.core.settings.AppSettings
import com.kbseyam.soundmeter.core.settings.CalibrationConfig
import com.kbseyam.soundmeter.core.settings.GraphDuration
import com.kbseyam.soundmeter.core.settings.ObserveSettingsUseCase
import com.kbseyam.soundmeter.core.settings.ResetCalibrationUseCase
import com.kbseyam.soundmeter.core.settings.ResponseMode
import com.kbseyam.soundmeter.core.settings.SettingsRepository
import com.kbseyam.soundmeter.core.settings.ThemeMode
import com.kbseyam.soundmeter.core.settings.UpdateCalibrationUseCase
import com.kbseyam.soundmeter.core.settings.UpdateGraphDurationUseCase
import com.kbseyam.soundmeter.core.settings.UpdateKeepScreenOnUseCase
import com.kbseyam.soundmeter.core.settings.UpdateResponseModeUseCase
import com.kbseyam.soundmeter.core.settings.UpdateShowDecimalUseCase
import com.kbseyam.soundmeter.core.settings.UpdateThemeModeUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var repository: InMemorySettingsRepository
    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        repository = InMemorySettingsRepository()
        viewModel = SettingsViewModel(
            observeSettingsUseCase = ObserveSettingsUseCase(repository),
            updateResponseModeUseCase = UpdateResponseModeUseCase(repository),
            updateCalibrationUseCase = UpdateCalibrationUseCase(repository),
            resetCalibrationUseCase = ResetCalibrationUseCase(repository),
            updateGraphDurationUseCase = UpdateGraphDurationUseCase(repository),
            updateShowDecimalUseCase = UpdateShowDecimalUseCase(repository),
            updateThemeModeUseCase = UpdateThemeModeUseCase(repository),
            updateKeepScreenOnUseCase = UpdateKeepScreenOnUseCase(repository),
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun exposesDefaultMetadataAndZeroCalibrationFlag() = runTest(testDispatcher) {
        val job = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(AppSettings.DEFAULT, state.settings)
        assertTrue(state.isCalibrationAtZero)
        assertEquals(CalibrationConfig.MIN_OFFSET_DB, state.minCalibrationOffsetDb, 0f)
        assertEquals(CalibrationConfig.MAX_OFFSET_DB, state.maxCalibrationOffsetDb, 0f)
        assertEquals(CalibrationConfig.STEP_DB, state.calibrationStepDb, 0f)
        assertEquals(GraphDuration.entries, state.graphDurationOptions)

        job.cancel()
    }

    @Test
    fun updatesAllSettingsAndResetsCalibration() = runTest(testDispatcher) {
        val job = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.updateResponseMode(ResponseMode.SLOW)
        viewModel.updateCalibrationOffset(5f)
        viewModel.updateGraphDuration(GraphDuration.SECONDS_60)
        viewModel.updateShowDecimal(true)
        viewModel.updateThemeMode(ThemeMode.DARK)
        viewModel.updateKeepScreenOn(true)
        advanceUntilIdle()

        val updated = viewModel.uiState.value
        assertEquals(ResponseMode.SLOW, updated.settings.responseMode)
        assertEquals(5f, updated.settings.calibrationOffsetDb, 0f)
        assertFalse(updated.isCalibrationAtZero)
        assertEquals(GraphDuration.SECONDS_60, updated.settings.graphDuration)
        assertTrue(updated.settings.showDecimal)
        assertEquals(ThemeMode.DARK, updated.settings.themeMode)
        assertTrue(updated.settings.keepScreenOn)

        viewModel.resetCalibration()
        advanceUntilIdle()

        assertEquals(0f, viewModel.uiState.value.settings.calibrationOffsetDb, 0f)
        assertTrue(viewModel.uiState.value.isCalibrationAtZero)

        job.cancel()
    }
}

private class InMemorySettingsRepository : SettingsRepository {
    private val state = MutableStateFlow(AppSettings.DEFAULT)
    override val settings: Flow<AppSettings> = state

    override suspend fun setResponseMode(mode: ResponseMode) {
        state.value = state.value.copy(responseMode = mode)
    }

    override suspend fun setCalibrationOffsetDb(offsetDb: Float) {
        state.value = state.value.copy(calibrationOffsetDb = CalibrationConfig.sanitize(offsetDb))
    }

    override suspend fun resetCalibration() {
        state.value = state.value.copy(calibrationOffsetDb = CalibrationConfig.DEFAULT_OFFSET_DB)
    }

    override suspend fun setGraphDuration(duration: GraphDuration) {
        state.value = state.value.copy(graphDuration = duration)
    }

    override suspend fun setShowDecimal(showDecimal: Boolean) {
        state.value = state.value.copy(showDecimal = showDecimal)
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        state.value = state.value.copy(themeMode = mode)
    }

    override suspend fun setKeepScreenOn(keepScreenOn: Boolean) {
        state.value = state.value.copy(keepScreenOn = keepScreenOn)
    }
}
