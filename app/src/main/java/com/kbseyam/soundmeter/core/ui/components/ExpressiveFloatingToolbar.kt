package com.kbseyam.soundmeter.core.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarColors
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.FloatingToolbarScrollBehavior
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.VerticalFloatingToolbar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kbseyam.soundmeter.core.ui.theme.SoundMeterTheme

/**
 * Flexible `RowScope` wrapper around Material 3 `1.6.0-alpha03` [HorizontalFloatingToolbar].
 *
 * Defaults to [expanded] `= true` and [FloatingToolbarDefaults.vibrantFloatingToolbarColors],
 * exposing optional [leadingContent] and [trailingContent] slots for the meter screen's
 * Pause/Resume, Reset, and Settings controls.
 */
@Composable
fun ExpressiveFloatingToolbar(
    modifier: Modifier = Modifier,
    expanded: Boolean = true,
    colors: FloatingToolbarColors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
    contentPadding: PaddingValues = FloatingToolbarDefaults.ContentPadding,
    scrollBehavior: FloatingToolbarScrollBehavior? = null,
    shape: Shape = FloatingToolbarDefaults.ContainerShape,
    leadingContent: @Composable (RowScope.() -> Unit)? = null,
    trailingContent: @Composable (RowScope.() -> Unit)? = null,
    expandedShadowElevation: Dp = FloatingToolbarDefaults.ContainerExpandedElevation,
    collapsedShadowElevation: Dp = FloatingToolbarDefaults.ContainerCollapsedElevation,
    content: @Composable RowScope.() -> Unit,
) {
    HorizontalFloatingToolbar(
        expanded = expanded,
        modifier = modifier,
        colors = colors,
        contentPadding = contentPadding,
        scrollBehavior = scrollBehavior,
        shape = shape,
        leadingContent = leadingContent,
        trailingContent = trailingContent,
        expandedShadowElevation = expandedShadowElevation,
        collapsedShadowElevation = collapsedShadowElevation,
        content = content,
    )
}

/**
 * Flexible `ColumnScope` wrapper around Material 3 `1.6.0-alpha03` [VerticalFloatingToolbar].
 *
 * Used along the end edge in short-height landscape layouts to free vertical space for the
 * live gauge, stats, and graph while keeping the same vibrant toolbar styling as
 * [ExpressiveFloatingToolbar].
 */
@Composable
fun ExpressiveVerticalFloatingToolbar(
    modifier: Modifier = Modifier,
    expanded: Boolean = true,
    colors: FloatingToolbarColors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
    contentPadding: PaddingValues = FloatingToolbarDefaults.ContentPadding,
    scrollBehavior: FloatingToolbarScrollBehavior? = null,
    shape: Shape = FloatingToolbarDefaults.ContainerShape,
    leadingContent: @Composable (ColumnScope.() -> Unit)? = null,
    trailingContent: @Composable (ColumnScope.() -> Unit)? = null,
    expandedShadowElevation: Dp = FloatingToolbarDefaults.ContainerExpandedElevation,
    collapsedShadowElevation: Dp = FloatingToolbarDefaults.ContainerCollapsedElevation,
    content: @Composable ColumnScope.() -> Unit,
) {
    VerticalFloatingToolbar(
        expanded = expanded,
        modifier = modifier,
        colors = colors,
        contentPadding = contentPadding,
        scrollBehavior = scrollBehavior,
        shape = shape,
        leadingContent = leadingContent,
        trailingContent = trailingContent,
        expandedShadowElevation = expandedShadowElevation,
        collapsedShadowElevation = collapsedShadowElevation,
        content = content,
    )
}

/**
 * Thin wrapper isolating `@OptIn(ExperimentalMaterial3ExpressiveApi::class)` for the
 * `ToggleButton` overload with a dedicated morphing [icon] slot.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveIconToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
    icon: @Composable () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    ToggleButton(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        icon = icon,
        contentPadding = contentPadding,
        content = content,
    )
}

/**
 * Icon-only expressive [ToggleButton] wrapper sized for narrow vertical floating toolbars.
 */
@Composable
fun ExpressiveCompactToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    ToggleButton(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        contentPadding = PaddingValues(0.dp),
        content = content,
    )
}

@Composable
private fun FloatingToolbarPreviewFixture() {
    var paused by remember { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.padding(16.dp), contentAlignment = Alignment.Center) {
            ExpressiveFloatingToolbar(
                leadingContent = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "↺",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                },
                trailingContent = {
                    Text(
                        text = "⚙",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                },
            ) {
                ToggleButton(
                    checked = paused,
                    onCheckedChange = { paused = it },
                ) {
                    Text(text = if (paused) "▶" else "⏸")
                }
            }
        }
    }
}

@Preview(name = "FloatingToolbar — Light", showBackground = true)
@Composable
private fun ExpressiveFloatingToolbarLightPreview() {
    SoundMeterTheme(darkTheme = false) {
        FloatingToolbarPreviewFixture()
    }
}

@Preview(
    name = "FloatingToolbar — Dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    showBackground = true,
)
@Composable
private fun ExpressiveFloatingToolbarDarkPreview() {
    SoundMeterTheme(darkTheme = true) {
        FloatingToolbarPreviewFixture()
    }
}

@Preview(name = "FloatingToolbar — Arabic RTL", locale = "ar", showBackground = true)
@Composable
private fun ExpressiveFloatingToolbarRtlPreview() {
    SoundMeterTheme(darkTheme = false) {
        FloatingToolbarPreviewFixture()
    }
}

@Preview(name = "VerticalFloatingToolbar — Light", showBackground = true)
@Composable
private fun ExpressiveVerticalFloatingToolbarLightPreview() {
    var paused by remember { mutableStateOf(false) }
    SoundMeterTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Box(modifier = Modifier.padding(16.dp), contentAlignment = Alignment.Center) {
                ExpressiveVerticalFloatingToolbar(
                    leadingContent = {
                        Text(
                            text = "↺",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    },
                    trailingContent = {
                        Text(
                            text = "⚙",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    },
                ) {
                    ToggleButton(
                        checked = paused,
                        onCheckedChange = { paused = it },
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Text(text = if (paused) "▶" else "⏸")
                    }
                }
            }
        }
    }
}
