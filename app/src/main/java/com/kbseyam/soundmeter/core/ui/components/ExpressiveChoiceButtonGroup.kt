package com.kbseyam.soundmeter.core.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ButtonGroupMenuState
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonColors
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kbseyam.soundmeter.R
import com.kbseyam.soundmeter.core.ui.theme.SoundMeterTheme

/**
 * Single-select connected choice group built on Material 3 `1.6.0-alpha03` [ButtonGroup]
 * and [ToggleButton] with [androidx.compose.material3.ButtonGroupScope.animateWidth].
 *
 * Isolates `@OptIn(ExperimentalMaterial3ExpressiveApi::class)` when forwarding the optional
 * native [icon] slot to [ToggleButton].
 *
 * Suitable for small bounded option sets such as `Fast / Slow`, `Integer / Decimal`,
 * and `System / Dark / Light`.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun <T> ExpressiveChoiceButtonGroup(
    items: List<T>,
    selectedIndex: Int,
    onItemSelected: (Int) -> Unit,
    label: @Composable (item: T, selected: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    icon: (@Composable (item: T, selected: Boolean) -> Unit)? = null,
    enabled: Boolean = true,
    buttonSize: ToggleButtonSize = ToggleButtonDefaults.size,
    colors: ToggleButtonColors = ToggleButtonDefaults.colors(),
    contentPadding: PaddingValues? = null,
    buttonModifier: Modifier = Modifier,
    expandedRatio: Float = ButtonGroupDefaults.ExpandedRatio,
    overflowIndicator: @Composable (ButtonGroupMenuState) -> Unit = { menuState ->
        ButtonGroupDefaults.OverflowIndicator(menuState = menuState)
    },
) {
    val interactionSources = remember(items.size) { List(items.size) { MutableInteractionSource() } }

    ButtonGroup(
        overflowIndicator = overflowIndicator,
        modifier = modifier,
        expandedRatio = expandedRatio,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, item ->
            val selected = index == selectedIndex
            val interactionSource = interactionSources[index]
            val itemIcon: (@Composable () -> Unit)? = icon?.let { iconContent ->
                { iconContent(item, selected) }
            }
            customItem(
                buttonGroupContent = {
                    val shapes = when {
                        items.size == 1 -> ToggleButtonDefaults.shapesFor(buttonSize)
                        index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        index == items.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    }
                    ToggleButton(
                        checked = selected,
                        onCheckedChange = { checked -> if (checked) onItemSelected(index) },
                        modifier = Modifier
                            .weight(1f)
                            .animateWidth(interactionSource)
                            .then(buttonModifier)
                            .semantics { role = Role.RadioButton },
                        buttonSize = buttonSize,
                        enabled = enabled,
                        icon = itemIcon,
                        shapes = shapes,
                        colors = colors,
                        contentPadding = contentPadding ?: ToggleButtonDefaults.contentPaddingFor(
                            buttonSize = buttonSize,
                            hasStartIcon = itemIcon != null,
                        ),
                        interactionSource = interactionSource,
                    ) {
                        label(item, selected)
                    }
                },
                menuContent = { menuState ->
                    DropdownMenuItem(
                        text = { label(item, selected) },
                        onClick = {
                            onItemSelected(index)
                            menuState.dismiss()
                        },
                        leadingIcon = when {
                            selected -> {
                                {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_check_24),
                                        contentDescription = null,
                                    )
                                }
                            }
                            itemIcon != null -> itemIcon
                            else -> null
                        },
                        enabled = enabled,
                    )
                },
            )
        }
    }
}

@Composable
private fun ChoiceButtonGroupPreviewFixture() {
    val options = remember { listOf("A", "B", "C") }
    var selected by remember { mutableIntStateOf(0) }
    Surface(color = MaterialTheme.colorScheme.surface) {
        ExpressiveChoiceButtonGroup(
            items = options,
            selectedIndex = selected,
            onItemSelected = { selected = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            label = { item, _ ->
                Text(text = item, maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
        )
    }
}

@Preview(name = "ChoiceButtonGroup — Light", showBackground = true)
@Composable
private fun ExpressiveChoiceButtonGroupLightPreview() {
    SoundMeterTheme(darkTheme = false) {
        ChoiceButtonGroupPreviewFixture()
    }
}

@Preview(
    name = "ChoiceButtonGroup — Dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    showBackground = true,
)
@Composable
private fun ExpressiveChoiceButtonGroupDarkPreview() {
    SoundMeterTheme(darkTheme = true) {
        ChoiceButtonGroupPreviewFixture()
    }
}

@Preview(name = "ChoiceButtonGroup — Arabic RTL", locale = "ar", showBackground = true)
@Composable
private fun ExpressiveChoiceButtonGroupRtlPreview() {
    SoundMeterTheme(darkTheme = false) {
        ChoiceButtonGroupPreviewFixture()
    }
}
