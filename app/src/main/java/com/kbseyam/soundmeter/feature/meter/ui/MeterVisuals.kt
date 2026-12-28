package com.kbseyam.soundmeter.feature.meter.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.kbseyam.soundmeter.R
import com.kbseyam.soundmeter.core.audio.AudioConstants
import com.kbseyam.soundmeter.core.audio.MeterSnapshot
import com.kbseyam.soundmeter.core.ui.theme.SoundLevelBand
import com.kbseyam.soundmeter.core.ui.theme.SoundMeterReadoutTextStyles
import com.kbseyam.soundmeter.core.ui.theme.SoundMeterTheme
import com.kbseyam.soundmeter.core.ui.theme.withTabularFigures
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val GAUGE_START_ANGLE_DEG = 150f
private const val GAUGE_SWEEP_ANGLE_DEG = 240f
private const val GAUGE_BAND_GAP_DEG = 2f
private const val MIN_DB = AudioConstants.MIN_DISPLAY_DB
private const val MAX_DB = AudioConstants.MAX_DISPLAY_DB
private const val DB_SPAN = MAX_DB - MIN_DB
private val GRAPH_GRID_LEVELS_DB = intArrayOf(120, 90, 60, 30, 0)
private const val DEG_TO_RAD = (PI / 180.0).toFloat()

/**
 * Holds the latest [MeterSnapshot] in a [State] instance WITHOUT reading `.value` in Composition.
 *
 * Leaf Canvas drawing blocks read `state.value` inside `onDrawBehind` so high-frequency ~20 Hz
 * emissions invalidate only the Draw phase without recomposing parent screens.
 */
@Composable
internal fun rememberSnapshotState(snapshotFlow: StateFlow<MeterSnapshot>): State<MeterSnapshot> {
    val state = remember(snapshotFlow) { mutableStateOf(snapshotFlow.value) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(snapshotFlow, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            snapshotFlow.collect { latest ->
                state.value = latest
            }
        }
    }
    return state
}

private data class FormattedLiveReading(
    val valueText: String,
    val accessibleDbText: String?,
    val band: SoundLevelBand?,
)

private data class FormattedPeakReading(
    val valueText: String,
    val hasValue: Boolean,
    val accessiblePeakText: String,
    val band: SoundLevelBand?,
)

/**
 * Physically LTR open 240° sound-level sweep gauge with:
 * - Three subtle semantic background bands (quiet / moderate / loud).
 * - Direct, non-overshooting active arc tracking true Fast/Slow response.
 * - Peak Hold radial tick marker on the fast path.
 * - Centered leaf readouts (`LiveDbReadout` + `PeakHoldBadge`) isolated from Canvas ticks.
 */
