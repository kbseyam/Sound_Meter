package com.kbseyam.soundmeter.navigation

import androidx.compose.material3.HorizontalSharedAxisNavigationTransitions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.kbseyam.soundmeter.feature.meter.ui.MeterScreen
import com.kbseyam.soundmeter.feature.meter.ui.MeterViewModel
import com.kbseyam.soundmeter.feature.settings.ui.SettingsScreen
import com.kbseyam.soundmeter.feature.settings.ui.SettingsViewModel

/**
 * Top-level Navigation 3 graph for Sound Meter.
 *
 * Key guarantees:
 * - Relies solely on Navigation 3's built-in Predictive Back handling (no manual
 *   `NavigationEventDispatcher`).
 * - Uses Material 3 `1.6.0-alpha03` [HorizontalSharedAxisNavigationTransitions] for forward,
 *   backward, and live Predictive Back gesture transforms.
 * - Hoists [MeterViewModel] to the navigation host scope (Activity-scoped) so it survives
 *   Settings navigation and reacts deterministically when [SettingsRoute] enters or leaves
 *   the top of the back stack — immune to cancelled Predictive Back gestures.
 * - Scopes [SettingsViewModel] to the [SettingsRoute] `NavEntry` via
 *   [rememberViewModelStoreNavEntryDecorator] so it clears cleanly when Settings closes.
 * - Keeps `feature/meter` and `feature/settings` completely decoupled.
 */
@Composable
fun AppNavigation(
    modifier: Modifier = Modifier,
) {
    val meterViewModel: MeterViewModel = hiltViewModel()
    val backStack = rememberNavBackStack(SoundMeterSavedStateConfiguration, MeterRoute)

    val isSettingsOpen = backStack.lastOrNull() == SettingsRoute
    LaunchedEffect(isSettingsOpen) {
        meterViewModel.onSettingsVisibilityChanged(isSettingsOpen)
    }

    val density = LocalDensity.current
    val scrimColor = HorizontalSharedAxisNavigationTransitions.scrimColor

    NavDisplay(
        backStack = backStack,
        modifier = modifier,
        onBack = {
            if (backStack.size > 1) {
                backStack.removeLastOrNull()
            }
        },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        transitionSpec = {
            HorizontalSharedAxisNavigationTransitions.forwardTransform()
        },
        popTransitionSpec = {
            HorizontalSharedAxisNavigationTransitions.backwardTransform()
        },
        predictivePopTransformSpec = { backEvent ->
            HorizontalSharedAxisNavigationTransitions.predictiveBackTransform(
                backEvent = backEvent,
                density = density,
                scrimColor = scrimColor,
            )
        },
        entryProvider = entryProvider {
            entry<MeterRoute> {
                val uiState by meterViewModel.uiState.collectAsStateWithLifecycle()
                MeterScreen(
                    uiState = uiState,
                    snapshot = meterViewModel.snapshot,
                    onTogglePause = meterViewModel::toggleManualPause,
                    onReset = meterViewModel::resetSession,
                    onRetry = meterViewModel::retryCapture,
                    onPermissionStateChanged = meterViewModel::onPermissionStateChanged,
                    onOpenSettings = dropUnlessResumed {
                        if (backStack.lastOrNull() != SettingsRoute) {
                            backStack.add(SettingsRoute)
                        }
                    },
                )
            }

            entry<SettingsRoute> {
                val settingsViewModel: SettingsViewModel = hiltViewModel()
                val uiState by settingsViewModel.uiState.collectAsStateWithLifecycle()
                SettingsScreen(
                    uiState = uiState,
                    onBack = dropUnlessResumed {
                        if (backStack.size > 1) {
                            backStack.removeLastOrNull()
                        }
                    },
                    onResponseModeSelected = settingsViewModel::updateResponseMode,
                    onCalibrationOffsetChanged = settingsViewModel::updateCalibrationOffset,
                    onResetCalibration = settingsViewModel::resetCalibration,
                    onGraphDurationSelected = settingsViewModel::updateGraphDuration,
                    onShowDecimalChanged = settingsViewModel::updateShowDecimal,
                    onThemeModeSelected = settingsViewModel::updateThemeMode,
                    onKeepScreenOnChanged = settingsViewModel::updateKeepScreenOn,
                )
            }
        },
    )
}
