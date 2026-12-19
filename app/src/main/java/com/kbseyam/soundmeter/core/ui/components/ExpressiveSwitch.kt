package com.kbseyam.soundmeter.core.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kbseyam.soundmeter.core.ui.theme.SoundMeterTheme

/**
 * Thin wrapper around Material 3 `1.6.0-alpha03` [Switch], preserving native thumb dragging
 * (`AnchoredDraggableState`) introduced in `1.6.0-alpha02+`.
 */
@Composable
fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    thumbContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    colors: SwitchColors = SwitchDefaults.colors(),
    interactionSource: MutableInteractionSource? = null,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        thumbContent = thumbContent,
        enabled = enabled,
        colors = colors,
        interactionSource = interactionSource,
    )
}

@Composable
private fun SwitchPreviewFixture() {
    var toggled by remember { mutableStateOf(true) }
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ExpressiveSwitch(checked = toggled, onCheckedChange = { toggled = it })
            ExpressiveSwitch(checked = !toggled, onCheckedChange = { toggled = !it })
        }
    }
}

@Preview(name = "Switch — Light", showBackground = true)
@Composable
private fun ExpressiveSwitchLightPreview() {
    SoundMeterTheme(darkTheme = false) {
        SwitchPreviewFixture()
    }
}

@Preview(
    name = "Switch — Dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    showBackground = true,
)
@Composable
private fun ExpressiveSwitchDarkPreview() {
    SoundMeterTheme(darkTheme = true) {
        SwitchPreviewFixture()
    }
}

@Preview(name = "Switch — Arabic RTL", locale = "ar", showBackground = true)
@Composable
private fun ExpressiveSwitchRtlPreview() {
    SoundMeterTheme(darkTheme = false) {
        SwitchPreviewFixture()
    }
}
