package com.kbseyam.soundmeter.core.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kbseyam.soundmeter.R
import com.kbseyam.soundmeter.core.ui.theme.SoundMeterTheme

/**
 * Placement options for [ExpressiveTooltipBox] so callers stay free of
 * `@OptIn(ExperimentalMaterial3Api::class)`.
 */
enum class ExpressiveTooltipPosition {
    Above,
    Below,
    Start,
    End,
}

/**
 * Thin wrapper isolating `@OptIn(ExperimentalMaterial3Api::class)` around Material 3
 * `1.6.0-alpha03` [TooltipBox] and [PlainTooltip] using [TooltipDefaults.rememberTooltipPositionProvider].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveTooltipBox(
    tooltipText: String,
    modifier: Modifier = Modifier,
    anchorPosition: ExpressiveTooltipPosition = ExpressiveTooltipPosition.Above,
    content: @Composable () -> Unit,
) {
    val materialPosition = when (anchorPosition) {
        ExpressiveTooltipPosition.Above -> TooltipAnchorPosition.Above
        ExpressiveTooltipPosition.Below -> TooltipAnchorPosition.Below
        ExpressiveTooltipPosition.Start -> TooltipAnchorPosition.Start
        ExpressiveTooltipPosition.End -> TooltipAnchorPosition.End
    }

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
            positioning = materialPosition,
        ),
        tooltip = {
            PlainTooltip {
                Text(text = tooltipText)
            }
        },
        state = rememberTooltipState(),
        modifier = modifier,
        content = content,
    )
}

@Composable
private fun TooltipPreviewFixture() {
    Surface(color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.padding(24.dp), contentAlignment = Alignment.Center) {
            ExpressiveTooltipBox(tooltipText = "Settings") {
                IconButton(
                    onClick = {},
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_settings_24),
                        contentDescription = "Settings",
                    )
                }
            }
        }
    }
}

@Preview(name = "TooltipBox — Light", showBackground = true)
@Composable
private fun ExpressiveTooltipLightPreview() {
    SoundMeterTheme(darkTheme = false) {
        TooltipPreviewFixture()
    }
}

@Preview(
    name = "TooltipBox — Dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    showBackground = true,
)
@Composable
private fun ExpressiveTooltipDarkPreview() {
    SoundMeterTheme(darkTheme = true) {
        TooltipPreviewFixture()
    }
}

@Preview(name = "TooltipBox — Arabic RTL", locale = "ar", showBackground = true)
@Composable
private fun ExpressiveTooltipRtlPreview() {
    SoundMeterTheme(darkTheme = false) {
        TooltipPreviewFixture()
    }
}
