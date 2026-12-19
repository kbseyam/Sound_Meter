package com.kbseyam.soundmeter.feature.meter.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kbseyam.soundmeter.core.audio.AudioSessionStatus
import com.kbseyam.soundmeter.core.audio.AutoPauseReason
import com.kbseyam.soundmeter.core.audio.MeterSnapshot
import com.kbseyam.soundmeter.core.audio.SessionCoordinator
import com.kbseyam.soundmeter.core.lifecycle.ObserveAppForegroundUseCase
import com.kbseyam.soundmeter.core.settings.AppSettings
import com.kbseyam.soundmeter.core.settings.ObserveSettingsUseCase
import com.kbseyam.soundmeter.feature.meter.domain.MicPermissionState
import com.kbseyam.soundmeter.feature.meter.domain.SettingsToAudioConfigMapper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel owning the live meter session lifetime (`@ViewModelScoped` [SessionCoordinator]).
 *
 * Intentionally:
 * - Exposes direct functions (no unified `Action` class).
 * - Does NOT use `SavedStateHandle` for session data (process death starts a clean session).
 * - Separates manual pause from automatic pause reasons ([AutoPauseReason]).
 * - Receives fresh [MicPermissionState] evaluations from the UI without permanent caching.
 * - Forwards mapped [AppSettings] changes into [SessionCoordinator] so `core/audio` never
 *   depends on `SettingsRepository` or `DataStore`.
 */
@HiltViewModel
class MeterViewModel @Inject constructor(
    private val sessionCoordinator: SessionCoordinator,
    private val observeSettingsUseCase: ObserveSettingsUseCase,
    private val observeAppForegroundUseCase: ObserveAppForegroundUseCase,
    private val settingsToAudioConfigMapper: SettingsToAudioConfigMapper,
) : ViewModel() {

    private val _settings = MutableStateFlow(AppSettings.DEFAULT)
    private val _permissionState = MutableStateFlow(MicPermissionState.DENIED)

    /** Fast-path immutable stream (~20 Hz) driving Canvas gauge, Peak Hold, and graph. */
    val snapshot: StateFlow<MeterSnapshot> = sessionCoordinator.snapshot

    /** Slow-path immutable stream (~1 Hz + transitions) for stats, timer, status, and settings. */
    val uiState: StateFlow<MeterUiState> = combine(
        sessionCoordinator.stats,
        _settings,
        _permissionState,
    ) { stats, settings, permissionState ->
        MeterUiState(
            status = stats.status,
            permissionState = permissionState,
            minDb = stats.minDb,
            avgDb = stats.avgDb,
            maxDb = stats.maxDb,
            elapsedActiveMs = stats.elapsedActiveMs,
            isManuallyPaused = stats.isManuallyPaused,
            activeAutoPauseReasons = stats.activeAutoPauseReasons,
            hasData = stats.hasData,
            responseMode = settings.responseMode,
            calibrationOffsetDb = settings.calibrationOffsetDb,
            graphDuration = settings.graphDuration,
            showDecimal = settings.showDecimal,
            keepScreenOn = settings.keepScreenOn,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = buildInitialUiState(),
    )

    init {
        // Require an explicit fresh permission check from the UI before capture can begin.
        sessionCoordinator.setAutoPauseReason(AutoPauseReason.PERMISSION_MISSING, active = true)
        sessionCoordinator.start()

        viewModelScope.launch {
            observeSettingsUseCase()
                .distinctUntilChanged()
                .collect { settings ->
                    _settings.value = settings
                    sessionCoordinator.updateConfig(settingsToAudioConfigMapper.map(settings))
                }
        }

        viewModelScope.launch {
            observeAppForegroundUseCase()
                .distinctUntilChanged()
                .collect { isForeground ->
                    sessionCoordinator.setAutoPauseReason(
                        reason = AutoPauseReason.APP_BACKGROUNDED,
                        active = !isForeground,
                    )
                }
        }
    }

    /** Toggles persistent user-initiated pause. Survives settings and background round-trips. */
    fun toggleManualPause() {
        val nextPaused = !sessionCoordinator.stats.value.isManuallyPaused
        sessionCoordinator.setManualPaused(nextPaused)
    }

    /** Clears graph history, Min / Avg / Max, Peak Hold, and active session timer. */
    fun resetSession() {
        sessionCoordinator.reset()
    }

    /** Manually retries microphone capture after an error state. */
    fun retryCapture() {
        sessionCoordinator.retry()
    }

    /**
     * Driven reactively by Navigation 3 whenever Settings enters or leaves the top of the
     * Back Stack. Automatically pauses capture while Settings is open and resumes when closed
     * only if not manually paused and no other auto-pause reason is active.
     */
    fun onSettingsVisibilityChanged(isOpen: Boolean) {
        sessionCoordinator.setAutoPauseReason(
            reason = AutoPauseReason.SETTINGS_OPEN,
            active = isOpen,
        )
    }

    /**
     * Applies a freshly evaluated 3-state `RECORD_AUDIO` permission result pushed from the UI
     * on launch, permission callback, and every `ON_RESUME`.
     */
    fun onPermissionStateChanged(state: MicPermissionState) {
        _permissionState.value = state
        sessionCoordinator.setAutoPauseReason(
            reason = AutoPauseReason.PERMISSION_MISSING,
            active = state != MicPermissionState.GRANTED,
        )
    }

    override fun onCleared() {
        sessionCoordinator.release()
    }

    private fun buildInitialUiState(): MeterUiState {
        val stats = sessionCoordinator.stats.value
        val settings = _settings.value
        return MeterUiState(
            status = stats.status.takeUnless { it is AudioSessionStatus.Idle }
                ?: AudioSessionStatus.PausedAuto(setOf(AutoPauseReason.PERMISSION_MISSING)),
            permissionState = _permissionState.value,
            minDb = stats.minDb,
            avgDb = stats.avgDb,
            maxDb = stats.maxDb,
            elapsedActiveMs = stats.elapsedActiveMs,
            isManuallyPaused = stats.isManuallyPaused,
            activeAutoPauseReasons = stats.activeAutoPauseReasons,
            hasData = stats.hasData,
            responseMode = settings.responseMode,
            calibrationOffsetDb = settings.calibrationOffsetDb,
            graphDuration = settings.graphDuration,
            showDecimal = settings.showDecimal,
            keepScreenOn = settings.keepScreenOn,
        )
    }
}
