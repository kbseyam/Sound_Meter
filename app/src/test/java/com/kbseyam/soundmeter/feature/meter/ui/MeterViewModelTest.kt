package com.kbseyam.soundmeter.feature.meter.ui

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelStore
import com.kbseyam.soundmeter.core.audio.AudioEngineConfig
import com.kbseyam.soundmeter.core.audio.AudioResponseMode
import com.kbseyam.soundmeter.core.audio.AudioSessionStatus
import com.kbseyam.soundmeter.core.audio.AutoPauseReason
import com.kbseyam.soundmeter.core.audio.MeterSnapshot
import com.kbseyam.soundmeter.core.audio.SessionCoordinator
import com.kbseyam.soundmeter.core.audio.SessionStatsState
import com.kbseyam.soundmeter.core.lifecycle.AppForegroundObserver
import com.kbseyam.soundmeter.core.lifecycle.ObserveAppForegroundUseCase
import com.kbseyam.soundmeter.core.settings.AppSettings
import com.kbseyam.soundmeter.core.settings.CalibrationConfig
import com.kbseyam.soundmeter.core.settings.GraphDuration
import com.kbseyam.soundmeter.core.settings.ObserveSettingsUseCase
import com.kbseyam.soundmeter.core.settings.ResponseMode
import com.kbseyam.soundmeter.core.settings.SettingsRepository
import com.kbseyam.soundmeter.core.settings.ThemeMode
import com.kbseyam.soundmeter.feature.meter.domain.MicPermissionState
import com.kbseyam.soundmeter.feature.meter.domain.SettingsToAudioConfigMapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MeterViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var testScope: TestScope
    private lateinit var coordinator: FakeSessionCoordinator
    private lateinit var settingsRepository: FakeSettingsRepository
    private lateinit var processLifecycle: FakeLifecycle
    private lateinit var viewModel: MeterViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        testScope = TestScope(testDispatcher)
        coordinator = FakeSessionCoordinator()
        settingsRepository = FakeSettingsRepository()
        processLifecycle = FakeLifecycle(Lifecycle.State.STARTED)

        val foregroundObserver = AppForegroundObserver(
            processLifecycle = processLifecycle,
            isMainThread = { true },
            postToMainThread = { it() },
        )
        viewModel = MeterViewModel(
            sessionCoordinator = coordinator,
            observeSettingsUseCase = ObserveSettingsUseCase(settingsRepository),
            observeAppForegroundUseCase = ObserveAppForegroundUseCase(foregroundObserver),
            settingsToAudioConfigMapper = SettingsToAudioConfigMapper(),
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun startsPausedUntilPermissionGrantedAndRunsWhenAllClear() = runTest(testDispatcher) {
        advanceUntilIdle()

        assertEquals(
            setOf(AutoPauseReason.PERMISSION_MISSING),
            viewModel.uiState.value.activeAutoPauseReasons,
        )
        assertTrue(viewModel.uiState.value.status is AudioSessionStatus.PausedAuto)

        viewModel.onPermissionStateChanged(MicPermissionState.GRANTED)
        advanceUntilIdle()

        assertEquals(MicPermissionState.GRANTED, viewModel.uiState.value.permissionState)
        assertTrue(viewModel.uiState.value.activeAutoPauseReasons.isEmpty())
        assertEquals(AudioSessionStatus.Running, viewModel.uiState.value.status)
    }

    @Test
    fun manualPauseSurvivesSettingsOpenCloseAndBackgroundForeground() = runTest(testDispatcher) {
        viewModel.onPermissionStateChanged(MicPermissionState.GRANTED)
        advanceUntilIdle()
        assertEquals(AudioSessionStatus.Running, viewModel.uiState.value.status)

        // User manually pauses.
        viewModel.toggleManualPause()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isManuallyPaused)
        assertEquals(AudioSessionStatus.PausedManual, viewModel.uiState.value.status)

        // Open and close Settings.
        viewModel.onSettingsVisibilityChanged(true)
        viewModel.onSettingsVisibilityChanged(false)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isManuallyPaused)
        assertEquals(AudioSessionStatus.PausedManual, viewModel.uiState.value.status)

        // App moves to background and returns to foreground.
        processLifecycle.moveTo(Lifecycle.State.CREATED)
        advanceUntilIdle()
        processLifecycle.moveTo(Lifecycle.State.STARTED)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isManuallyPaused)
        assertEquals(AudioSessionStatus.PausedManual, viewModel.uiState.value.status)

        // Only explicit resume restarts capture.
        viewModel.toggleManualPause()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isManuallyPaused)
        assertEquals(AudioSessionStatus.Running, viewModel.uiState.value.status)
    }

    @Test
    fun autoPauseResumesCleanlyWhenClearedAndNotManuallyPaused() = runTest(testDispatcher) {
        viewModel.onPermissionStateChanged(MicPermissionState.GRANTED)
        advanceUntilIdle()
        assertEquals(AudioSessionStatus.Running, viewModel.uiState.value.status)

        // Settings open -> auto pause -> close -> auto resume.
        viewModel.onSettingsVisibilityChanged(true)
        advanceUntilIdle()
        assertEquals(
            setOf(AutoPauseReason.SETTINGS_OPEN),
            viewModel.uiState.value.activeAutoPauseReasons,
        )
        assertTrue(viewModel.uiState.value.status is AudioSessionStatus.PausedAuto)

        viewModel.onSettingsVisibilityChanged(false)
        advanceUntilIdle()
        assertEquals(AudioSessionStatus.Running, viewModel.uiState.value.status)

        // Background -> auto pause -> foreground -> auto resume.
        processLifecycle.moveTo(Lifecycle.State.CREATED)
        advanceUntilIdle()
        assertEquals(
            setOf(AutoPauseReason.APP_BACKGROUNDED),
            viewModel.uiState.value.activeAutoPauseReasons,
        )
        assertTrue(viewModel.uiState.value.status is AudioSessionStatus.PausedAuto)

        processLifecycle.moveTo(Lifecycle.State.STARTED)
        advanceUntilIdle()
        assertEquals(AudioSessionStatus.Running, viewModel.uiState.value.status)

        // Permission revoked -> auto pause -> re-granted -> auto resume.
        viewModel.onPermissionStateChanged(MicPermissionState.PERMANENTLY_DENIED)
        advanceUntilIdle()
        assertEquals(MicPermissionState.PERMANENTLY_DENIED, viewModel.uiState.value.permissionState)
        assertEquals(
            setOf(AutoPauseReason.PERMISSION_MISSING),
            viewModel.uiState.value.activeAutoPauseReasons,
        )

        viewModel.onPermissionStateChanged(MicPermissionState.GRANTED)
        advanceUntilIdle()
        assertEquals(AudioSessionStatus.Running, viewModel.uiState.value.status)
    }

    @Test
    fun overlappingAutoPauseReasonsStayPausedUntilAllClear() = runTest(testDispatcher) {
        // Start with permission denied AND open settings AND backgrounded.
        viewModel.onSettingsVisibilityChanged(true)
        processLifecycle.moveTo(Lifecycle.State.CREATED)
        advanceUntilIdle()

        assertEquals(
            setOf(
                AutoPauseReason.PERMISSION_MISSING,
                AutoPauseReason.SETTINGS_OPEN,
                AutoPauseReason.APP_BACKGROUNDED,
            ),
            viewModel.uiState.value.activeAutoPauseReasons,
        )

        // Clear permission only -> still paused.
        viewModel.onPermissionStateChanged(MicPermissionState.GRANTED)
        advanceUntilIdle()
        assertEquals(
            setOf(AutoPauseReason.SETTINGS_OPEN, AutoPauseReason.APP_BACKGROUNDED),
            viewModel.uiState.value.activeAutoPauseReasons,
        )
        assertTrue(viewModel.uiState.value.status is AudioSessionStatus.PausedAuto)

        // Clear background only -> still paused because Settings is open.
        processLifecycle.moveTo(Lifecycle.State.STARTED)
        advanceUntilIdle()
        assertEquals(
            setOf(AutoPauseReason.SETTINGS_OPEN),
            viewModel.uiState.value.activeAutoPauseReasons,
        )
        assertTrue(viewModel.uiState.value.status is AudioSessionStatus.PausedAuto)

        // Clear Settings -> ALL clear -> resumes!
        viewModel.onSettingsVisibilityChanged(false)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.activeAutoPauseReasons.isEmpty())
        assertEquals(AudioSessionStatus.Running, viewModel.uiState.value.status)
    }

    @Test
    fun settingsChangesForwardMappedAudioEngineConfigAndExposeSnapshot() = runTest(testDispatcher) {
        assertSame(coordinator.snapshot, viewModel.snapshot)

        settingsRepository.setResponseMode(ResponseMode.SLOW)
        settingsRepository.setCalibrationOffsetDb(-4f)
        settingsRepository.setGraphDuration(GraphDuration.SECONDS_60)
        settingsRepository.setShowDecimal(true)
        settingsRepository.setKeepScreenOn(true)
        advanceUntilIdle()

        assertEquals(
            AudioEngineConfig(
                responseMode = AudioResponseMode.SLOW,
                calibrationOffsetDb = -4f,
                graphDurationSeconds = 60,
            ),
            coordinator.lastConfig,
        )
        assertEquals(ResponseMode.SLOW, viewModel.uiState.value.responseMode)
        assertEquals(-4f, viewModel.uiState.value.calibrationOffsetDb, 0f)
        assertEquals(GraphDuration.SECONDS_60, viewModel.uiState.value.graphDuration)
        assertTrue(viewModel.uiState.value.showDecimal)
        assertTrue(viewModel.uiState.value.keepScreenOn)
    }

    @Test
    fun resetAndRetryDelegateAndOnClearedReleasesCoordinator() = runTest(testDispatcher) {
        viewModel.resetSession()
        viewModel.retryCapture()
        assertEquals(1, coordinator.resetCount)
        assertEquals(1, coordinator.retryCount)
        assertFalse(coordinator.isReleased)

        val store = ViewModelStore()
        store.put("meter", viewModel)
        store.clear()

        assertTrue(coordinator.isReleased)
    }
}

