package com.kbseyam.soundmeter.feature.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kbseyam.soundmeter.core.settings.ThemeMode

/**
 * Minimal placeholder screen for Part 5 to verify Navigation 3 modal-like flow,
 * transitions, Predictive Back, `MeterViewModel` survival, and live theme switching.
 *
 * Replaced in Part 7 with the final `SegmentedListItem`, `ScrollField`, `ButtonGroup`,
 * and `Switch` Settings UI.
 */
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onBack: () -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onResetCalibration: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = "Theme: ${uiState.settings.themeMode}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    if (mode == uiState.settings.themeMode) {
                        Button(onClick = { onThemeModeSelected(mode) }) {
                            Text(text = mode.name)
                        }
                    } else {
                        OutlinedButton(onClick = { onThemeModeSelected(mode) }) {
                            Text(text = mode.name)
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = onResetCalibration,
                enabled = !uiState.isCalibrationAtZero,
            ) {
                Text(text = "Reset Calibration (${uiState.settings.calibrationOffsetDb} dB)")
            }
            Button(onClick = onBack) {
                Text(text = "Back")
            }
        }
    }
}
