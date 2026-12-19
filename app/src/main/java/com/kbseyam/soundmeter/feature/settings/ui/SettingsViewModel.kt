package com.kbseyam.soundmeter.feature.settings.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kbseyam.soundmeter.core.settings.GraphDuration
import com.kbseyam.soundmeter.core.settings.ObserveSettingsUseCase
import com.kbseyam.soundmeter.core.settings.ResetCalibrationUseCase
import com.kbseyam.soundmeter.core.settings.ResponseMode
import com.kbseyam.soundmeter.core.settings.ThemeMode
import com.kbseyam.soundmeter.core.settings.UpdateCalibrationUseCase
import com.kbseyam.soundmeter.core.settings.UpdateGraphDurationUseCase
import com.kbseyam.soundmeter.core.settings.UpdateKeepScreenOnUseCase
import com.kbseyam.soundmeter.core.settings.UpdateResponseModeUseCase
import com.kbseyam.soundmeter.core.settings.UpdateShowDecimalUseCase
import com.kbseyam.soundmeter.core.settings.UpdateThemeModeUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel backing the modal-like Settings screen.
 *
 * Scoped to the `SettingsRoute` Navigation 3 entry so it clears cleanly when Settings closes.
 * Exposes direct functions (no unified `Action` class) delegating to shared `core/settings`
 * use cases. Completely decoupled from `feature/meter`.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    observeSettingsUseCase: ObserveSettingsUseCase,
    private val updateResponseModeUseCase: UpdateResponseModeUseCase,
    private val updateCalibrationUseCase: UpdateCalibrationUseCase,
    private val resetCalibrationUseCase: ResetCalibrationUseCase,
    private val updateGraphDurationUseCase: UpdateGraphDurationUseCase,
    private val updateShowDecimalUseCase: UpdateShowDecimalUseCase,
    private val updateThemeModeUseCase: UpdateThemeModeUseCase,
    private val updateKeepScreenOnUseCase: UpdateKeepScreenOnUseCase,
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = observeSettingsUseCase()
        .map { settings -> SettingsUiState(settings = settings) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = SettingsUiState(),
        )

    fun updateResponseMode(mode: ResponseMode) {
        viewModelScope.launch {
            updateResponseModeUseCase(mode)
        }
    }

    fun updateCalibrationOffset(offsetDb: Float) {
        viewModelScope.launch {
            updateCalibrationUseCase(offsetDb)
        }
    }

    fun resetCalibration() {
        viewModelScope.launch {
            resetCalibrationUseCase()
        }
    }

    fun updateGraphDuration(duration: GraphDuration) {
        viewModelScope.launch {
            updateGraphDurationUseCase(duration)
        }
    }

    fun updateShowDecimal(showDecimal: Boolean) {
        viewModelScope.launch {
            updateShowDecimalUseCase(showDecimal)
        }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            updateThemeModeUseCase(mode)
        }
    }

    fun updateKeepScreenOn(keepScreenOn: Boolean) {
        viewModelScope.launch {
            updateKeepScreenOnUseCase(keepScreenOn)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
