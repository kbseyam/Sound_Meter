package com.kbseyam.soundmeter.feature.settings.ui

import android.content.res.Configuration
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollFieldDefaults
import androidx.compose.material3.ScrollFieldState
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberScrollFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kbseyam.soundmeter.R
import com.kbseyam.soundmeter.core.settings.AppSettings
import com.kbseyam.soundmeter.core.settings.GraphDuration
import com.kbseyam.soundmeter.core.settings.ResponseMode
import com.kbseyam.soundmeter.core.settings.ThemeMode
import com.kbseyam.soundmeter.core.ui.components.ExpressiveChoiceButtonGroup
import com.kbseyam.soundmeter.core.ui.components.ExpressiveScrollField
import com.kbseyam.soundmeter.core.ui.components.ExpressiveSegmentedListItem
import com.kbseyam.soundmeter.core.ui.components.ExpressiveSwitch
import com.kbseyam.soundmeter.core.ui.components.ExpressiveTooltipBox
import com.kbseyam.soundmeter.core.ui.components.ExpressiveTooltipPosition
import com.kbseyam.soundmeter.core.ui.theme.SoundMeterTheme
import com.kbseyam.soundmeter.core.ui.theme.withTabularFigures
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

private val SETTINGS_MAX_CONTENT_WIDTH = 640.dp
private val SCROLL_FIELD_WIDTH = 152.dp
private val SEGMENTED_ITEM_GAP = 2.dp
private val THEME_MODE_ORDER = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK)

/**
 * Coordinates a [ScrollFieldState] with an external persisted index (`DataStore`) without
 * feedback loops, stale echoes, or interrupted user flings.
 */
@Stable
private class SyncedScrollFieldController(
    val state: ScrollFieldState,
    private val launchAnimation: (targetIndex: Int) -> Unit,
    private val markUserEmitted: (index: Int) -> Unit,
    private val clearUserEmitted: () -> Unit,
    val isProgrammaticScroll: () -> Boolean,
) {
    fun onOptionSettled(index: Int, externalIndex: Int, onCommit: (Int) -> Unit) {
        if (isProgrammaticScroll()) return
        if (index != externalIndex) {
            markUserEmitted(index)
            onCommit(index)
        }
    }

    fun animateToExternalIndex(targetIndex: Int) {
        clearUserEmitted()
        launchAnimation(targetIndex)
    }
}

@Composable
private fun rememberSyncedScrollFieldController(
    itemCount: Int,
    externalIndex: Int,
    onOptionSettled: (Int) -> Unit,
): SyncedScrollFieldController {
    val safeInitialIndex = externalIndex.coerceIn(0, (itemCount - 1).coerceAtLeast(0))
    val state = rememberScrollFieldState(itemCount = itemCount, index = safeInitialIndex)
    val coroutineScope = rememberCoroutineScope()

    val currentExternalIndex by rememberUpdatedState(externalIndex.coerceIn(0, (itemCount - 1).coerceAtLeast(0)))
    val currentOnOptionSettled by rememberUpdatedState(onOptionSettled)

    var isProgrammaticScroll by remember(state) { mutableStateOf(false) }
    var lastEmittedIndex by remember(state) { mutableStateOf<Int?>(null) }
    var activeAnimationJob by remember(state) { mutableStateOf<Job?>(null) }

    val controller = remember(state, coroutineScope) {
        SyncedScrollFieldController(
            state = state,
            launchAnimation = { targetIndex ->
                val coercedTarget = targetIndex.coerceIn(0, (state.itemCount - 1).coerceAtLeast(0))
                if (state.selectedOption != coercedTarget || state.targetOption != coercedTarget) {
                    activeAnimationJob?.cancel()
                    activeAnimationJob = coroutineScope.launch {
                        isProgrammaticScroll = true
                        try {
                            state.animateScrollToOption(coercedTarget)
                        } finally {
                            isProgrammaticScroll = false
                        }
                    }
                }
            },
            markUserEmitted = { index -> lastEmittedIndex = index },
            clearUserEmitted = { lastEmittedIndex = null },
            isProgrammaticScroll = { isProgrammaticScroll },
        )
    }

    // Wheel -> DataStore: emit only when user scrolling settles on a new index.
    LaunchedEffect(state) {
        snapshotFlow {
            if (state.isScrollInProgress) null else state.selectedOption
        }
            .filterNotNull()
            .distinctUntilChanged()
            .collect { settledIndex ->
                controller.onOptionSettled(
                    index = settledIndex,
                    externalIndex = currentExternalIndex,
                    onCommit = currentOnOptionSettled,
                )
            }
    }

    // DataStore / Reset -> Wheel: animate only when external state diverges from both
    // current selection and any pending user emission, and never interrupt an active fling.
    LaunchedEffect(safeInitialIndex, state) {
        if (state.selectedOption == safeInitialIndex) {
            lastEmittedIndex = null
            return@LaunchedEffect
        }
        if (lastEmittedIndex == safeInitialIndex) {
            lastEmittedIndex = null
            return@LaunchedEffect
        }
        // Ignore stale DataStore echoes while a newer wheel emission is still being persisted.
        if (lastEmittedIndex != null) {
            return@LaunchedEffect
        }
        if (!state.isScrollInProgress && state.targetOption != safeInitialIndex) {
            controller.animateToExternalIndex(safeInitialIndex)
        }
    }

    return controller
}

