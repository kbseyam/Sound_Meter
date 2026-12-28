package com.kbseyam.soundmeter.feature.meter.ui

import android.content.res.Configuration
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kbseyam.soundmeter.R
import com.kbseyam.soundmeter.core.audio.AudioErrorReason
import com.kbseyam.soundmeter.core.audio.AudioSessionStatus
import com.kbseyam.soundmeter.core.audio.AutoPauseReason
import com.kbseyam.soundmeter.core.audio.MeterSnapshot
import com.kbseyam.soundmeter.core.settings.GraphDuration
import com.kbseyam.soundmeter.core.settings.ResponseMode
import com.kbseyam.soundmeter.core.ui.components.ExpressiveCompactToggleButton
import com.kbseyam.soundmeter.core.ui.components.ExpressiveFloatingToolbar
import com.kbseyam.soundmeter.core.ui.components.ExpressiveIconToggleButton
import com.kbseyam.soundmeter.core.ui.components.ExpressiveLoadingIndicator
import com.kbseyam.soundmeter.core.ui.components.ExpressiveTooltipBox
import com.kbseyam.soundmeter.core.ui.components.ExpressiveTooltipPosition
import com.kbseyam.soundmeter.core.ui.components.ExpressiveVerticalFloatingToolbar
import com.kbseyam.soundmeter.core.ui.components.expressiveHorizontalSegmentShape
import com.kbseyam.soundmeter.core.ui.components.expressiveVibrantToolbarToggleColors
import com.kbseyam.soundmeter.core.ui.theme.SoundLevelBand
import com.kbseyam.soundmeter.core.ui.theme.SoundMeterReadoutTextStyles
import com.kbseyam.soundmeter.core.ui.theme.SoundMeterTheme
import com.kbseyam.soundmeter.core.ui.theme.withTabularFigures
import com.kbseyam.soundmeter.feature.meter.domain.MicPermissionState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds

private val FLOATING_TOOLBAR_CLEARANCE = 88.dp
private val VERTICAL_TOOLBAR_CLEARANCE = 76.dp
private val WIDE_WIDTH_BREAKPOINT = 600.dp
private val SHORT_CHROME_HEIGHT_BREAKPOINT = 500.dp
private val SHORT_COLUMN_HEIGHT_BREAKPOINT = 520.dp
private val COMPACT_SCROLL_GAUGE_HEIGHT = 220.dp
private val COMPACT_SCROLL_GRAPH_HEIGHT = 168.dp
private val STARTING_OVERLAY_DELAY = 500.milliseconds

private enum class MeterOverlayKind {
    NONE,
    LOADING,
    ERROR,
}

/**
 * Primary live sound level meter screen.
 *
 * Performance guarantee:
 * - [snapshot] (~20 Hz fast path) is NEVER collected or read in `MeterScreen`'s composition body.
 *   It is forwarded directly to leaf Draw-phase `Canvas` composables and tiny mapped readout
 *   leaves so header, stats, timer, and toolbar stay completely free of per-tick recomposition.
 *
 * Edge-to-edge & adaptive guarantees:
 * - Full-bleed background draws behind status and navigation bars.
 * - Safe drawing insets are applied once directly to the top bar, leaf content/scroll padding,
 *   and floating toolbars so scrollable cards glide cleanly behind the navigation bar.
 * - Window size breakpoints read [LocalWindowInfo] directly (avoiding root subcomposition).
 * - Adapts between single-column portrait and side-by-side landscape/wide layout without
 *   `NavigationSuiteScaffold`.
 */