@Composable
internal fun SoundLevelGauge(
    snapshot: StateFlow<MeterSnapshot>,
    showDecimal: Boolean,
    formatter: MeterFormatter,
    isDimmed: Boolean,
    modifier: Modifier = Modifier,
) {
    val snapshotState = rememberSnapshotState(snapshot)
    val soundColors = SoundMeterTheme.soundLevelColors
    val trackAlpha = if (isDimmed) 0.14f else 0.22f
    val activeAlpha = if (isDimmed) 0.45f else 1f
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isDimmed) 0.18f else 0.34f)
    val majorTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isDimmed) 0.28f else 0.56f)
    val haloSurfaceColor = MaterialTheme.colorScheme.surface

    val outerLayoutDirection = LocalLayoutDirection.current
    val density = LocalDensity.current
    val chipSpacingPx = with(density) { 6.dp.toPx() }
    val defaultPeakReservePx = with(density) { 36.dp.toPx() }
    val minStrokePx = with(density) { 6.dp.toPx() }
    val maxStrokePx = with(density) { 24.dp.toPx() }
    val minRadiusPx = with(density) { 24.dp.toPx() }
    val peakReserveHolder = remember {
        object {
            var heightPx: Float = defaultPeakReservePx
        }
    }

    val quietBandSweep = ((SoundLevelBand.QUIET_UPPER_BOUND_DB - MIN_DB) / DB_SPAN) * GAUGE_SWEEP_ANGLE_DEG
    val moderateBandSweep =
        ((SoundLevelBand.MODERATE_UPPER_BOUND_DB - SoundLevelBand.QUIET_UPPER_BOUND_DB) / DB_SPAN) * GAUGE_SWEEP_ANGLE_DEG
    val loudBandSweep =
        ((MAX_DB - SoundLevelBand.MODERATE_UPPER_BOUND_DB) / DB_SPAN) * GAUGE_SWEEP_ANGLE_DEG

    Layout(
        modifier = modifier.drawWithCache {
            val quietStart = GAUGE_START_ANGLE_DEG
            val quietSweep = quietBandSweep - GAUGE_BAND_GAP_DEG * 0.5f
            val moderateStart = GAUGE_START_ANGLE_DEG + quietBandSweep + GAUGE_BAND_GAP_DEG * 0.5f
            val moderateSweep = moderateBandSweep - GAUGE_BAND_GAP_DEG
            val loudStart = GAUGE_START_ANGLE_DEG + quietBandSweep + moderateBandSweep + GAUGE_BAND_GAP_DEG * 0.5f
            val loudSweep = loudBandSweep - GAUGE_BAND_GAP_DEG * 0.5f

            val quietTrack = soundColors.quiet.copy(alpha = trackAlpha)
            val moderateTrack = soundColors.moderate.copy(alpha = trackAlpha)
            val loudTrack = soundColors.loud.copy(alpha = trackAlpha)

            val minorTickStrokeWidth = 1.5.dp.toPx()
            val majorTickStrokeWidth = 2.dp.toPx()
            val peakTickStrokeWidth = 3.5.dp.toPx()
            val peakHaloStrokeWidth = peakTickStrokeWidth + 3.dp.toPx()

            val tickCount = 13 // 0, 10, ..., 120 dB
            val tickStartX = FloatArray(tickCount)
            val tickStartY = FloatArray(tickCount)
            val tickEndX = FloatArray(tickCount)
            val tickEndY = FloatArray(tickCount)
            val tickIsMajor = BooleanArray(tickCount)

            var cachedPeakHeight = Float.NaN
            var radius = 0f
            var centerX = 0f
            var centerY = 0f
            var arcTopLeft = Offset.Zero
            var arcSize = Size.Zero
            var trackStroke = Stroke(width = 0f, cap = StrokeCap.Butt)
            var activeStroke = Stroke(width = 0f, cap = StrokeCap.Round)
            var dotOuterRadius = 0f
            var dotInnerRadius = 0f
            var peakInnerRadius = 0f
            var peakOuterRadius = 0f

            fun ensureGeometry(peakHeightPx: Float) {
                if (cachedPeakHeight == peakHeightPx) return
                cachedPeakHeight = peakHeightPx
                val availableArcHeight = (size.height - peakHeightPx - chipSpacingPx)
                    .coerceAtLeast(0f)
                val strokeWidth = (min(size.width, availableArcHeight) * 0.088f)
                    .coerceIn(minStrokePx, maxStrokePx)
                val outerPadding = strokeWidth * 0.72f
                val maxRadiusByWidth = ((size.width - outerPadding * 2f) / 2f).coerceAtLeast(0f)
                val maxRadiusByHeight = ((availableArcHeight - outerPadding * 2f) / 1.56f).coerceAtLeast(0f)
                radius = min(maxRadiusByWidth, maxRadiusByHeight)
                    .coerceAtLeast(minOf(minRadiusPx, maxRadiusByWidth, maxRadiusByHeight))
                val arcHeight = radius * 1.56f + outerPadding * 2f
                val totalHeight = arcHeight + chipSpacingPx + peakHeightPx
                val contentTop = ((size.height - totalHeight) / 2f).coerceAtLeast(0f)

                centerX = size.width / 2f
                centerY = contentTop + outerPadding + radius
                val diameter = radius * 2f
                arcTopLeft = Offset(centerX - radius, centerY - radius)
                arcSize = Size(diameter, diameter)
                trackStroke = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                activeStroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)

                val tickOuterRadius = radius - strokeWidth * 0.72f
                val minorTickInnerRadius = tickOuterRadius - strokeWidth * 0.28f
                val majorTickInnerRadius = tickOuterRadius - strokeWidth * 0.50f
                for (i in 0 until tickCount) {
                    val db = i * 10f
                    val fraction = (db - MIN_DB) / DB_SPAN
                    val angleRad = (GAUGE_START_ANGLE_DEG + fraction * GAUGE_SWEEP_ANGLE_DEG) * DEG_TO_RAD
                    val cosA = cos(angleRad)
                    val sinA = sin(angleRad)
                    val major = i % 3 == 0
                    val innerR = if (major) majorTickInnerRadius else minorTickInnerRadius
                    tickIsMajor[i] = major
                    tickStartX[i] = centerX + innerR * cosA
                    tickStartY[i] = centerY + innerR * sinA
                    tickEndX[i] = centerX + tickOuterRadius * cosA
                    tickEndY[i] = centerY + tickOuterRadius * sinA
                }

                dotOuterRadius = strokeWidth * 0.56f
                dotInnerRadius = strokeWidth * 0.26f
                peakInnerRadius = radius - strokeWidth * 0.66f
                peakOuterRadius = radius + strokeWidth * 0.66f
            }

            onDrawBehind {
                ensureGeometry(peakReserveHolder.heightPx)

                // Subtle 3-band semantic track.
                drawArc(
                    color = quietTrack,
                    startAngle = quietStart,
                    sweepAngle = quietSweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = trackStroke,
                )
                drawArc(
                    color = moderateTrack,
                    startAngle = moderateStart,
                    sweepAngle = moderateSweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = trackStroke,
                )
                drawArc(
                    color = loudTrack,
                    startAngle = loudStart,
                    sweepAngle = loudSweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = trackStroke,
                )

                // Radial scale ticks inside the arc.
                for (i in 0 until tickCount) {
                    val major = tickIsMajor[i]
                    drawLine(
                        color = if (major) majorTickColor else tickColor,
                        start = Offset(tickStartX[i], tickStartY[i]),
                        end = Offset(tickEndX[i], tickEndY[i]),
                        strokeWidth = if (major) majorTickStrokeWidth else minorTickStrokeWidth,
                        cap = StrokeCap.Round,
                    )
                }

                // Read fast-path snapshot strictly in Draw phase (no overshoot, no recomposition).
                val snap = snapshotState.value
                val currentDb = snap.currentDb
                if (currentDb.isFinite()) {
                    val clamped = currentDb.coerceIn(MIN_DB, MAX_DB)
                    val fraction = (clamped - MIN_DB) / DB_SPAN
                    val sweep = fraction * GAUGE_SWEEP_ANGLE_DEG
                    val color = soundColors.colorForDb(clamped).copy(alpha = activeAlpha)

                    drawArc(
                        color = color,
                        startAngle = GAUGE_START_ANGLE_DEG,
                        sweepAngle = sweep.coerceAtLeast(1.5f),
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = activeStroke,
                    )

                    val tipRad = (GAUGE_START_ANGLE_DEG + sweep) * DEG_TO_RAD
                    val tipCenter = Offset(
                        x = centerX + radius * cos(tipRad),
                        y = centerY + radius * sin(tipRad),
                    )
                    drawCircle(
                        color = haloSurfaceColor,
                        radius = dotOuterRadius,
                        center = tipCenter,
                    )
                    drawCircle(
                        color = color,
                        radius = dotInnerRadius,
                        center = tipCenter,
                    )
                }

                // Peak Hold radial tick marker.
                val peakDb = snap.peakHoldDb
                if (peakDb.isFinite()) {
                    val clampedPeak = peakDb.coerceIn(MIN_DB, MAX_DB)
                    val peakFraction = (clampedPeak - MIN_DB) / DB_SPAN
                    val peakRad = (GAUGE_START_ANGLE_DEG + peakFraction * GAUGE_SWEEP_ANGLE_DEG) * DEG_TO_RAD
                    val cosP = cos(peakRad)
                    val sinP = sin(peakRad)
                    val peakColor = soundColors.colorForDb(clampedPeak).copy(alpha = activeAlpha)
                    drawLine(
                        color = haloSurfaceColor,
                        start = Offset(centerX + peakInnerRadius * cosP, centerY + peakInnerRadius * sinP),
                        end = Offset(centerX + peakOuterRadius * cosP, centerY + peakOuterRadius * sinP),
                        strokeWidth = peakHaloStrokeWidth,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = peakColor,
                        start = Offset(centerX + peakInnerRadius * cosP, centerY + peakInnerRadius * sinP),
                        end = Offset(centerX + peakOuterRadius * cosP, centerY + peakOuterRadius * sinP),
                        strokeWidth = peakTickStrokeWidth,
                        cap = StrokeCap.Round,
                    )
                }
            }
        },
        content = {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                LiveDbReadout(
                    snapshot = snapshot,
                    showDecimal = showDecimal,
                    formatter = formatter,
                    isDimmed = isDimmed,
                    valueFontSizeSp = 72f,
                    unitFontSizeSp = 24f,
                )
            }
            CompositionLocalProvider(LocalLayoutDirection provides outerLayoutDirection) {
                PeakHoldChip(
                    snapshot = snapshot,
                    showDecimal = showDecimal,
                    formatter = formatter,
                    isDimmed = isDimmed,
                )
            }
        },
    ) { measurables, constraints ->
        val readoutPlaceable = measurables[0].measure(Constraints())
        val peakPlaceable = measurables[1].measure(
            constraints.copy(minWidth = 0, minHeight = 0),
        )
        val peakHeightPx = peakPlaceable.height.toFloat().coerceAtLeast(defaultPeakReservePx)
        peakReserveHolder.heightPx = peakHeightPx

        val layoutWidth = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            maxOf(readoutPlaceable.width, peakPlaceable.width)
        }
        val layoutHeight = if (constraints.hasBoundedHeight) {
            constraints.maxHeight
        } else {
            (layoutWidth * 0.92f).roundToInt()
        }

        val availableArcHeight = (layoutHeight - peakHeightPx - chipSpacingPx)
            .coerceAtLeast(0f)
        val strokeWidthPx = (min(layoutWidth.toFloat(), availableArcHeight) * 0.088f)
            .coerceIn(minStrokePx, maxStrokePx)
        val outerPaddingPx = strokeWidthPx * 0.72f
        val maxRadiusByWidth = ((layoutWidth - outerPaddingPx * 2f) / 2f).coerceAtLeast(0f)
        val maxRadiusByHeight = ((availableArcHeight - outerPaddingPx * 2f) / 1.56f).coerceAtLeast(0f)
        val radiusPx = min(maxRadiusByWidth, maxRadiusByHeight)
            .coerceAtLeast(minOf(minRadiusPx, maxRadiusByWidth, maxRadiusByHeight))
        val arcHeightPx = radiusPx * 1.56f + outerPaddingPx * 2f
        val totalHeight = arcHeightPx + chipSpacingPx + peakHeightPx
        val contentTop = ((layoutHeight - totalHeight) / 2f).coerceAtLeast(0f)
        val centerX = layoutWidth / 2f
        val centerY = contentTop + outerPaddingPx + radiusPx

        val innerDiameterPx = ((radiusPx - strokeWidthPx * 1.22f) * 2f).coerceAtLeast(1f)
        val innerDiameterDp = innerDiameterPx / density.density
        val fontScale = density.fontScale.coerceAtLeast(1f)
        val targetScale = (innerDiameterDp / 230f).coerceIn(0.32f, 1f)
        val maxFontScaleFit = 1.12f / fontScale
        val widthFit = if (readoutPlaceable.width > 0) {
            (innerDiameterPx * 0.88f) / readoutPlaceable.width.toFloat()
        } else {
            1f
        }
        val heightFit = if (readoutPlaceable.height > 0) {
            (innerDiameterPx * 0.78f) / readoutPlaceable.height.toFloat()
        } else {
            1f
        }
        val finalScale = minOf(targetScale, widthFit, heightFit, maxFontScaleFit * targetScale)
            .coerceIn(0.24f, 1f)

        val peakTop = (contentTop + arcHeightPx + chipSpacingPx)
            .roundToInt()
            .coerceAtMost((layoutHeight - peakPlaceable.height).coerceAtLeast(0))
        val peakX = ((layoutWidth - peakPlaceable.width) / 2f).roundToInt()

        layout(layoutWidth, layoutHeight) {
            readoutPlaceable.placeWithLayer(
                x = (centerX - readoutPlaceable.width / 2f).roundToInt(),
                y = (centerY - readoutPlaceable.height / 2f).roundToInt(),
            ) {
                scaleX = finalScale
                scaleY = finalScale
            }
            peakPlaceable.placeRelative(x = peakX, y = peakTop)
        }
    }
}

