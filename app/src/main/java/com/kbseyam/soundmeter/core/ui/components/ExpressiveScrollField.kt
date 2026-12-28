package com.kbseyam.soundmeter.core.ui.components

import android.content.res.Configuration
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollField
import androidx.compose.material3.ScrollFieldColors
import androidx.compose.material3.ScrollFieldDefaults
import androidx.compose.material3.ScrollFieldState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberScrollFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kbseyam.soundmeter.core.ui.theme.SoundMeterTheme
import com.kbseyam.soundmeter.core.ui.theme.withTabularFigures
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop

/**
 * Thin wrapper isolating Material 3 `1.6.0-alpha03` [ScrollField] usage inside `core/ui/components`.
 *
 * - Keeps the wheel scroll-only (matches M3 [ScrollField]).
 * - Requires localized [contentDescription] and [fieldAccessibilityDescription] from callers.
 * - Exposes [flingBehavior] and [selectionAnimationSpec] for expressive spring/fling tuning.
 * - Optionally fires a light selection tick haptic via [LocalHapticFeedback] when the settled
 *   option changes during interaction (no extra permissions needed).
 */
@Composable
fun ExpressiveScrollField(
    state: ScrollFieldState,
    contentDescription: String?,
    fieldAccessibilityDescription: (index: Int) -> String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ScrollFieldColors = ScrollFieldDefaults.colors(),
    interactionSource: MutableInteractionSource? = null,
    selectionAnimationSpec: FiniteAnimationSpec<Float> = ScrollFieldDefaults.selectionAnimationSpec,
    flingBehavior: TargetedFlingBehavior = ScrollFieldDefaults.flingBehavior(state = state),
    enableSelectionHaptics: Boolean = true,
    field: @Composable (index: Int, selected: Boolean, enabled: Boolean) -> Unit =
        { index, selected, isEnabled ->
            ScrollFieldDefaults.Item(
                index = index,
                selected = selected,
                modifier = Modifier,
                enabled = isEnabled,
                colors = colors,
            )
        },
) {
    if (enableSelectionHaptics && enabled) {
        val hapticFeedback = LocalHapticFeedback.current
        LaunchedEffect(state, hapticFeedback) {
            snapshotFlow { state.selectedOption }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                }
        }
    }

    ScrollField(
        state = state,
        contentDescription = contentDescription,
        modifier = modifier,
        enabled = enabled,
        colors = colors,
        fieldAccessibilityDescription = fieldAccessibilityDescription,
        interactionSource = interactionSource,
        selectionAnimationSpec = selectionAnimationSpec,
        flingBehavior = flingBehavior,
        field = field,
    )
}

@Composable
private fun ScrollFieldPreviewFixture() {
    val state = rememberScrollFieldState(itemCount = 41, index = 20)
    Surface(color = MaterialTheme.colorScheme.surface) {
        Box(modifier = Modifier.padding(16.dp), contentAlignment = Alignment.Center) {
            ExpressiveScrollField(
                state = state,
                contentDescription = null,
                fieldAccessibilityDescription = { index -> "${index - 20}" },
                modifier = Modifier
                    .width(120.dp)
                    .height(ScrollFieldDefaults.ScrollFieldHeight),
                field = { index, selected, _ ->
                    val offset = index - 20
                    val label = if (offset > 0) "+$offset" else "$offset"
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = label,
                            style = (if (selected) {
                                MaterialTheme.typography.headlineMediumEmphasized
                            } else {
                                MaterialTheme.typography.titleMedium
                            }).withTabularFigures(),
                            color = if (selected) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                        )
                    }
                },
            )
        }
    }
}

@Preview(name = "ScrollField — Light", showBackground = true)
@Composable
private fun ExpressiveScrollFieldLightPreview() {
    SoundMeterTheme(darkTheme = false) {
        ScrollFieldPreviewFixture()
    }
}

@Preview(
    name = "ScrollField — Dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    showBackground = true,
)
@Composable
private fun ExpressiveScrollFieldDarkPreview() {
    SoundMeterTheme(darkTheme = true) {
        ScrollFieldPreviewFixture()
    }
}

@Preview(name = "ScrollField — Arabic RTL", locale = "ar", showBackground = true)
@Composable
private fun ExpressiveScrollFieldRtlPreview() {
    SoundMeterTheme(darkTheme = false) {
        ScrollFieldPreviewFixture()
    }
}