@Composable
fun MeterScreen(
    uiState: MeterUiState,
    snapshot: StateFlow<MeterSnapshot>,
    onTogglePause: () -> Unit,
    onReset: () -> Unit,
    onRetry: () -> Unit,
    onPermissionStateChanged: (MicPermissionState) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val permissionActions = rememberMicPermissionActions(onPermissionStateChanged)
    val formatter = rememberMeterFormatter()

    // Keep screen awake only when requested and while this screen is active.
    val view = LocalView.current
    val keepScreenOn = uiState.keepScreenOn
    DisposableEffect(view, keepScreenOn) {
        view.keepScreenOn = keepScreenOn
        onDispose {
            view.keepScreenOn = false
        }
    }

    val hasPermission = uiState.permissionState == MicPermissionState.GRANTED
    val isStarting = hasPermission && uiState.status is AudioSessionStatus.Starting
    val isRetrying = hasPermission && uiState.status is AudioSessionStatus.Retrying

    // Debounce transient Starting states (resume, auto-resume, cold start) so fast
    // AudioRecord startups never flash the loading card or top bar badge. Keep sticky
    // across Retrying -> Starting so multi-attempt retries never flicker off and back on.
    var showStartingLoading by remember { mutableStateOf(false) }
    LaunchedEffect(isStarting, isRetrying) {
        when {
            isRetrying -> showStartingLoading = true
            isStarting && !showStartingLoading -> {
                delay(STARTING_OVERLAY_DELAY)
                showStartingLoading = true
            }
            !isStarting -> showStartingLoading = false
        }
    }

    val showLoadingOverlay = isRetrying || (isStarting && showStartingLoading)
    val showErrorOverlay = hasPermission && uiState.status is AudioSessionStatus.Error
    val overlayKind = when {
        !hasPermission -> MeterOverlayKind.NONE
        showLoadingOverlay -> MeterOverlayKind.LOADING
        showErrorOverlay -> MeterOverlayKind.ERROR
        else -> MeterOverlayKind.NONE
    }
    val hasOverlay = overlayKind != MeterOverlayKind.NONE
    val canControlPlayback = hasPermission && !hasOverlay
    val canReset = !hasOverlay && (uiState.hasData || uiState.elapsedActiveMs > 0L)
    val toolbarStateDescription = stringResource(
        resolveToolbarStateRes(
            permissionState = uiState.permissionState,
            status = uiState.status,
        ),
    )

    val motionScheme = MaterialTheme.motionScheme
    val colorScheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
    val topInset = safeInsets.calculateTopPadding()
    val bottomInset = safeInsets.calculateBottomPadding()
    val startInset = safeInsets.calculateStartPadding(layoutDirection)
    val endInset = safeInsets.calculateEndPadding(layoutDirection)

    val containerSize = LocalWindowInfo.current.containerSize
    val availableWidth = (with(density) { containerSize.width.toDp() } - startInset - endInset).coerceAtLeast(0.dp)
    val availableHeight = (with(density) { containerSize.height.toDp() } - topInset - bottomInset).coerceAtLeast(0.dp)
    val isWide = availableWidth >= WIDE_WIDTH_BREAKPOINT
    val isShortChrome = availableHeight < SHORT_CHROME_HEIGHT_BREAKPOINT
    val useVerticalToolbar = isWide && isShortChrome
    val isShortCompactColumn = !isWide && availableHeight < SHORT_COLUMN_HEIGHT_BREAKPOINT
    val contentAvailableWidth = (availableWidth - 32.dp).coerceAtLeast(0.dp)
    val maxStatusBadgeWidth = (contentAvailableWidth * 0.64f).coerceIn(120.dp, 240.dp)
    val useSingleRowTopBar = isShortChrome &&
        availableWidth >= WIDE_WIDTH_BREAKPOINT * density.fontScale.coerceAtLeast(1f)
    val bottomContentPadding = bottomInset + if (useVerticalToolbar) 12.dp else FLOATING_TOOLBAR_CLEARANCE
    val contentEndPadding = endInset + 16.dp + if (useVerticalToolbar) VERTICAL_TOOLBAR_CLEARANCE else 0.dp
    val contentStartPadding = startInset + 16.dp

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colorScheme.background),
    ) {
        MeterTopBar(
            uiState = uiState,
            formatter = formatter,
            compact = isShortChrome,
            singleRow = useSingleRowTopBar,
            maxBadgeWidth = maxStatusBadgeWidth,
            showStartingBadge = showLoadingOverlay,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = startInset + 16.dp,
                    end = endInset + 16.dp,
                    top = topInset + if (isShortChrome) 6.dp else 8.dp,
                    bottom = if (isShortChrome) 6.dp else 10.dp,
                ),
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            AnimatedContent(
                targetState = hasPermission,
                transitionSpec = {
                    (fadeIn(motionScheme.defaultEffectsSpec()) +
                        scaleIn(
                            initialScale = 0.96f,
                            animationSpec = motionScheme.fastSpatialSpec(),
                        )) togetherWith fadeOut(motionScheme.fastEffectsSpec())
                },
                label = "meter_permission_switch",
                modifier = Modifier.fillMaxSize(),
            ) { granted ->
                if (!granted) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(
                                start = contentStartPadding,
                                end = contentEndPadding,
                                bottom = bottomContentPadding,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        MicPermissionCard(
                            permissionState = uiState.permissionState,
                            onGrantPermission = permissionActions.requestPermission,
                            onOpenAppSettings = permissionActions.openAppSettings,
                            compact = isShortChrome,
                        )
                    }
                } else {
                    // Keep a single MeterLiveContent mounted while permission is granted
                    // so overlays animate cleanly without tearing down/remounting Canvas.
                    Box(modifier = Modifier.fillMaxSize()) {
                        MeterLiveContent(
                            uiState = uiState,
                            snapshot = snapshot,
                            formatter = formatter,
                            isWide = isWide,
                            isShortCompactColumn = isShortCompactColumn,
                            isCompactStats = isShortChrome,
                            isDimmed = uiState.isPaused || hasOverlay,
                            contentPadding = PaddingValues(
                                start = contentStartPadding,
                                end = contentEndPadding,
                                bottom = bottomContentPadding,
                            ),
                            modifier = Modifier
                                .fillMaxSize()
                                .semantics {
                                    if (hasOverlay) {
                                        hideFromAccessibility()
                                    }
                                },
                        )

                        AnimatedContent(
                            targetState = overlayKind,
                            transitionSpec = {
                                if (targetState == MeterOverlayKind.NONE) {
                                    fadeIn(motionScheme.fastEffectsSpec()) togetherWith
                                        fadeOut(motionScheme.fastEffectsSpec())
                                } else {
                                    (fadeIn(motionScheme.defaultEffectsSpec()) +
                                        scaleIn(
                                            initialScale = 0.96f,
                                            animationSpec = motionScheme.fastSpatialSpec(),
                                        )) togetherWith fadeOut(motionScheme.fastEffectsSpec())
                                }
                            },
                            label = "meter_status_overlay",
                            modifier = Modifier.fillMaxSize(),
                        ) { overlay ->
                            when (overlay) {
                                MeterOverlayKind.NONE -> Unit

                                MeterOverlayKind.LOADING -> {
                                    val title = when (uiState.status) {
                                        is AudioSessionStatus.Retrying ->
                                            stringResource(R.string.status_retrying_title)
                                        else ->
                                            stringResource(R.string.status_starting_title)
                                    }
                                    val body = when (val status = uiState.status) {
                                        is AudioSessionStatus.Retrying -> stringResource(
                                            R.string.status_retrying_body,
                                            isolateLtr(formatter.formatInt(status.attempt)),
                                            isolateLtr(formatter.formatInt(status.maxAttempts)),
                                        )
                                        else -> stringResource(R.string.status_starting_body)
                                    }
                                    MeterStatusOverlay(
                                        startPadding = contentStartPadding + 8.dp,
                                        endPadding = contentEndPadding + 8.dp,
                                        bottomPadding = bottomContentPadding,
                                    ) {
                                        MicLoadingCard(
                                            title = title,
                                            body = body,
                                            compact = isShortChrome,
                                        )
                                    }
                                }

                                MeterOverlayKind.ERROR -> {
                                    val errorReason =
                                        (uiState.status as? AudioSessionStatus.Error)?.reason
                                            ?: AudioErrorReason.INITIALIZATION_FAILED
                                    MeterStatusOverlay(
                                        startPadding = contentStartPadding + 8.dp,
                                        endPadding = contentEndPadding + 8.dp,
                                        bottomPadding = bottomContentPadding,
                                    ) {
                                        MicErrorCard(
                                            reason = errorReason,
                                            isPermissionPermanentlyDenied =
                                                uiState.permissionState == MicPermissionState.PERMANENTLY_DENIED,
                                            onRetry = onRetry,
                                            onGrantPermission = permissionActions.resolveRevokedPermission,
                                            onOpenAppSettings = permissionActions.openAppSettings,
                                            compact = isShortChrome,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (useVerticalToolbar) {
                MeterEndToolbar(
                    isManuallyPaused = uiState.isManuallyPaused,
                    stateDescriptionText = toolbarStateDescription,
                    canControlPlayback = canControlPlayback,
                    canReset = canReset,
                    onTogglePause = onTogglePause,
                    onReset = onReset,
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(
                            end = endInset + 16.dp,
                            bottom = bottomInset + 12.dp,
                        ),
                )
            } else {
                MeterBottomToolbar(
                    isManuallyPaused = uiState.isManuallyPaused,
                    stateDescriptionText = toolbarStateDescription,
                    canControlPlayback = canControlPlayback,
                    canReset = canReset,
                    onTogglePause = onTogglePause,
                    onReset = onReset,
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(
                            start = startInset,
                            end = endInset,
                            bottom = bottomInset + 12.dp,
                        ),
                )
            }
        }
    }
}

@Composable
private fun MeterLiveContent(
    uiState: MeterUiState,
    snapshot: StateFlow<MeterSnapshot>,
    formatter: MeterFormatter,
    isWide: Boolean,
    isShortCompactColumn: Boolean,
    isCompactStats: Boolean,
    isDimmed: Boolean,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    when {
        isWide -> {
            Row(
                modifier = modifier.padding(contentPadding),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.45f)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                ) {
                    SoundLevelGauge(
                        snapshot = snapshot,
                        showDecimal = uiState.showDecimal,
                        formatter = formatter,
                        isDimmed = isDimmed,
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(max = 300.dp)
                            .fillMaxWidth(),
                    )
                    MeterStatsRow(
                        minDb = uiState.minDb,
                        avgDb = uiState.avgDb,
                        maxDb = uiState.maxDb,
                        showDecimal = uiState.showDecimal,
                        formatter = formatter,
                        isDimmed = isDimmed,
                        compact = isCompactStats,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                SoundLevelGraphCard(
                    snapshot = snapshot,
                    graphDurationSeconds = uiState.graphDuration.seconds,
                    formatter = formatter,
                    isDimmed = isDimmed,
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxHeight(),
                )
            }
        }

        isShortCompactColumn -> {
            Column(
                modifier = modifier
                    .verticalScroll(rememberScrollState())
                    .padding(contentPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SoundLevelGauge(
                    snapshot = snapshot,
                    showDecimal = uiState.showDecimal,
                    formatter = formatter,
                    isDimmed = isDimmed,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(COMPACT_SCROLL_GAUGE_HEIGHT),
                )

                MeterStatsRow(
                    minDb = uiState.minDb,
                    avgDb = uiState.avgDb,
                    maxDb = uiState.maxDb,
                    showDecimal = uiState.showDecimal,
                    formatter = formatter,
                    isDimmed = isDimmed,
                    compact = isCompactStats,
                    modifier = Modifier.fillMaxWidth(),
                )

                SoundLevelGraphCard(
                    snapshot = snapshot,
                    graphDurationSeconds = uiState.graphDuration.seconds,
                    formatter = formatter,
                    isDimmed = isDimmed,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(COMPACT_SCROLL_GRAPH_HEIGHT),
                )
            }
        }

        else -> {
            Column(
                modifier = modifier.padding(contentPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.54f),
                    contentAlignment = Alignment.Center,
                ) {
                    SoundLevelGauge(
                        snapshot = snapshot,
                        showDecimal = uiState.showDecimal,
                        formatter = formatter,
                        isDimmed = isDimmed,
                        modifier = Modifier
                            .widthIn(max = 320.dp)
                            .fillMaxSize(),
                    )
                }

                MeterStatsRow(
                    minDb = uiState.minDb,
                    avgDb = uiState.avgDb,
                    maxDb = uiState.maxDb,
                    showDecimal = uiState.showDecimal,
                    formatter = formatter,
                    isDimmed = isDimmed,
                    compact = false,
                    modifier = Modifier.fillMaxWidth(),
                )

                SoundLevelGraphCard(
                    snapshot = snapshot,
                    graphDurationSeconds = uiState.graphDuration.seconds,
                    formatter = formatter,
                    isDimmed = isDimmed,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.46f)
                        .heightIn(min = 148.dp),
                )
            }
        }
    }
}

@Composable
private fun MeterTopBar(
    uiState: MeterUiState,
    formatter: MeterFormatter,
    compact: Boolean,
    showStartingBadge: Boolean,
    modifier: Modifier = Modifier,
    singleRow: Boolean = compact,
    maxBadgeWidth: Dp = 200.dp,
) {
    val unit = stringResource(R.string.unit_db)
    val timerText = formatter.formatElapsedTime(uiState.elapsedActiveMs)
    val timerDescription = stringResource(R.string.cd_session_timer, timerText)
    val modeLabel = when (uiState.responseMode) {
        ResponseMode.FAST -> stringResource(R.string.mode_fast)
        ResponseMode.SLOW -> stringResource(R.string.mode_slow)
    }

    val resolvedBadge = resolveStatusBadgeStyle(uiState, showStartingBadge = showStartingBadge)
    val isGranted = uiState.permissionState == MicPermissionState.GRANTED
    val isStableGrantedBadge = isGranted &&
        AutoPauseReason.PERMISSION_MISSING !in uiState.activeAutoPauseReasons &&
        uiState.status !is AudioSessionStatus.Starting &&
        uiState.status !is AudioSessionStatus.Retrying &&
        uiState.status !is AudioSessionStatus.Error
    val lastStableBadgeHolder = remember {
        object {
            var value: StatusBadgeStyle? = null
        }
    }
    if (!isGranted) {
        lastStableBadgeHolder.value = null
    } else if (isStableGrantedBadge) {
        lastStableBadgeHolder.value = resolvedBadge
    }
    val (label, dotColor, containerColor, contentColor) =
        if (isGranted && uiState.status is AudioSessionStatus.Starting && !showStartingBadge) {
            lastStableBadgeHolder.value ?: resolvedBadge
        } else {
            resolvedBadge
        }

    val metadataItems: @Composable () -> Unit = {
        // Active-only Session Timer (~1 Hz on slow path).
        Row(
            modifier = Modifier
                .padding(vertical = 2.dp)
                .clearAndSetSemantics {
                    contentDescription = timerDescription
                },
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_timer_24),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = timerText,
                style = SoundMeterReadoutTextStyles.sessionTimer,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Response mode label (Fast / Slow) rendered as plain passive metadata.
        MetadataText(text = modeLabel)

        // Calibration label shown only when non-zero.
        if (abs(uiState.calibrationOffsetDb) >= 0.05f) {
            val calFormatted = formatter.formatCalibrationOffset(uiState.calibrationOffsetDb, unit)
            MetadataText(
                text = stringResource(R.string.calibration_badge, calFormatted),
                useTabularFigures = true,
            )
        }
    }

    val motionScheme = MaterialTheme.motionScheme
    val isActivelyStarting = showStartingBadge && (
        uiState.status is AudioSessionStatus.Retrying ||
            uiState.status is AudioSessionStatus.Starting
        )
    val badgeState = StatusBadgeContent(
        label = label,
        dotColor = dotColor,
        contentColor = contentColor,
        showIndicator = isActivelyStarting,
    )
    val statusBadge: @Composable () -> Unit = {
        Surface(
            shape = MaterialTheme.shapes.full,
            color = containerColor,
            modifier = Modifier
                .widthIn(max = maxBadgeWidth)
                .semantics(mergeDescendants = true) {},
        ) {
            AnimatedContent(
                targetState = badgeState,
                transitionSpec = {
                    (fadeIn(motionScheme.defaultEffectsSpec()) +
                        scaleIn(
                            initialScale = 0.92f,
                            animationSpec = motionScheme.fastSpatialSpec(),
                        )) togetherWith fadeOut(motionScheme.fastEffectsSpec()) using
                        SizeTransform(clip = false) { _, _ -> motionScheme.fastSpatialSpec() }
                },
                label = "meter_status_badge",
            ) { state ->
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.showIndicator) {
                        ExpressiveLoadingIndicator(
                            modifier = Modifier.size(14.dp),
                            color = state.contentColor,
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(MaterialTheme.shapes.full)
                                .background(state.dotColor),
                        )
                    }
                    Text(
                        text = state.label,
                        style = MaterialTheme.typography.labelMediumEmphasized,
                        color = state.contentColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }
        }
    }

    if (singleRow) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 180.dp),
            )

            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                metadataItems()
            }

            statusBadge()
        }
    } else {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = if (compact) {
                        MaterialTheme.typography.titleMediumEmphasized
                    } else {
                        MaterialTheme.typography.titleLargeEmphasized
                    },
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                statusBadge()
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                metadataItems()
            }
        }
    }
}