/**
 * Tiny leaf composable displaying the live dB readout (`64` or `64.2 dB`).
 *
 * Collects a mapped, `distinctUntilChanged()` projection of the fast-path snapshot so
 * it only recomposes when the displayed text or semantic band actually changes.
 */
@Composable
private fun LiveDbReadout(
    snapshot: StateFlow<MeterSnapshot>,
    showDecimal: Boolean,
    formatter: MeterFormatter,
    isDimmed: Boolean,
    valueFontSizeSp: Float,
    unitFontSizeSp: Float,
    modifier: Modifier = Modifier,
) {
    val unit = stringResource(R.string.unit_db)
    val placeholder = stringResource(R.string.value_placeholder)
    val readingFlow = remember(snapshot, showDecimal, formatter, unit, placeholder) {
        snapshot
            .map { snap ->
                val db = snap.currentDb
                if (db.isFinite()) {
                    val clamped = db.coerceIn(MIN_DB, MAX_DB)
                    FormattedLiveReading(
                        valueText = isolateLtr(formatter.formatDbValue(clamped, showDecimal, placeholder)),
                        accessibleDbText = formatter.formatDbWithUnit(clamped, showDecimal, unit, placeholder),
                        band = SoundLevelBand.fromDecibels(clamped),
                    )
                } else {
                    FormattedLiveReading(
                        valueText = placeholder,
                        accessibleDbText = null,
                        band = null,
                    )
                }
            }
            .distinctUntilChanged()
    }
    val initial = remember(snapshot, showDecimal, formatter, unit, placeholder) {
        val db = snapshot.value.currentDb
        if (db.isFinite()) {
            val clamped = db.coerceIn(MIN_DB, MAX_DB)
            FormattedLiveReading(
                valueText = isolateLtr(formatter.formatDbValue(clamped, showDecimal, placeholder)),
                accessibleDbText = formatter.formatDbWithUnit(clamped, showDecimal, unit, placeholder),
                band = SoundLevelBand.fromDecibels(clamped),
            )
        } else {
            FormattedLiveReading(
                valueText = placeholder,
                accessibleDbText = null,
                band = null,
            )
        }
    }
    val reading by readingFlow.collectAsStateWithLifecycle(initialValue = initial)

    val soundColors = SoundMeterTheme.soundLevelColors
    val targetReadoutColor = reading.band
        ?.let { soundColors.colorFor(it) }
        ?: MaterialTheme.colorScheme.onSurfaceVariant
    val readoutColor by animateColorAsState(
        targetValue = targetReadoutColor,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "live_db_readout_color",
    )
    val appliedColor = if (isDimmed) readoutColor.copy(alpha = 0.55f) else readoutColor

    val accessibleDescription = reading.accessibleDbText?.let {
        stringResource(R.string.cd_gauge, it)
    } ?: stringResource(R.string.cd_gauge_empty)

    val baseReadoutStyle = SoundMeterReadoutTextStyles.liveDbReadout
    val valueStyle = baseReadoutStyle.copy(
        fontSize = valueFontSizeSp.sp,
        lineHeight = (valueFontSizeSp * 1.05f).sp,
        // Preserve zero tracking in Arabic so decimal numerals (e.g. `٦٤٫٢`) never wrap.
        letterSpacing = if (baseReadoutStyle.letterSpacing == 0.sp) {
            0.sp
        } else {
            (-1.5f * (valueFontSizeSp / 72f)).sp
        },
    )
    val unitStyle = SoundMeterReadoutTextStyles.liveDbUnit.copy(
        fontSize = unitFontSizeSp.sp,
        lineHeight = (unitFontSizeSp * 1.15f).sp,
    )

    Row(
        modifier = modifier.clearAndSetSemantics {
            contentDescription = accessibleDescription
        },
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = reading.valueText,
            style = valueStyle,
            color = appliedColor,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.alignByBaseline(),
        )
        Text(
            text = unit,
            style = unitStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isDimmed) 0.5f else 0.85f),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.alignByBaseline(),
        )
    }
}

