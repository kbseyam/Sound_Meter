package com.kbseyam.soundmeter.core.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemElevation
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kbseyam.soundmeter.core.ui.theme.SoundMeterTheme

/**
 * Non-interactive wrapper around Material 3 `1.6.0-alpha03` [SegmentedListItem].
 * Automatically resolves single/first/middle/last rounded shapes via
 * [ListItemDefaults.segmentedShapes] for the given [index] and [count].
 */
@Composable
fun ExpressiveSegmentedListItem(
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    overlineContent: @Composable (() -> Unit)? = null,
    supportingContent: @Composable (() -> Unit)? = null,
    verticalAlignment: Alignment.Vertical = ListItemDefaults.verticalAlignment(),
    shapes: ListItemShapes = ListItemDefaults.segmentedShapes(index = index, count = count),
    colors: ListItemColors = ListItemDefaults.segmentedColors(),
    elevation: ListItemElevation = ListItemDefaults.elevation(),
    contentPadding: PaddingValues = ListItemDefaults.ContentPadding,
    content: @Composable () -> Unit,
) {
    SegmentedListItem(
        shapes = shapes,
        modifier = modifier,
        enabled = enabled,
        leadingContent = leadingContent,
        trailingContent = trailingContent,
        overlineContent = overlineContent,
        supportingContent = supportingContent,
        verticalAlignment = verticalAlignment,
        colors = colors,
        elevation = elevation,
        contentPadding = contentPadding,
        content = content,
    )
}

/**
 * Interactive clickable wrapper around Material 3 `1.6.0-alpha03` [SegmentedListItem].
 * Automatically resolves single/first/middle/last rounded shapes via
 * [ListItemDefaults.segmentedShapes] for the given [index] and [count].
 */
@Composable
fun ExpressiveSegmentedListItem(
    index: Int,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    overlineContent: @Composable (() -> Unit)? = null,
    supportingContent: @Composable (() -> Unit)? = null,
    verticalAlignment: Alignment.Vertical = ListItemDefaults.verticalAlignment(),
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    shapes: ListItemShapes = ListItemDefaults.segmentedShapes(index = index, count = count),
    colors: ListItemColors = ListItemDefaults.segmentedColors(),
    elevation: ListItemElevation = ListItemDefaults.elevation(),
    contentPadding: PaddingValues = ListItemDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable () -> Unit,
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        modifier = modifier,
        enabled = enabled,
        leadingContent = leadingContent,
        trailingContent = trailingContent,
        overlineContent = overlineContent,
        supportingContent = supportingContent,
        verticalAlignment = verticalAlignment,
        onLongClick = onLongClick,
        onLongClickLabel = onLongClickLabel,
        colors = colors,
        elevation = elevation,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content,
    )
}

@Composable
private fun SegmentedListPreviewFixture() {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            repeat(3) { idx ->
                ExpressiveSegmentedListItem(
                    index = idx,
                    count = 3,
                    onClick = {},
                    trailingContent = {
                        ExpressiveSwitch(checked = idx == 0, onCheckedChange = {})
                    },
                    content = { Text("Item ${idx + 1}") },
                )
            }
        }
    }
}

@Preview(name = "SegmentedListItem — Light", showBackground = true)
@Composable
private fun ExpressiveSegmentedListItemLightPreview() {
    SoundMeterTheme(darkTheme = false) {
        SegmentedListPreviewFixture()
    }
}

@Preview(
    name = "SegmentedListItem — Dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    showBackground = true,
)
@Composable
private fun ExpressiveSegmentedListItemDarkPreview() {
    SoundMeterTheme(darkTheme = true) {
        SegmentedListPreviewFixture()
    }
}

@Preview(name = "SegmentedListItem — Arabic RTL", locale = "ar", showBackground = true)
@Composable
private fun ExpressiveSegmentedListItemRtlPreview() {
    SoundMeterTheme(darkTheme = false) {
        SegmentedListPreviewFixture()
    }
}
