package com.kbseyam.soundmeter.feature.meter.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import com.kbseyam.soundmeter.core.audio.MeterSnapshot
import kotlinx.coroutines.flow.StateFlow

/**
 * Minimal placeholder screen for Part 5 to verify Navigation 3 routing, transitions,
 * Predictive Back, `MeterViewModel` survival, and live theme wiring.
 *
 * Replaced in Part 6 with the final Canvas gauge, graph, and `HorizontalFloatingToolbar`.
 */
@Composable
fun MeterScreen(
    uiState: MeterUiState,
    @Suppress("UNUSED_PARAMETER") snapshot: StateFlow<MeterSnapshot>,
    onTogglePause: () -> Unit,
    onReset: () -> Unit,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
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
                text = "Sound Meter",
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = "Status: ${uiState.status::class.simpleName}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Paused: manual=${uiState.isManuallyPaused}, auto=${uiState.activeAutoPauseReasons}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Response: ${uiState.responseMode} • Cal: ${uiState.calibrationOffsetDb} dB • Window: ${uiState.graphDuration.seconds}s",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onOpenSettings) {
                Text(text = "Open Settings")
            }
            OutlinedButton(onClick = onTogglePause) {
                Text(text = if (uiState.isManuallyPaused) "Resume" else "Pause")
            }
            OutlinedButton(onClick = onReset) {
                Text(text = "Reset")
            }
            OutlinedButton(onClick = onRetry) {
                Text(text = "Retry")
            }
        }
    }
}