/**
 * Tiny leaf pill displaying the Peak Hold value on the fast path.
 */
@Composable
private fun PeakHoldChip(
    snapshot: StateFlow<MeterSnapshot>,
    showDecimal: Boolean,
    formatter: MeterFormatter,
    isDimmed: Boolean,
) {
    val unit = stringResource(R.string.unit_db)
    val placeholder = stringResource(R.string.value_placeholder)
    val peakLabel = stringResource(R.string.stat_peak_hold)
    val peakFlow = remember(snapshot, showDecimal, formatter, unit, placeholder) {
        snapshot
            .map { snap ->
                val peak = snap.peakHoldDb
                if (peak.isFinite()) {
                    val clamped = peak.coerceIn(MIN_DB, MAX_DB)
                    FormattedPeakReading(
                        valueText = formatter.formatDbValue(clamped, showDecimal, placeholder),
                        hasValue = true,
                        accessiblePeakText = formatter.formatDbWithUnit(clamped, showDecimal, unit, placeholder),
                        band = SoundLevelBand.fromDecibels(clamped),
                    )
                } else {
                    FormattedPeakReading(
                        valueText = placeholder,
                        hasValue = false,
                        accessiblePeakText = placeholder,
                        band = null,
                    )
                }
            }
            .distinctUntilChanged()
    }
    val initial = remember(snapshot, showDecimal, formatter, unit, placeholder) {
        val peak = snapshot.value.peakHoldDb
        if (peak.isFinite()) {
            val clamped = peak.coerceIn(MIN_DB, MAX_DB)
            FormattedPeakReading(
                valueText = formatter.formatDbValue(clamped, showDecimal, placeholder),
                hasValue = true,
                accessiblePeakText = formatter.formatDbWithUnit(clamped, showDecimal, unit, placeholder),
                band = SoundLevelBand.fromDecibels(clamped),
            )
        } else {
            FormattedPeakReading(
                valueText = placeholder,
                hasValue = false,
                accessiblePeakText = placeholder,
                band = null,
            )
        }
    }
    val peak by peakFlow.collectAsStateWithLifecycle(initialValue = initial)

    val soundColors = SoundMeterTheme.soundLevelColors
    val colorSpec = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    val targetContainerColor = peak.band
        ?.let { soundColors.containerColorFor(it) }
        ?: MaterialTheme.colorScheme.surfaceContainerHighest
    val targetContentColor = peak.band
        ?.let { soundColors.onContainerColorFor(it) }
        ?: MaterialTheme.colorScheme.onSurfaceVariant
    val containerColor by animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = colorSpec,
        label = "peak_hold_container_color",
    )
    val contentColor by animateColorAsState(
        targetValue = targetContentColor,
        animationSpec = colorSpec,
        label = "peak_hold_content_color",
    )
    val peakContentDescription = stringResource(R.string.cd_peak_hold, peak.accessiblePeakText)

    Surface(
        shape = MaterialTheme.shapes.full,
        color = containerColor.copy(alpha = if (isDimmed) 0.55f else 1f),
        modifier = Modifier.clearAndSetSemantics {
            contentDescription = peakContentDescription
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = peakLabel,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor.copy(alpha = 0.85f),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            // Keep numeric value and Latin `dB` unit in separate pure-script Text nodes inside
            // an LTR Row so mixed Arabic+Latin shaping/BiDi isolates never clip the trailing `B`.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = peak.valueText,
                        style = SoundMeterReadoutTextStyles.peakHoldValue,
                        color = contentColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.alignByBaseline(),
                    )
                    if (peak.hasValue) {
                        Text(
                            text = unit,
                            style = SoundMeterReadoutTextStyles.peakHoldValue,
                            color = contentColor,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.alignByBaseline(),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Physically LTR time-series level history graph with:
 * - Fixed 0..120 dB Y-axis and subtle horizontal gridlines at 0 / 30 / 60 / 90 / 120 dB.
 * - Vertical semantic gradient stroke + translucent filled area under the curve.
 * - Crisp visual breaks wherever [Float.NaN] gap sentinel markers appear.
 * - Pre-allocated reusable [Path] objects via `drawWithCache` + `rewind()` (zero allocations in draw).
 */
@Composable
internal fun SoundLevelGraphCard(
    snapshot: StateFlow<MeterSnapshot>,
    graphDurationSeconds: Int,
    formatter: MeterFormatter,
    isDimmed: Boolean,
    modifier: Modifier = Modifier,
) {
    val graphTitle = stringResource(R.string.graph_title)
    val durationBadge = stringResource(R.string.graph_duration_badge, isolateLtr(formatter.formatInt(graphDurationSeconds)))
    val graphDescription = stringResource(R.string.cd_graph, formatter.formatInt(graphDurationSeconds))

    val snapshotState = rememberSnapshotState(snapshot)
    val soundColors = SoundMeterTheme.soundLevelColors
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val axisLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val axisLabelStyle = MaterialTheme.typography.labelSmall.withTabularFigures()
    val lineAlpha = if (isDimmed) 0.45f else 1f
    val fillAlpha = if (isDimmed) 0.10f else 0.24f

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = graphTitle,
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = MaterialTheme.shapes.full,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = durationBadge,
                        style = MaterialTheme.typography.labelSmall.withTabularFigures(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
            }

            // Force physical LTR for the chart body & Y-axis labels so time always flows left-to-right.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clearAndSetSemantics {
                            contentDescription = graphDescription
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .widthIn(min = 28.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End,
                    ) {
                        for (level in GRAPH_GRID_LEVELS_DB) {
                            Text(
                                text = isolateLtr(formatter.formatInt(level)),
                                style = axisLabelStyle,
                                color = axisLabelColor,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(1f)
                            .drawWithCache {
                                val linePath = Path()
                                val fillPath = Path()
                                val strokeStyle = Stroke(
                                    width = 2.25.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                )
                                val gridStrokeWidth = 1.dp.toPx()
                                val dashEffect = PathEffect.dashPathEffect(
                                    intervals = floatArrayOf(4.dp.toPx(), 4.dp.toPx()),
                                    phase = 0f,
                                )
                                val dotRadius = 2.dp.toPx()
                                val verticalPadding = 4.dp.toPx()
                                val plotHeight = (size.height - verticalPadding * 2f).coerceAtLeast(1f)
                                val baselineY = verticalPadding + plotHeight

                                val quietColor = soundColors.quiet
                                val moderateColor = soundColors.moderate
                                val loudColor = soundColors.loud

                                val lineBrush = Brush.verticalGradient(
                                    0.0f to loudColor.copy(alpha = lineAlpha),
                                    0.29f to loudColor.copy(alpha = lineAlpha),
                                    0.32f to moderateColor.copy(alpha = lineAlpha),
                                    0.50f to moderateColor.copy(alpha = lineAlpha),
                                    0.54f to quietColor.copy(alpha = lineAlpha),
                                    1.0f to quietColor.copy(alpha = lineAlpha),
                                    startY = verticalPadding,
                                    endY = baselineY,
                                )

                                val fillBrush = Brush.verticalGradient(
                                    0.0f to loudColor.copy(alpha = fillAlpha),
                                    0.29f to moderateColor.copy(alpha = fillAlpha * 0.8f),
                                    0.52f to quietColor.copy(alpha = fillAlpha * 0.65f),
                                    1.0f to Color.Transparent,
                                    startY = verticalPadding,
                                    endY = baselineY,
                                )

                                val gridY = FloatArray(GRAPH_GRID_LEVELS_DB.size) { idx ->
                                    val fraction = (GRAPH_GRID_LEVELS_DB[idx] - MIN_DB) / DB_SPAN
                                    baselineY - fraction * plotHeight
                                }

                                onDrawBehind {
                                    // Horizontal gridlines (0, 30, 60, 90, 120 dB).
                                    for (i in gridY.indices) {
                                        val y = gridY[i]
                                        val isBaseline = i == gridY.lastIndex
                                        drawLine(
                                            color = gridColor,
                                            start = Offset(0f, y),
                                            end = Offset(size.width, y),
                                            strokeWidth = gridStrokeWidth,
                                            pathEffect = if (isBaseline) null else dashEffect,
                                        )
                                    }

                                    val snap = snapshotState.value
                                    val samples = snap.graphSamples
                                    if (samples.isEmpty()) return@onDrawBehind

                                    val capacity = snap.graphCapacity.coerceAtLeast(samples.size).coerceAtLeast(2)
                                    val stepX = size.width / (capacity - 1).toFloat()
                                    val startIndex = capacity - samples.size

                                    linePath.rewind()
                                    fillPath.rewind()

                                    var inSegment = false
                                    var segmentStartX = 0f
                                    var segmentPoints = 0
                                    var lastX = 0f
                                    var lastY = 0f
                                    var lastDb = 0f

                                    for (i in samples.indices) {
                                        val value = samples[i]
                                        val x = (startIndex + i) * stepX
                                        if (value.isFinite()) {
                                            val clamped = value.coerceIn(MIN_DB, MAX_DB)
                                            val y = baselineY - ((clamped - MIN_DB) / DB_SPAN) * plotHeight
                                            if (!inSegment) {
                                                linePath.moveTo(x, y)
                                                fillPath.moveTo(x, baselineY)
                                                fillPath.lineTo(x, y)
                                                segmentStartX = x
                                                segmentPoints = 1
                                                inSegment = true
                                            } else {
                                                linePath.lineTo(x, y)
                                                fillPath.lineTo(x, y)
                                                segmentPoints++
                                            }
                                            lastX = x
                                            lastY = y
                                            lastDb = clamped
                                        } else if (inSegment) {
                                            if (segmentPoints == 1) {
                                                drawCircle(
                                                    color = soundColors.colorForDb(lastDb).copy(alpha = lineAlpha),
                                                    radius = dotRadius,
                                                    center = Offset(lastX, lastY),
                                                )
                                            } else {
                                                fillPath.lineTo(lastX, baselineY)
                                                fillPath.lineTo(segmentStartX, baselineY)
                                                fillPath.close()
                                            }
                                            inSegment = false
                                            segmentPoints = 0
                                        }
                                    }

                                    if (inSegment) {
                                        if (segmentPoints == 1) {
                                            drawCircle(
                                                color = soundColors.colorForDb(lastDb).copy(alpha = lineAlpha),
                                                radius = dotRadius,
                                                center = Offset(lastX, lastY),
                                            )
                                        } else {
                                            fillPath.lineTo(lastX, baselineY)
                                            fillPath.lineTo(segmentStartX, baselineY)
                                            fillPath.close()
                                        }
                                    }

                                    drawPath(path = fillPath, brush = fillBrush)
                                    drawPath(path = linePath, brush = lineBrush, style = strokeStyle)
                                }
                            },
                    )
                }
            }
        }
    }
}