private class FakeSessionCoordinator : SessionCoordinator {
    private val _snapshot = MutableStateFlow(MeterSnapshot())
    override val snapshot: StateFlow<MeterSnapshot> = _snapshot.asStateFlow()

    private val _stats = MutableStateFlow(SessionStatsState())
    override val stats: StateFlow<SessionStatsState> = _stats.asStateFlow()

    var lastConfig: AudioEngineConfig = AudioEngineConfig()
        private set
    var resetCount: Int = 0
        private set
    var retryCount: Int = 0
        private set
    var isReleased: Boolean = false
        private set

    private var isManuallyPaused: Boolean = false
    private val autoPauseReasons = mutableSetOf<AutoPauseReason>()
    private var started: Boolean = false

    override fun updateConfig(config: AudioEngineConfig) {
        lastConfig = config
    }

    override fun start() {
        started = true
        emitStatus()
    }

    override fun setManualPaused(paused: Boolean) {
        isManuallyPaused = paused
        emitStatus()
    }

    override fun setAutoPauseReason(reason: AutoPauseReason, active: Boolean) {
        if (active) {
            autoPauseReasons.add(reason)
        } else {
            autoPauseReasons.remove(reason)
        }
        emitStatus()
    }

    override fun retry() {
        retryCount += 1
        emitStatus()
    }