@Composable
private fun MetadataText(
    text: String,
    modifier: Modifier = Modifier,
    useTabularFigures: Boolean = false,
) {
    val textStyle = if (useTabularFigures) {
        MaterialTheme.typography.labelMedium.withTabularFigures()
    } else {
        MaterialTheme.typography.labelMedium
    }
    Text(
        text = text,
        style = textStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(vertical = 2.dp),
    )
}

private data class StatusBadgeStyle(
    val label: String,
    val dotColor: Color,
    val containerColor: Color,
    val contentColor: Color,
)

private data class StatusBadgeContent(
    val label: String,
    val dotColor: Color,
    val contentColor: Color,
    val showIndicator: Boolean,
)

@Composable
private fun resolveStatusBadgeStyle(
    uiState: MeterUiState,
    showStartingBadge: Boolean,
): StatusBadgeStyle {
    val colorScheme = MaterialTheme.colorScheme
    val soundColors = SoundMeterTheme.soundLevelColors

    return when {
        uiState.permissionState != MicPermissionState.GRANTED -> StatusBadgeStyle(
            label = stringResource(R.string.status_paused_permission),
            dotColor = colorScheme.error,
            containerColor = colorScheme.errorContainer,
            contentColor = colorScheme.onErrorContainer,
        )
        uiState.status is AudioSessionStatus.Running -> StatusBadgeStyle(
            label = stringResource(R.string.status_live),
            dotColor = soundColors.quiet,
            containerColor = soundColors.quietContainer,
            contentColor = soundColors.onQuietContainer,
        )
        uiState.isManuallyPaused -> StatusBadgeStyle(
            label = stringResource(R.string.status_paused_manual),
            dotColor = colorScheme.onSecondaryContainer,
            containerColor = colorScheme.secondaryContainer,
            contentColor = colorScheme.onSecondaryContainer,
        )
        AutoPauseReason.SETTINGS_OPEN in uiState.activeAutoPauseReasons -> StatusBadgeStyle(
            label = stringResource(R.string.status_paused_settings),
            dotColor = colorScheme.onSurfaceVariant,
            containerColor = colorScheme.surfaceContainerHighest,
            contentColor = colorScheme.onSurfaceVariant,
        )
        AutoPauseReason.APP_BACKGROUNDED in uiState.activeAutoPauseReasons -> StatusBadgeStyle(
            label = stringResource(R.string.status_paused_background),
            dotColor = colorScheme.onSurfaceVariant,
            containerColor = colorScheme.surfaceContainerHighest,
            contentColor = colorScheme.onSurfaceVariant,
        )
        AutoPauseReason.PERMISSION_MISSING in uiState.activeAutoPauseReasons -> StatusBadgeStyle(
            label = stringResource(R.string.status_paused_permission),
            dotColor = colorScheme.error,
            containerColor = colorScheme.errorContainer,
            contentColor = colorScheme.onErrorContainer,
        )
        uiState.status is AudioSessionStatus.Retrying ||
            (uiState.status is AudioSessionStatus.Starting && showStartingBadge) -> StatusBadgeStyle(
            label = stringResource(R.string.status_starting_title),
            dotColor = colorScheme.primary,
            containerColor = colorScheme.primaryContainer,
            contentColor = colorScheme.onPrimaryContainer,
        )
        uiState.status is AudioSessionStatus.Error -> StatusBadgeStyle(
            label = stringResource(R.string.error_title),
            dotColor = colorScheme.error,
            containerColor = colorScheme.errorContainer,
            contentColor = colorScheme.onErrorContainer,
        )
        else -> StatusBadgeStyle(
            label = stringResource(R.string.status_paused_auto),
            dotColor = colorScheme.onSurfaceVariant,
            containerColor = colorScheme.surfaceContainerHighest,
            contentColor = colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MeterStatsRow(
    minDb: Float,
    avgDb: Float,
    maxDb: Float,
    showDecimal: Boolean,
    formatter: MeterFormatter,
    isDimmed: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val outerCorner = if (compact) 16.dp else 20.dp
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        StatCard(
            label = stringResource(R.string.stat_min),
            valueDb = minDb,
            showDecimal = showDecimal,
            formatter = formatter,
            isDimmed = isDimmed,
            compact = compact,
            shape = expressiveHorizontalSegmentShape(index = 0, count = 3, outerCorner = outerCorner),
            modifier = Modifier.weight(1f),
        )
        StatCard(
            label = stringResource(R.string.stat_avg),
            valueDb = avgDb,
            showDecimal = showDecimal,
            formatter = formatter,
            isDimmed = isDimmed,
            compact = compact,
            shape = expressiveHorizontalSegmentShape(index = 1, count = 3, outerCorner = outerCorner),
            modifier = Modifier.weight(1f),
        )
        StatCard(
            label = stringResource(R.string.stat_max),
            valueDb = maxDb,
            showDecimal = showDecimal,
            formatter = formatter,
            isDimmed = isDimmed,
            compact = compact,
            shape = expressiveHorizontalSegmentShape(index = 2, count = 3, outerCorner = outerCorner),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StatCard(
    label: String,
    valueDb: Float,
    showDecimal: Boolean,
    formatter: MeterFormatter,
    isDimmed: Boolean,
    compact: Boolean,
    shape: Shape,
    modifier: Modifier = Modifier,
) {
    val unit = stringResource(R.string.unit_db)
    val placeholder = stringResource(R.string.value_placeholder)
    val hasValue = valueDb.isFinite()
    val numericText = if (hasValue) {
        isolateLtr(formatter.formatDbValue(valueDb, showDecimal, placeholder))
    } else {
        placeholder
    }
    val accessibleValue = if (hasValue) {
        formatter.formatDbWithUnit(valueDb, showDecimal, unit, placeholder)
    } else {
        placeholder
    }
    val contentDesc = stringResource(R.string.cd_stat_reading, label, accessibleValue)

    val soundColors = SoundMeterTheme.soundLevelColors
    val valueColor = if (hasValue) {
        soundColors.colorFor(SoundLevelBand.fromDecibels(valueDb))
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier.clearAndSetSemantics {
            contentDescription = contentDesc
        },
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = 8.dp,
                    vertical = if (compact) 6.dp else 10.dp,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            // Keep numeric value and Latin `dB` unit ordered left-to-right even inside Arabic RTL,
            // scaling down slightly on narrow/large-font layouts instead of clipping horizontally.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Layout(
                    content = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = numericText,
                                style = if (compact) {
                                    SoundMeterReadoutTextStyles.peakHoldValue
                                } else {
                                    SoundMeterReadoutTextStyles.statValue
                                },
                                color = valueColor.copy(alpha = if (isDimmed) 0.6f else 1f),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.alignByBaseline(),
                            )
                            if (hasValue) {
                                Text(
                                    text = unit,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                        alpha = if (isDimmed) 0.5f else 0.8f,
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.alignByBaseline(),
                                )
                            }
                        }
                    },
                ) { measurables, constraints ->
                    val placeable = measurables[0].measure(Constraints())
                    val maxWidth = constraints.maxWidth
                    val scale = if (constraints.hasBoundedWidth && placeable.width > maxWidth && placeable.width > 0) {
                        (maxWidth.toFloat() / placeable.width.toFloat()).coerceIn(0.6f, 1f)
                    } else {
                        1f
                    }
                    val layoutWidth = if (constraints.hasBoundedWidth) {
                        minOf(placeable.width, maxWidth)
                    } else {
                        placeable.width
                    }
                    val layoutHeight = (placeable.height * scale).roundToInt()
                    layout(layoutWidth, layoutHeight) {
                        placeable.placeWithLayer(
                            x = ((layoutWidth - placeable.width) / 2f).roundToInt(),
                            y = ((layoutHeight - placeable.height) / 2f).roundToInt(),
                        ) {
                            scaleX = scale
                            scaleY = scale
                        }
                    }
                }
            }
        }
    }
}