/**
 * Full Material 3 Expressive Settings screen for Sound Meter.
 *
 * - Collapsing [LargeFlexibleTopAppBar] with auto-mirrored back arrow calling Nav 3 pop.
 * - Single edge-to-edge inset application via `LazyColumn`'s `contentPadding` +
 *   `consumeWindowInsets` so cards glide cleanly under system bars.
 * - Centered max-width (`640.dp`) layout adapting gracefully to landscape/foldables/tablets.
 * - Three grouped `SegmentedListItem` cards:
 *   1. Measurement & Calibration (`Fast / Slow`, `ScrollField` calibration, Reset to `0 dB`, helper note)
 *   2. Display & Graph (`ScrollField` graph duration, `Integer / Decimal`, `Keep screen on` switch)
 *   3. Appearance (`System / Light / Dark` with icons + text; always-on Dynamic Color)
 * - Completely decoupled from `feature/meter`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onBack: () -> Unit,
    onResponseModeSelected: (ResponseMode) -> Unit,
    onCalibrationOffsetChanged: (Float) -> Unit,
    onResetCalibration: () -> Unit,
    onGraphDurationSelected: (GraphDuration) -> Unit,
    onShowDecimalChanged: (Boolean) -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onKeepScreenOnChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val scrollState = rememberScrollState()
    val formatter = rememberSettingsFormatter()
    val haptics = LocalHapticFeedback.current
    val layoutDirection = LocalLayoutDirection.current
    val resources = LocalResources.current

    val unitDb = stringResource(R.string.unit_db)
    val zeroCalibrationLabel = remember(formatter, uiState.calibrationStepDb, unitDb) {
        formatter.formatCalibrationWithUnit(0f, uiState.calibrationStepDb, unitDb)
    }

    val calibrationOptions = remember(
        uiState.minCalibrationOffsetDb,
        uiState.maxCalibrationOffsetDb,
        uiState.calibrationStepDb,
    ) {
        buildCalibrationOptions(
            minOffsetDb = uiState.minCalibrationOffsetDb,
            maxOffsetDb = uiState.maxCalibrationOffsetDb,
            stepDb = uiState.calibrationStepDb,
        )
    }
    val calibrationZeroIndex = remember(calibrationOptions) {
        findClosestOptionIndex(calibrationOptions, 0f)
    }
    val calibrationSelectedIndex = remember(calibrationOptions, uiState.settings.calibrationOffsetDb) {
        findClosestOptionIndex(calibrationOptions, uiState.settings.calibrationOffsetDb)
    }
    val onCalibrationOptionSettled = remember(calibrationOptions, onCalibrationOffsetChanged) {
        { index: Int ->
            val target = calibrationOptions.getOrNull(index)
            if (target != null) {
                onCalibrationOffsetChanged(target)
            }
        }
    }
    val calibrationController = rememberSyncedScrollFieldController(
        itemCount = calibrationOptions.size,
        externalIndex = calibrationSelectedIndex,
        onOptionSettled = onCalibrationOptionSettled,
    )

    val durationOptions = uiState.graphDurationOptions
    val durationSelectedIndex = remember(durationOptions, uiState.settings.graphDuration) {
        durationOptions.indexOf(uiState.settings.graphDuration).coerceAtLeast(0)
    }
    val onDurationOptionSettled = remember(durationOptions, onGraphDurationSelected) {
        { index: Int ->
            val target = durationOptions.getOrNull(index)
            if (target != null) {
                onGraphDurationSelected(target)
            }
        }
    }
    val durationController = rememberSyncedScrollFieldController(
        itemCount = durationOptions.size,
        externalIndex = durationSelectedIndex,
        onOptionSettled = onDurationOptionSettled,
    )

    val onResetCalibrationClick = remember(
        haptics,
        calibrationController,
        calibrationZeroIndex,
        onResetCalibration,
    ) {
        {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            calibrationController.animateToExternalIndex(calibrationZeroIndex)
            onResetCalibration()
        }
    }

    val onResponseModeSelectedWithHaptic = remember(
        haptics,
        uiState.settings.responseMode,
        onResponseModeSelected,
    ) {
        { mode: ResponseMode ->
            if (mode != uiState.settings.responseMode) {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onResponseModeSelected(mode)
            }
        }
    }

    val onShowDecimalChangedWithHaptic = remember(
        haptics,
        uiState.settings.showDecimal,
        onShowDecimalChanged,
    ) {
        { showDecimal: Boolean ->
            if (showDecimal != uiState.settings.showDecimal) {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onShowDecimalChanged(showDecimal)
            }
        }
    }

    val onThemeModeSelectedWithHaptic = remember(
        haptics,
        uiState.settings.themeMode,
        onThemeModeSelected,
    ) {
        { mode: ThemeMode ->
            if (mode != uiState.settings.themeMode) {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onThemeModeSelected(mode)
            }
        }
    }

    val onToggleKeepScreenOn = remember(haptics, onKeepScreenOnChanged) {
        { enabled: Boolean ->
            haptics.performHapticFeedback(
                if (enabled) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
            )
            onKeepScreenOnChanged(enabled)
        }
    }

    val minCalibrationLabel = remember(formatter, uiState.minCalibrationOffsetDb, uiState.calibrationStepDb, unitDb) {
        formatter.formatCalibrationWithUnit(uiState.minCalibrationOffsetDb, uiState.calibrationStepDb, unitDb)
    }
    val maxCalibrationLabel = remember(formatter, uiState.maxCalibrationOffsetDb, uiState.calibrationStepDb, unitDb) {
        formatter.formatCalibrationWithUnit(uiState.maxCalibrationOffsetDb, uiState.calibrationStepDb, unitDb)
    }
    val calibrationWheelCd = stringResource(
        R.string.cd_calibration_scroll_field,
        minCalibrationLabel,
        maxCalibrationLabel,
    )

    val minDurationSec = durationOptions.firstOrNull()?.seconds ?: GraphDuration.SECONDS_15.seconds
    val maxDurationSec = durationOptions.lastOrNull()?.seconds ?: GraphDuration.SECONDS_60.seconds
    val minDurationCd = remember(resources, formatter, minDurationSec) {
        resources.getQuantityString(
            R.plurals.settings_graph_duration_seconds_cd,
            minDurationSec,
            formatter.formatInt(minDurationSec),
        )
    }
    val maxDurationCd = remember(resources, formatter, maxDurationSec) {
        resources.getQuantityString(
            R.plurals.settings_graph_duration_seconds_cd,
            maxDurationSec,
            formatter.formatInt(maxDurationSec),
        )
    }
    val durationWheelCd = stringResource(
        R.string.cd_graph_duration_scroll_field,
        minDurationCd,
        maxDurationCd,
    )

    val scaffoldInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    val backLabel = stringResource(R.string.cd_back)
                    ExpressiveTooltipBox(
                        tooltipText = backLabel,
                        anchorPosition = ExpressiveTooltipPosition.Below,
                    ) {
                        IconButton(
                            onClick = onBack,
                            shapes = IconButtonDefaults.shapes(),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_arrow_back_24),
                                contentDescription = backLabel,
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = scaffoldInsets,
    ) { innerPadding ->
        val contentPadding = PaddingValues(
            start = innerPadding.calculateStartPadding(layoutDirection) + 16.dp,
            top = innerPadding.calculateTopPadding() + 8.dp,
            end = innerPadding.calculateEndPadding(layoutDirection) + 16.dp,
            bottom = innerPadding.calculateBottomPadding() + 28.dp,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding)
                .verticalScroll(scrollState)
                .padding(contentPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            SettingsSection(
                title = stringResource(R.string.settings_section_measurement),
                modifier = Modifier
                    .widthIn(max = SETTINGS_MAX_CONTENT_WIDTH)
                    .fillMaxWidth(),
            ) {
                MeasurementAndCalibrationGroup(
                    responseMode = uiState.settings.responseMode,
                    onResponseModeSelected = onResponseModeSelectedWithHaptic,
                    calibrationOptions = calibrationOptions,
                    calibrationStepDb = uiState.calibrationStepDb,
                    calibrationController = calibrationController,
                    zeroCalibrationLabel = zeroCalibrationLabel,
                    unitDb = unitDb,
                    calibrationWheelCd = calibrationWheelCd,
                    isCalibrationAtZero = uiState.isCalibrationAtZero,
                    onResetCalibration = onResetCalibrationClick,
                    formatter = formatter,
                )
            }

            SettingsSection(
                title = stringResource(R.string.settings_section_display),
                modifier = Modifier
                    .widthIn(max = SETTINGS_MAX_CONTENT_WIDTH)
                    .fillMaxWidth(),
            ) {
                DisplayAndGraphGroup(
                    durationOptions = durationOptions,
                    durationController = durationController,
                    durationWheelCd = durationWheelCd,
                    showDecimal = uiState.settings.showDecimal,
                    onShowDecimalChanged = onShowDecimalChangedWithHaptic,
                    keepScreenOn = uiState.settings.keepScreenOn,
                    onToggleKeepScreenOn = onToggleKeepScreenOn,
                    formatter = formatter,
                )
            }

            SettingsSection(
                title = stringResource(R.string.settings_section_appearance),
                modifier = Modifier
                    .widthIn(max = SETTINGS_MAX_CONTENT_WIDTH)
                    .fillMaxWidth(),
            ) {
                AppearanceGroup(
                    themeMode = uiState.settings.themeMode,
                    onThemeModeSelected = onThemeModeSelectedWithHaptic,
                )
            }
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmallEmphasized,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(horizontal = 8.dp)
                .semantics { heading() },
        )
        Column(verticalArrangement = Arrangement.spacedBy(SEGMENTED_ITEM_GAP)) {
            content()
        }
    }
}

@Composable
private fun SettingsOptionHeader(
    title: String,
    supporting: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
        )
        if (supporting != null) {
            Text(
                text = supporting,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingsScrollField(
    controller: SyncedScrollFieldController,
    contentDescription: String,
    fieldAccessibilityDescription: (index: Int) -> String,
    labelForIndex: @Composable (index: Int) -> String,
    modifier: Modifier = Modifier,
    forceLtr: Boolean = false,
) {
    val scrollFieldColors = ScrollFieldDefaults.colors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        ExpressiveScrollField(
            state = controller.state,
            contentDescription = contentDescription,
            fieldAccessibilityDescription = fieldAccessibilityDescription,
            modifier = Modifier
                .width(SCROLL_FIELD_WIDTH)
                .height(ScrollFieldDefaults.ScrollFieldHeight),
            colors = scrollFieldColors,
            selectionAnimationSpec = ScrollFieldDefaults.selectionAnimationSpec,
            flingBehavior = ScrollFieldDefaults.flingBehavior(state = controller.state),
            enableSelectionHaptics = !controller.isProgrammaticScroll(),
            field = { index, selected, _ ->
                val textContent: @Composable () -> Unit = {
                    Text(
                        text = labelForIndex(index),
                        style = (if (selected) {
                            MaterialTheme.typography.headlineSmallEmphasized
                        } else {
                            MaterialTheme.typography.titleMedium
                        }).withTabularFigures(),
                        color = if (selected) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (forceLtr) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        textContent()
                    }
                } else {
                    textContent()
                }
            },
        )
    }
}

@Composable
private fun MeasurementAndCalibrationGroup(
    responseMode: ResponseMode,
    onResponseModeSelected: (ResponseMode) -> Unit,
    calibrationOptions: List<Float>,
    calibrationStepDb: Float,
    calibrationController: SyncedScrollFieldController,
    zeroCalibrationLabel: String,
    unitDb: String,
    calibrationWheelCd: String,
    isCalibrationAtZero: Boolean,
    onResetCalibration: () -> Unit,
    formatter: SettingsFormatter,
) {
    val resources = LocalResources.current
    val responseModes = remember { ResponseMode.entries }
    val selectedResponseIndex = responseModes.indexOf(responseMode).coerceAtLeast(0)
    val onResponseIndexSelected = remember(responseModes, onResponseModeSelected) {
        { index: Int ->
            val mode = responseModes.getOrNull(index)
            if (mode != null) onResponseModeSelected(mode)
        }
    }
    val itemColors = ListItemDefaults.segmentedColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    )

    // 1. Response mode (Fast / Slow)
    ExpressiveSegmentedListItem(
        index = 0,
        count = 2,
        colors = itemColors,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsOptionHeader(
                title = stringResource(R.string.settings_response_mode_title),
                supporting = stringResource(R.string.settings_response_mode_supporting),
            )
            ExpressiveChoiceButtonGroup(
                items = responseModes,
                selectedIndex = selectedResponseIndex,
                onItemSelected = onResponseIndexSelected,
                modifier = Modifier.fillMaxWidth(),
                label = { mode, _ ->
                    val labelRes = when (mode) {
                        ResponseMode.FAST -> R.string.mode_fast
                        ResponseMode.SLOW -> R.string.mode_slow
                    }
                    Text(
                        text = stringResource(labelRes),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
    }

    // 2. Calibration offset (ScrollField + Reset to 0 dB + helper note)
    val resetButtonCd = stringResource(R.string.cd_calibration_reset, zeroCalibrationLabel)
    val fieldDescriptionProvider = remember(calibrationOptions, calibrationStepDb, unitDb, formatter, resources) {
        { index: Int ->
            val offset = calibrationOptions.getOrNull(index) ?: 0f
            val formatted = formatter.formatCalibrationWithUnit(offset, calibrationStepDb, unitDb)
            resources.getString(R.string.cd_calibration_option, formatted)
        }
    }

    ExpressiveSegmentedListItem(
        index = 1,
        count = 2,
        colors = itemColors,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_calibration_title),
                style = MaterialTheme.typography.titleMedium,
            )

            SettingsScrollField(
                controller = calibrationController,
                contentDescription = calibrationWheelCd,
                fieldAccessibilityDescription = fieldDescriptionProvider,
                forceLtr = true,
                labelForIndex = { index ->
                    val offset = calibrationOptions.getOrNull(index) ?: 0f
                    formatter.formatCalibrationWithUnit(offset, calibrationStepDb, unitDb)
                },
            )

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                FilledTonalButton(
                    onClick = onResetCalibration,
                    shapes = ButtonDefaults.shapes(),
                    enabled = !isCalibrationAtZero,
                    modifier = Modifier.semantics { contentDescription = resetButtonCd },
                ) {
                    Text(
                        text = stringResource(R.string.settings_calibration_reset, zeroCalibrationLabel),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Text(
                text = stringResource(R.string.settings_calibration_helper),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DisplayAndGraphGroup(
    durationOptions: List<GraphDuration>,
    durationController: SyncedScrollFieldController,
    durationWheelCd: String,
    showDecimal: Boolean,
    onShowDecimalChanged: (Boolean) -> Unit,
    keepScreenOn: Boolean,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    formatter: SettingsFormatter,
) {
    val resources = LocalResources.current
    val motionScheme = MaterialTheme.motionScheme
    val itemColors = ListItemDefaults.segmentedColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    )
    val durationA11yProvider = remember(durationOptions, formatter, resources) {
        { index: Int ->
            val seconds = durationOptions.getOrNull(index)?.seconds ?: GraphDuration.DEFAULT.seconds
            resources.getQuantityString(
                R.plurals.settings_graph_duration_seconds_cd,
                seconds,
                formatter.formatInt(seconds),
            )
        }
    }

    // 1. Graph duration (ScrollField)
    ExpressiveSegmentedListItem(
        index = 0,
        count = 3,
        colors = itemColors,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsOptionHeader(
                title = stringResource(R.string.settings_graph_duration_title),
                supporting = stringResource(R.string.settings_graph_duration_supporting),
            )
            SettingsScrollField(
                controller = durationController,
                contentDescription = durationWheelCd,
                fieldAccessibilityDescription = durationA11yProvider,
                labelForIndex = { index ->
                    val seconds = durationOptions.getOrNull(index)?.seconds ?: GraphDuration.DEFAULT.seconds
                    val formatted = formatter.formatInt(seconds)
                    stringResource(R.string.settings_graph_duration_option, formatted)
                },
            )
        }
    }

    // 2. Readout format (Integer / Decimal)
    val formatOptions = remember { listOf(false, true) }
    val selectedFormatIndex = if (showDecimal) 1 else 0
    val onFormatSelected = remember(onShowDecimalChanged) {
        { index: Int -> onShowDecimalChanged(index == 1) }
    }
    ExpressiveSegmentedListItem(
        index = 1,
        count = 3,
        colors = itemColors,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsOptionHeader(
                title = stringResource(R.string.settings_readout_format_title),
                supporting = stringResource(R.string.settings_readout_format_supporting),
            )
            ExpressiveChoiceButtonGroup(
                items = formatOptions,
                selectedIndex = selectedFormatIndex,
                onItemSelected = onFormatSelected,
                modifier = Modifier.fillMaxWidth(),
                label = { decimal, _ ->
                    Text(
                        text = stringResource(
                            if (decimal) R.string.settings_readout_decimal else R.string.settings_readout_integer,
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
    }

    // 3. Keep screen on (Switch with thumb dragging preserved and morphing check icon)
    ExpressiveSegmentedListItem(
        index = 2,
        count = 3,
        onClick = { onToggleKeepScreenOn(!keepScreenOn) },
        colors = itemColors,
        supportingContent = {
            Text(
                text = stringResource(R.string.settings_keep_screen_on_supporting),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = {
            ExpressiveSwitch(
                checked = keepScreenOn,
                onCheckedChange = onToggleKeepScreenOn,
                thumbContent = {
                    AnimatedContent(
                        targetState = keepScreenOn,
                        transitionSpec = {
                            (fadeIn(motionScheme.fastEffectsSpec()) +
                                scaleIn(
                                    initialScale = 0.6f,
                                    animationSpec = motionScheme.fastSpatialSpec(),
                                )) togetherWith (
                                fadeOut(motionScheme.fastEffectsSpec()) +
                                    scaleOut(
                                        targetScale = 0.6f,
                                        animationSpec = motionScheme.fastSpatialSpec(),
                                    )
                                )
                        },
                        label = "keep_screen_on_thumb_icon",
                    ) { checked ->
                        if (checked) {
                            Icon(
                                painter = painterResource(R.drawable.ic_check_24),
                                contentDescription = null,
                                modifier = Modifier.size(SwitchDefaults.IconSize),
                            )
                        } else {
                            Spacer(modifier = Modifier.size(SwitchDefaults.IconSize))
                        }
                    }
                },
            )
        },
    ) {
        Text(
            text = stringResource(R.string.settings_keep_screen_on_title),
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun AppearanceGroup(
    themeMode: ThemeMode,
    onThemeModeSelected: (ThemeMode) -> Unit,
) {
    val selectedThemeIndex = THEME_MODE_ORDER.indexOf(themeMode).coerceAtLeast(0)
    val onThemeIndexSelected = remember(onThemeModeSelected) {
        { index: Int ->
            val mode = THEME_MODE_ORDER.getOrNull(index)
            if (mode != null) onThemeModeSelected(mode)
        }
    }
    val itemColors = ListItemDefaults.segmentedColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    )

    ExpressiveSegmentedListItem(
        index = 0,
        count = 1,
        colors = itemColors,
    ) {
        ExpressiveChoiceButtonGroup(
            items = THEME_MODE_ORDER,
            selectedIndex = selectedThemeIndex,
            onItemSelected = onThemeIndexSelected,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            buttonModifier = Modifier.heightIn(min = 64.dp),
            label = { mode, _ ->
                val iconRes = when (mode) {
                    ThemeMode.SYSTEM -> R.drawable.ic_brightness_auto_24
                    ThemeMode.LIGHT -> R.drawable.ic_light_mode_24
                    ThemeMode.DARK -> R.drawable.ic_dark_mode_24
                }
                val labelRes = when (mode) {
                    ThemeMode.SYSTEM -> R.string.settings_theme_system
                    ThemeMode.LIGHT -> R.string.settings_theme_light
                    ThemeMode.DARK -> R.string.settings_theme_dark
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
        )
    }
}

@Composable
private fun SettingsPreviewContent(uiState: SettingsUiState) {
    SettingsScreen(
        uiState = uiState,
        onBack = {},
        onResponseModeSelected = {},
        onCalibrationOffsetChanged = {},
        onResetCalibration = {},
        onGraphDurationSelected = {},
        onShowDecimalChanged = {},
        onThemeModeSelected = {},
        onKeepScreenOnChanged = {},
    )
}

@Preview(name = "Settings — Light (Zero Calibration)", showBackground = true)
@Composable
private fun SettingsScreenLightZeroPreview() {
    SoundMeterTheme(darkTheme = false) {
        SettingsPreviewContent(
            uiState = SettingsUiState(
                settings = AppSettings(
                    responseMode = ResponseMode.FAST,
                    calibrationOffsetDb = 0f,
                    graphDuration = GraphDuration.SECONDS_30,
                    showDecimal = false,
                    themeMode = ThemeMode.LIGHT,
                    keepScreenOn = false,
                ),
            ),
        )
    }
}

@Preview(name = "Settings — Light (Non-Zero Calibration)", showBackground = true)
@Composable
private fun SettingsScreenLightNonZeroPreview() {
    SoundMeterTheme(darkTheme = false) {
        SettingsPreviewContent(
            uiState = SettingsUiState(
                settings = AppSettings(
                    responseMode = ResponseMode.SLOW,
                    calibrationOffsetDb = 4f,
                    graphDuration = GraphDuration.SECONDS_60,
                    showDecimal = true,
                    themeMode = ThemeMode.SYSTEM,
                    keepScreenOn = true,
                ),
            ),
        )
    }
}

@Preview(
    name = "Settings — Dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    showBackground = true,
)
@Composable
private fun SettingsScreenDarkPreview() {
    SoundMeterTheme(darkTheme = true) {
        SettingsPreviewContent(
            uiState = SettingsUiState(
                settings = AppSettings(
                    responseMode = ResponseMode.FAST,
                    calibrationOffsetDb = -3f,
                    graphDuration = GraphDuration.SECONDS_30,
                    showDecimal = true,
                    themeMode = ThemeMode.DARK,
                    keepScreenOn = true,
                ),
            ),
        )
    }
}

@Preview(name = "Settings — Arabic RTL", locale = "ar", showBackground = true)
@Composable
private fun SettingsScreenArabicRtlPreview() {
    SoundMeterTheme(darkTheme = false) {
        SettingsPreviewContent(
            uiState = SettingsUiState(
                settings = AppSettings(
                    responseMode = ResponseMode.FAST,
                    calibrationOffsetDb = -3f,
                    graphDuration = GraphDuration.SECONDS_60,
                    showDecimal = true,
                    themeMode = ThemeMode.SYSTEM,
                    keepScreenOn = true,
                ),
            ),
        )
    }
}

@Preview(
    name = "Settings — Landscape Wide",
    device = "spec:width=840dp,height=420dp,dpi=420",
    showBackground = true,
)
@Composable
private fun SettingsScreenLandscapePreview() {
    SoundMeterTheme(darkTheme = false) {
        SettingsPreviewContent(
            uiState = SettingsUiState(
                settings = AppSettings(
                    responseMode = ResponseMode.SLOW,
                    calibrationOffsetDb = 2f,
                    graphDuration = GraphDuration.SECONDS_30,
                    showDecimal = false,
                    themeMode = ThemeMode.LIGHT,
                    keepScreenOn = false,
                ),
            ),
        )
    }
}

@Preview(
    name = "Settings — Compact 360dp EN (1.3x)",
    showBackground = true,
    widthDp = 360,
    heightDp = 1500,
    fontScale = 1.3f,
)
@Composable
private fun SettingsScreenCompactEnPreview() {
    SoundMeterTheme(darkTheme = false) {
        SettingsPreviewContent(
            uiState = SettingsUiState(
                settings = AppSettings(
                    responseMode = ResponseMode.FAST,
                    calibrationOffsetDb = -20f,
                    graphDuration = GraphDuration.SECONDS_60,
                    showDecimal = true,
                    themeMode = ThemeMode.SYSTEM,
                    keepScreenOn = true,
                ),
            ),
        )
    }
}

@Preview(
    name = "Settings — Compact 360dp AR (1.3x)",
    locale = "ar",
    showBackground = true,
    widthDp = 360,
    heightDp = 1500,
    fontScale = 1.3f,
)
@Composable
private fun SettingsScreenCompactArPreview() {
    SoundMeterTheme(darkTheme = false) {
        SettingsPreviewContent(
            uiState = SettingsUiState(
                settings = AppSettings(
                    responseMode = ResponseMode.FAST,
                    calibrationOffsetDb = -20f,
                    graphDuration = GraphDuration.SECONDS_60,
                    showDecimal = true,
                    themeMode = ThemeMode.SYSTEM,
                    keepScreenOn = true,
                ),
            ),
        )
    }
}