    override fun reset() {
        resetCount += 1
    }

    override fun release() {
        isReleased = true
    }

    private fun emitStatus() {
        if (!started && autoPauseReasons.isEmpty() && !isManuallyPaused) return
        val status = when {
            isManuallyPaused -> AudioSessionStatus.PausedManual
            autoPauseReasons.isNotEmpty() -> AudioSessionStatus.PausedAuto(autoPauseReasons.toSet())
            else -> AudioSessionStatus.Running
        }
        _stats.value = SessionStatsState(
            status = status,
            isManuallyPaused = isManuallyPaused,
            activeAutoPauseReasons = autoPauseReasons.toSet(),
        )
    }
}

private class FakeSettingsRepository : SettingsRepository {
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

private class FakeLifecycle(initialState: State) : Lifecycle() {
    private var state: State = initialState
    private val observers = mutableListOf<LifecycleEventObserver>()
    private val owner = object : LifecycleOwner {
        override val lifecycle: Lifecycle = this@FakeLifecycle
    }

    override val currentState: State
        get() = state

    override fun addObserver(observer: androidx.lifecycle.LifecycleObserver) {
        val adapted = if (observer is androidx.lifecycle.DefaultLifecycleObserver) {
            LifecycleEventObserver { source, event ->
                when (event) {
                    Event.ON_CREATE -> observer.onCreate(source)
                    Event.ON_START -> observer.onStart(source)
                    Event.ON_RESUME -> observer.onResume(source)
                    Event.ON_PAUSE -> observer.onPause(source)
                    Event.ON_STOP -> observer.onStop(source)
                    Event.ON_DESTROY -> observer.onDestroy(source)
                    Event.ON_ANY -> Unit
                }
            }
        } else {
            observer as LifecycleEventObserver
        }
        observers.add(adapted)
    }

    override fun removeObserver(observer: androidx.lifecycle.LifecycleObserver) {
        observers.clear()
    }

    fun moveTo(newState: State) {
        val event = when {
            newState == State.STARTED && state == State.CREATED -> Event.ON_START
            newState == State.CREATED && state == State.STARTED -> Event.ON_STOP
            else -> return
        }
        state = newState
        observers.toList().forEach { it.onStateChanged(owner, event) }
    }
}