/**
 * Floating expressive toolbar anchored at the bottom containing:
 * - Reset (`LongPress` haptic)
 * - Morphing Pause / Resume [ToggleButton] (`ToggleOff` / `ToggleOn` haptics)
 * - Settings
 *
 * Play / Pause / Reset icons are never mirrored in RTL.
 */
private fun resolveToolbarStateRes(
    permissionState: MicPermissionState,
    status: AudioSessionStatus,
): Int = when {
    permissionState != MicPermissionState.GRANTED -> R.string.state_unavailable
    status is AudioSessionStatus.Running -> R.string.state_measuring
    status is AudioSessionStatus.PausedManual ||
        status is AudioSessionStatus.PausedAuto -> R.string.state_paused
    status is AudioSessionStatus.Starting ||
        status is AudioSessionStatus.Retrying -> R.string.state_starting
    status is AudioSessionStatus.Error -> R.string.state_unavailable
    else -> R.string.state_stopped
}

@Composable
private fun MeterStatusOverlay(
    startPadding: Dp,
    endPadding: Dp,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.56f))
            .verticalScroll(rememberScrollState())
            .padding(
                start = startPadding,
                end = endPadding,
                bottom = bottomPadding,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun MeterToolbarIconButton(
    iconRes: Int,
    contentDescription: String,
    tooltipPosition: ExpressiveTooltipPosition,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    ExpressiveTooltipBox(
        tooltipText = contentDescription,
        anchorPosition = tooltipPosition,
    ) {
        IconButton(
            onClick = onClick,
            shapes = IconButtonDefaults.shapes(),
            enabled = enabled,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = contentDescription,
            )
        }
    }
}

