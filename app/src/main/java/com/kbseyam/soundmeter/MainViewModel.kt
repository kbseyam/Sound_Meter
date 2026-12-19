package com.kbseyam.soundmeter

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kbseyam.soundmeter.core.settings.ObserveSettingsUseCase
import com.kbseyam.soundmeter.core.settings.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Lightweight Activity-scoped ViewModel exposing the persisted [ThemeMode] so
 * [MainActivity] keeps both `SoundMeterTheme` and system bar icon contrast aligned
 * across configuration changes without re-subscribing to DataStore.
 */
@HiltViewModel
class MainViewModel @Inject constructor(
    observeSettingsUseCase: ObserveSettingsUseCase,
) : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = observeSettingsUseCase()
        .map { it.themeMode }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = ThemeMode.DEFAULT,
        )

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