@Composable
private fun PauseResumeIcon(
    isPaused: Boolean,
    label: String,
) {
    val motionScheme = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = isPaused,
        transitionSpec = {
            (fadeIn(motionScheme.fastEffectsSpec()) +
                scaleIn(
                    initialScale = 0.8f,
                    animationSpec = motionScheme.fastSpatialSpec(),
                )) togetherWith (
                fadeOut(motionScheme.fastEffectsSpec()) +
                    scaleOut(
                        targetScale = 0.8f,
                        animationSpec = motionScheme.fastSpatialSpec(),
                    )
                )
        },
        label = label,
    ) { paused ->
        Icon(
            painter = painterResource(
                if (paused) R.drawable.ic_play_arrow_24 else R.drawable.ic_pause_24,
            ),
            contentDescription = null,
        )
    }
}

@Composable
private fun MeterBottomToolbar(
    isManuallyPaused: Boolean,
    stateDescriptionText: String,
    canControlPlayback: Boolean,
    canReset: Boolean,
    onTogglePause: () -> Unit,
    onReset: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val toggleLabel = stringResource(
        if (isManuallyPaused) R.string.action_resume else R.string.action_pause,
    )
    val toggleContentDesc = stringResource(
        if (isManuallyPaused) R.string.cd_resume else R.string.cd_pause,
    )

    val resetLabel = stringResource(R.string.cd_reset)
    val settingsLabel = stringResource(R.string.cd_settings)

    val motionScheme = MaterialTheme.motionScheme

    ExpressiveFloatingToolbar(
        modifier = modifier,
        leadingContent = {
            MeterToolbarIconButton(
                iconRes = R.drawable.ic_restart_alt_24,
                contentDescription = resetLabel,
                tooltipPosition = ExpressiveTooltipPosition.Above,
                enabled = canReset,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onReset()
                },
            )
        },
        trailingContent = {
            MeterToolbarIconButton(
                iconRes = R.drawable.ic_settings_24,
                contentDescription = settingsLabel,
                tooltipPosition = ExpressiveTooltipPosition.Above,
                onClick = onOpenSettings,
            )
        },
    ) {
        ExpressiveIconToggleButton(
            checked = isManuallyPaused,
            onCheckedChange = { willPause ->
                haptics.performHapticFeedback(
                    if (willPause) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn,
                )
                onTogglePause()
            },
            enabled = canControlPlayback,
            shapes = ToggleButtonDefaults.shapesFor(48.dp),
            colors = expressiveVibrantToolbarToggleColors(),
            icon = {
                PauseResumeIcon(
                    isPaused = isManuallyPaused,
                    label = "meter_bottom_toggle_icon",
                )
            },
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .semantics {
                    contentDescription = toggleContentDesc
                    stateDescription = stateDescriptionText
                },
        ) {
            AnimatedContent(
                targetState = toggleLabel,
                transitionSpec = {
                    fadeIn(motionScheme.fastEffectsSpec()) togetherWith
                        fadeOut(motionScheme.fastEffectsSpec()) using
                        SizeTransform(clip = false) { _, _ -> motionScheme.fastSpatialSpec() }
                },
                label = "meter_bottom_toggle_label",
            ) { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLargeEmphasized,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Vertical floating toolbar anchored along the end edge in short-height landscape layouts.
 * Uses icon-only Reset, morphing Pause / Resume toggle, and Settings actions while preserving
 * full accessibility labels, tooltips, and haptics.
 */
@Composable
private fun MeterEndToolbar(
    isManuallyPaused: Boolean,
    stateDescriptionText: String,
    canControlPlayback: Boolean,
    canReset: Boolean,
    onTogglePause: () -> Unit,
    onReset: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val toggleContentDesc = stringResource(
        if (isManuallyPaused) R.string.cd_resume else R.string.cd_pause,
    )

    val resetLabel = stringResource(R.string.cd_reset)
    val settingsLabel = stringResource(R.string.cd_settings)

    ExpressiveVerticalFloatingToolbar(
        modifier = modifier,
        leadingContent = {
            MeterToolbarIconButton(
                iconRes = R.drawable.ic_restart_alt_24,
                contentDescription = resetLabel,
                tooltipPosition = ExpressiveTooltipPosition.Start,
                enabled = canReset,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onReset()
                },
            )
        },
        trailingContent = {
            MeterToolbarIconButton(
                iconRes = R.drawable.ic_settings_24,
                contentDescription = settingsLabel,
                tooltipPosition = ExpressiveTooltipPosition.Start,
                onClick = onOpenSettings,
            )
        },
    ) {
        ExpressiveTooltipBox(
            tooltipText = toggleContentDesc,
            anchorPosition = ExpressiveTooltipPosition.Start,
        ) {
            ExpressiveCompactToggleButton(
                checked = isManuallyPaused,
                onCheckedChange = { willPause ->
                    haptics.performHapticFeedback(
                        if (willPause) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn,
                    )
                    onTogglePause()
                },
                enabled = canControlPlayback,
                shapes = ToggleButtonDefaults.shapesFor(48.dp),
                colors = expressiveVibrantToolbarToggleColors(),
                modifier = Modifier
                    .size(48.dp)
                    .semantics {
                        contentDescription = toggleContentDesc
                        stateDescription = stateDescriptionText
                    },
            ) {
                PauseResumeIcon(
                    isPaused = isManuallyPaused,
                    label = "meter_end_toggle_icon",
                )
            }
        }
    }
}

// region Previews

@Composable
private fun rememberPreviewSnapshotFlow(
    currentDb: Float = 67.4f,
    peakHoldDb: Float = 86.2f,
    includeGap: Boolean = true,
): StateFlow<MeterSnapshot> = remember(currentDb, peakHoldDb, includeGap) {
    val capacity = 300
    val samples = FloatArray(capacity) { idx ->
        if (includeGap && idx in 140..150) {
            Float.NaN
        } else {
            val t = idx / 18.0
            val base = 58.0 + 18.0 * sin(t) + 9.0 * sin(t * 2.7 + 0.8)
            base.toFloat().coerceIn(28f, 102f)
        }
    }
    MutableStateFlow(
        MeterSnapshot(
            currentDb = currentDb,
            peakHoldDb = peakHoldDb,
            graphSamples = samples,
            graphCapacity = capacity,
            sequenceNumber = 42L,
        ),
    )
}

private val previewLiveState = MeterUiState(
    status = AudioSessionStatus.Running,
    permissionState = MicPermissionState.GRANTED,
    minDb = 41.3f,
    avgDb = 63.8f,
    maxDb = 89.4f,
    elapsedActiveMs = 84_000L,
    hasData = true,
    responseMode = ResponseMode.FAST,
    calibrationOffsetDb = 2f,
    graphDuration = GraphDuration.SECONDS_30,
    showDecimal = true,
)

@Preview(name = "Meter — Portrait Light", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun MeterScreenPortraitLightPreview() {
    val snapshot = rememberPreviewSnapshotFlow()
    SoundMeterTheme(darkTheme = false) {
        MeterScreen(
            uiState = previewLiveState,
            snapshot = snapshot,
            onTogglePause = {},
            onReset = {},
            onRetry = {},
            onPermissionStateChanged = {},
            onOpenSettings = {},
        )
    }
}

@Preview(
    name = "Meter — Portrait Dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    showBackground = true,
    widthDp = 412,
    heightDp = 915,
)
@Composable
private fun MeterScreenPortraitDarkPreview() {
    val snapshot = rememberPreviewSnapshotFlow(currentDb = 88.6f, peakHoldDb = 96.4f)
    SoundMeterTheme(darkTheme = true) {
        MeterScreen(
            uiState = previewLiveState.copy(maxDb = 96.4f),
            snapshot = snapshot,
            onTogglePause = {},
            onReset = {},
            onRetry = {},
            onPermissionStateChanged = {},
            onOpenSettings = {},
        )
    }
}

@Preview(
    name = "Meter — Arabic RTL",
    locale = "ar",
    showBackground = true,
    widthDp = 412,
    heightDp = 915,
)
@Composable
private fun MeterScreenArabicRtlPreview() {
    val snapshot = rememberPreviewSnapshotFlow()
    SoundMeterTheme(darkTheme = false) {
        MeterScreen(
            uiState = previewLiveState,
            snapshot = snapshot,
            onTogglePause = {},
            onReset = {},
            onRetry = {},
            onPermissionStateChanged = {},
            onOpenSettings = {},
        )
    }
}

@Preview(name = "Meter — Landscape Wide", showBackground = true, widthDp = 840, heightDp = 412)
@Composable
private fun MeterScreenLandscapePreview() {
    val snapshot = rememberPreviewSnapshotFlow()
    SoundMeterTheme(darkTheme = false) {
        MeterScreen(
            uiState = previewLiveState,
            snapshot = snapshot,
            onTogglePause = {},
            onReset = {},
            onRetry = {},
            onPermissionStateChanged = {},
            onOpenSettings = {},
        )
    }
}

@Preview(
    name = "Meter — Landscape Arabic RTL",
    locale = "ar",
    showBackground = true,
    widthDp = 840,
    heightDp = 412,
)
@Composable
private fun MeterScreenLandscapeRtlPreview() {
    val snapshot = rememberPreviewSnapshotFlow()
    SoundMeterTheme(darkTheme = false) {
        MeterScreen(
            uiState = previewLiveState,
            snapshot = snapshot,
            onTogglePause = {},
            onReset = {},
            onRetry = {},
            onPermissionStateChanged = {},
            onOpenSettings = {},
        )
    }
}

@Preview(name = "Meter — Split Screen Short", showBackground = true, widthDp = 412, heightDp = 420)
@Composable
private fun MeterScreenSplitShortPreview() {
    val snapshot = rememberPreviewSnapshotFlow()
    SoundMeterTheme(darkTheme = false) {
        MeterScreen(
            uiState = previewLiveState,
            snapshot = snapshot,
            onTogglePause = {},
            onReset = {},
            onRetry = {},
            onPermissionStateChanged = {},
            onOpenSettings = {},
        )
    }
}

@Preview(name = "Meter — Landscape Permission", showBackground = true, widthDp = 840, heightDp = 412)
@Composable
private fun MeterScreenLandscapePermissionPreview() {
    val snapshot = remember { MutableStateFlow(MeterSnapshot()) }
    SoundMeterTheme(darkTheme = false) {
        MeterScreen(
            uiState = MeterUiState(
                permissionState = MicPermissionState.DENIED,
            ),
            snapshot = snapshot,
            onTogglePause = {},
            onReset = {},
            onRetry = {},
            onPermissionStateChanged = {},
            onOpenSettings = {},
        )
    }
}

@Preview(name = "Meter — Manual Pause", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun MeterScreenPausedPreview() {
    val snapshot = rememberPreviewSnapshotFlow()
    SoundMeterTheme(darkTheme = false) {
        MeterScreen(
            uiState = previewLiveState.copy(
                status = AudioSessionStatus.PausedManual,
                isManuallyPaused = true,
                showDecimal = false,
            ),
            snapshot = snapshot,
            onTogglePause = {},
            onReset = {},
            onRetry = {},
            onPermissionStateChanged = {},
            onOpenSettings = {},
        )
    }
}

@Preview(name = "Meter — Loading / Retrying", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun MeterScreenLoadingPreview() {
    val snapshot = remember { MutableStateFlow(MeterSnapshot()) }
    SoundMeterTheme(darkTheme = false) {
        MeterScreen(
            uiState = MeterUiState(
                status = AudioSessionStatus.Retrying(
                    attempt = 1,
                    maxAttempts = 2,
                    lastReason = AudioErrorReason.INITIALIZATION_FAILED,
                ),
                permissionState = MicPermissionState.GRANTED,
            ),
            snapshot = snapshot,
            onTogglePause = {},
            onReset = {},
            onRetry = {},
            onPermissionStateChanged = {},
            onOpenSettings = {},
        )
    }
}

@Preview(name = "Meter — Permission Denied", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun MeterScreenPermissionDeniedPreview() {
    val snapshot = remember { MutableStateFlow(MeterSnapshot()) }
    SoundMeterTheme(darkTheme = false) {
        MeterScreen(
            uiState = MeterUiState(
                permissionState = MicPermissionState.DENIED,
            ),
            snapshot = snapshot,
            onTogglePause = {},
            onReset = {},
            onRetry = {},
            onPermissionStateChanged = {},
            onOpenSettings = {},
        )
    }
}

@Preview(
    name = "Meter — Permission Permanently Denied",
    showBackground = true,
    widthDp = 412,
    heightDp = 915,
)
@Composable
private fun MeterScreenPermissionPermanentPreview() {
    val snapshot = remember { MutableStateFlow(MeterSnapshot()) }
    SoundMeterTheme(darkTheme = true) {
        MeterScreen(
            uiState = MeterUiState(
                permissionState = MicPermissionState.PERMANENTLY_DENIED,
            ),
            snapshot = snapshot,
            onTogglePause = {},
            onReset = {},
            onRetry = {},
            onPermissionStateChanged = {},
            onOpenSettings = {},
        )
    }
}

@Preview(name = "Meter — Error", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun MeterScreenErrorPreview() {
    val snapshot = remember { MutableStateFlow(MeterSnapshot()) }
    SoundMeterTheme(darkTheme = false) {
        MeterScreen(
            uiState = MeterUiState(
                status = AudioSessionStatus.Error(AudioErrorReason.INITIALIZATION_FAILED),
                permissionState = MicPermissionState.GRANTED,
            ),
            snapshot = snapshot,
            onTogglePause = {},
            onReset = {},
            onRetry = {},
            onPermissionStateChanged = {},
            onOpenSettings = {},
        )
    }
}

private val previewLongTopBarState = previewLiveState.copy(
    status = AudioSessionStatus.PausedAuto(setOf(AutoPauseReason.APP_BACKGROUNDED)),
    activeAutoPauseReasons = setOf(AutoPauseReason.APP_BACKGROUNDED),
    elapsedActiveMs = 4_984_000L,
    calibrationOffsetDb = -20f,
)

@Preview(
    name = "Meter TopBar — Compact 360dp EN (1.3x)",
    showBackground = true,
    widthDp = 360,
    heightDp = 420,
    fontScale = 1.3f,
)
@Composable
private fun MeterTopBarCompactEnPreview() {
    val snapshot = rememberPreviewSnapshotFlow()
    SoundMeterTheme(darkTheme = false) {
        MeterScreen(
            uiState = previewLongTopBarState,
            snapshot = snapshot,
            onTogglePause = {},
            onReset = {},
            onRetry = {},
            onPermissionStateChanged = {},
            onOpenSettings = {},
        )
    }
}

@Preview(
    name = "Meter TopBar — Compact 360dp AR (1.3x)",
    locale = "ar",
    showBackground = true,
    widthDp = 360,
    heightDp = 420,
    fontScale = 1.3f,
)
@Composable
private fun MeterTopBarCompactArPreview() {
    val snapshot = rememberPreviewSnapshotFlow()
    SoundMeterTheme(darkTheme = false) {
        MeterScreen(
            uiState = previewLongTopBarState,
            snapshot = snapshot,
            onTogglePause = {},
            onReset = {},
            onRetry = {},
            onPermissionStateChanged = {},
            onOpenSettings = {},
        )
    }
}

private val previewMaxValuesState = previewLiveState.copy(
    minDb = 100.4f,
    avgDb = 112.8f,
    maxDb = 120.0f,
    showDecimal = true,
)

@Preview(
    name = "Meter Live — Compact 360dp EN (1.3x)",
    showBackground = true,
    widthDp = 360,
    heightDp = 760,
    fontScale = 1.3f,
)
@Composable
private fun MeterLiveCompactEnPreview() {
    val snapshot = rememberPreviewSnapshotFlow(currentDb = 118.6f, peakHoldDb = 120.0f)
    SoundMeterTheme(darkTheme = false) {
        MeterScreen(
            uiState = previewMaxValuesState,
            snapshot = snapshot,
            onTogglePause = {},
            onReset = {},
            onRetry = {},
            onPermissionStateChanged = {},
            onOpenSettings = {},
        )
    }
}

@Preview(
    name = "Meter Live — Compact 360dp AR (1.3x)",
    locale = "ar",
    showBackground = true,
    widthDp = 360,
    heightDp = 760,
    fontScale = 1.3f,
)
@Composable
private fun MeterLiveCompactArPreview() {
    val snapshot = rememberPreviewSnapshotFlow(currentDb = 118.6f, peakHoldDb = 120.0f)
    SoundMeterTheme(darkTheme = false) {
        MeterScreen(
            uiState = previewMaxValuesState,
            snapshot = snapshot,
            onTogglePause = {},
            onReset = {},
            onRetry = {},
            onPermissionStateChanged = {},
            onOpenSettings = {},
        )
    }
}

// endregion
