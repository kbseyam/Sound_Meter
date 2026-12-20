package com.kbseyam.soundmeter.navigation

import android.view.RoundedCorner
import android.view.View
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.material3.HorizontalSharedAxisNavigationTransitions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.NavigationBackHandler
import androidx.navigation3.scene.SceneInfo
import androidx.navigation3.scene.SinglePaneSceneStrategy
import androidx.navigation3.scene.rememberNavigationEventState
import androidx.navigation3.scene.rememberSceneState
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.NavigationEventState
import com.kbseyam.soundmeter.feature.meter.ui.MeterScreen
import com.kbseyam.soundmeter.feature.meter.ui.MeterViewModel
import com.kbseyam.soundmeter.feature.settings.ui.SettingsScreen
import com.kbseyam.soundmeter.feature.settings.ui.SettingsViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.time.Duration.Companion.milliseconds

private val FALLBACK_CORNER_RADIUS = 28.dp
private val PREDICTIVE_BACK_SETTLE_DELAY = 350.milliseconds
private const val SHARED_AXIS_SLIDE_FRACTION = 0.30f
private const val SHARED_AXIS_FADE_OUT_MS = 90
private const val SHARED_AXIS_FADE_IN_MS = 210
private const val BACKWARD_TARGET_Z_INDEX = -10f

/**
 * Top-level Navigation 3 graph for Sound Meter.
 *
 * Key guarantees:
 * - Uses Navigation 3's built-in state-hoisted Predictive Back APIs (`rememberSceneState`,
 *   `rememberNavigationEventState`, `NavigationBackHandler`) with a strict 1:1 handler binding
 *   and zero manual `NavigationEventDispatcher`.
 * - Uses a sequential horizontal shared-axis transition (`30%` physical X slide driven by
 *   `MaterialTheme.motionScheme.defaultSpatialSpec()`, non-overlapping `90ms` fade-out then
 *   `210ms` fade-in) over a solid `colorScheme.background` backdrop to eliminate ghosting and
 *   surface flashes, while retaining Material 3 `1.6.0-alpha03`
 *   [HorizontalSharedAxisNavigationTransitions.predictiveBackTransform] for live gesture drags.
 * - Clips both `MeterRoute` and `SettingsRoute` to physical display corner radii (API 31+
 *   [RoundedCorner], falling back to `28.dp` on square/emulator displays) inside `graphicsLayer`
 *   while a Predictive Back gesture is active and settling — avoiding sharp 90° corners with zero
 *   per-frame recomposition.
 * - Hoists [MeterViewModel] to the navigation host scope (Activity-scoped) so it survives
 *   Settings navigation and reacts deterministically when [SettingsRoute] enters or leaves
 *   the top of the back stack — immune to cancelled Predictive Back gestures.
 * - Scopes [SettingsViewModel] to the [SettingsRoute] `NavEntry` via
 *   [rememberViewModelStoreNavEntryDecorator] so it clears cleanly when Settings closes.
 * - Keeps `feature/meter` and `feature/settings` completely decoupled.
 */
@Composable
fun AppNavigation(
    modifier: Modifier = Modifier,
) {
    val meterViewModel: MeterViewModel = hiltViewModel()
    val backStack = rememberNavBackStack(SoundMeterSavedStateConfiguration, MeterRoute)

    val isSettingsOpen = backStack.lastOrNull() == SettingsRoute
    LaunchedEffect(isSettingsOpen) {
        meterViewModel.onSettingsVisibilityChanged(isSettingsOpen)
    }

    val density = LocalDensity.current
    val backgroundColor = MaterialTheme.colorScheme.background
    val slideSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val scrimColor = HorizontalSharedAxisNavigationTransitions.scrimColor
    val deviceCornerShape = rememberDeviceCornerShape()

    val onBack: () -> Unit = {
        if (backStack.size > 1) {
            backStack.removeLastOrNull()
        }
    }

    val navEventStateRef = remember {
        object {
            var value: NavigationEventState<SceneInfo<NavKey>>? = null
        }
    }
    val holdClipAfterGesture = remember { mutableStateOf(false) }

    val entries = rememberDecoratedNavEntries(
        backStack = backStack,
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        entryProvider = entryProvider {
            entry<MeterRoute> {
                val uiState by meterViewModel.uiState.collectAsStateWithLifecycle()
                MeterScreen(
                    uiState = uiState,
                    snapshot = meterViewModel.snapshot,
                    onTogglePause = meterViewModel::toggleManualPause,
                    onReset = meterViewModel::resetSession,
                    onRetry = meterViewModel::retryCapture,
                    onPermissionStateChanged = meterViewModel::onPermissionStateChanged,
                    onOpenSettings = dropUnlessResumed {
                        if (backStack.lastOrNull() != SettingsRoute) {
                            backStack.add(SettingsRoute)
                        }
                    },
                    modifier = Modifier.predictiveBackCornerClip(
                        navigationEventStateProvider = { navEventStateRef.value },
                        holdClipAfterGesture = holdClipAfterGesture,
                        cornerShape = deviceCornerShape,
                    ),
                )
            }

            entry<SettingsRoute> {
                val settingsViewModel: SettingsViewModel = hiltViewModel()
                val uiState by settingsViewModel.uiState.collectAsStateWithLifecycle()
                SettingsScreen(
                    uiState = uiState,
                    onBack = dropUnlessResumed {
                        if (backStack.size > 1) {
                            backStack.removeLastOrNull()
                        }
                    },
                    onResponseModeSelected = settingsViewModel::updateResponseMode,
                    onCalibrationOffsetChanged = settingsViewModel::updateCalibrationOffset,
                    onResetCalibration = settingsViewModel::resetCalibration,
                    onGraphDurationSelected = settingsViewModel::updateGraphDuration,
                    onShowDecimalChanged = settingsViewModel::updateShowDecimal,
                    onThemeModeSelected = settingsViewModel::updateThemeMode,
                    onKeepScreenOnChanged = settingsViewModel::updateKeepScreenOn,
                    modifier = Modifier.predictiveBackCornerClip(
                        navigationEventStateProvider = { navEventStateRef.value },
                        holdClipAfterGesture = holdClipAfterGesture,
                        cornerShape = deviceCornerShape,
                    ),
                )
            }
        },
    )

    val sceneState = rememberSceneState(
        entries = entries,
        sceneStrategies = listOf(SinglePaneSceneStrategy()),
        onBack = onBack,
    )
    val navigationEventState = rememberNavigationEventState(sceneState)
    navEventStateRef.value = navigationEventState

    LaunchedEffect(navigationEventState) {
        snapshotFlow {
            navigationEventState.transitionState is NavigationEventTransitionState.InProgress
        }
            .distinctUntilChanged()
            .collectLatest { inProgress ->
                if (inProgress) {
                    holdClipAfterGesture.value = true
                } else if (holdClipAfterGesture.value) {
                    delay(PREDICTIVE_BACK_SETTLE_DELAY)
                    holdClipAfterGesture.value = false
                }
            }
    }

    NavigationBackHandler(
        sceneState = sceneState,
        state = navigationEventState,
        onBackCompleted = onBack,
    )

    NavDisplay(
        sceneState = sceneState,
        navigationEventState = navigationEventState,
        modifier = modifier.background(backgroundColor),
        transitionSpec = {
            sharedAxisForwardTransform(slideSpec)
        },
        popTransitionSpec = {
            sharedAxisBackwardTransform(slideSpec)
        },
        predictivePopTransformSpec = { backEvent ->
            HorizontalSharedAxisNavigationTransitions.predictiveBackTransform(
                backEvent = backEvent,
                density = density,
                scrimColor = scrimColor,
            )
        },
    )
}

/**
 * Sequential horizontal shared-axis forward transition (physical right-to-left).
 * Fades out the exiting destination completely before fading in the entering destination
 * so the two screens never appear semi-transparent simultaneously.
 */
private fun sharedAxisForwardTransform(
    slideSpec: FiniteAnimationSpec<IntOffset>,
): ContentTransform {
    val enter = slideInHorizontally(
        animationSpec = slideSpec,
        initialOffsetX = { width -> (width * SHARED_AXIS_SLIDE_FRACTION).toInt() },
    ) + fadeIn(
        animationSpec = tween(
            durationMillis = SHARED_AXIS_FADE_IN_MS,
            delayMillis = SHARED_AXIS_FADE_OUT_MS,
            easing = LinearOutSlowInEasing,
        ),
    )
    val exit = slideOutHorizontally(
        animationSpec = slideSpec,
        targetOffsetX = { width -> (-width * SHARED_AXIS_SLIDE_FRACTION).toInt() },
    ) + fadeOut(
        animationSpec = tween(
            durationMillis = SHARED_AXIS_FADE_OUT_MS,
            easing = FastOutLinearInEasing,
        ),
    )
    return enter togetherWith exit
}

/**
 * Sequential horizontal shared-axis backward transition (physical left-to-right).
 * Matches [sharedAxisForwardTransform] in reverse with non-overlapping fades.
 */
private fun sharedAxisBackwardTransform(
    slideSpec: FiniteAnimationSpec<IntOffset>,
): ContentTransform {
    val enter = slideInHorizontally(
        animationSpec = slideSpec,
        initialOffsetX = { width -> (-width * SHARED_AXIS_SLIDE_FRACTION).toInt() },
    ) + fadeIn(
        animationSpec = tween(
            durationMillis = SHARED_AXIS_FADE_IN_MS,
            delayMillis = SHARED_AXIS_FADE_OUT_MS,
            easing = LinearOutSlowInEasing,
        ),
    )
    val exit = slideOutHorizontally(
        animationSpec = slideSpec,
        targetOffsetX = { width -> (width * SHARED_AXIS_SLIDE_FRACTION).toInt() },
    ) + fadeOut(
        animationSpec = tween(
            durationMillis = SHARED_AXIS_FADE_OUT_MS,
            easing = FastOutLinearInEasing,
        ),
    )
    return (enter togetherWith exit).apply {
        targetContentZIndex = BACKWARD_TARGET_Z_INDEX
    }
}

/**
 * Reads physical display corner radii via API 31+ [RoundedCorner] insets, falling back to
 * [FALLBACK_CORNER_RADIUS] (`28.dp`, matching Material 3 `ExtraLarge`) when all four corners
 * report `0` px (e.g., square displays or emulators). Uses [AbsoluteRoundedCornerShape] because
 * [RoundedCorner] positions are physical left/right corners and must not mirror under RTL.
 */
@Composable
private fun rememberDeviceCornerShape(): Shape {
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val fallbackRadiusPx = with(density) { FALLBACK_CORNER_RADIUS.toPx() }
    var attachedInsets by remember(view) { mutableStateOf(view.rootWindowInsets) }

    DisposableEffect(view) {
        val currentInsets = view.rootWindowInsets
        if (currentInsets != null && currentInsets != attachedInsets) {
            attachedInsets = currentInsets
        }
        val listener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                attachedInsets = v.rootWindowInsets
            }

            override fun onViewDetachedFromWindow(v: View) = Unit
        }
        view.addOnAttachStateChangeListener(listener)
        onDispose {
            view.removeOnAttachStateChangeListener(listener)
        }
    }

    return remember(view, attachedInsets, configuration, fallbackRadiusPx) {
        val insets = view.rootWindowInsets ?: attachedInsets
        val topLeft = insets?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0
        val topRight = insets?.getRoundedCorner(RoundedCorner.POSITION_TOP_RIGHT)?.radius ?: 0
        val bottomRight = insets?.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius ?: 0
        val bottomLeft = insets?.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0

        val hasPhysicalCorners = topLeft > 0 || topRight > 0 || bottomRight > 0 || bottomLeft > 0
        if (hasPhysicalCorners) {
            AbsoluteRoundedCornerShape(
                topLeft = topLeft.coerceAtLeast(0).toFloat(),
                topRight = topRight.coerceAtLeast(0).toFloat(),
                bottomRight = bottomRight.coerceAtLeast(0).toFloat(),
                bottomLeft = bottomLeft.coerceAtLeast(0).toFloat(),
            )
        } else {
            AbsoluteRoundedCornerShape(fallbackRadiusPx)
        }
    }
}

/**
 * Clips content in the Layer/Draw phase while a Predictive Back gesture is active or settling,
 * keeping recomposition out of the gesture loop.
 */
private fun Modifier.predictiveBackCornerClip(
    navigationEventStateProvider: () -> NavigationEventState<*>?,
    holdClipAfterGesture: State<Boolean>,
    cornerShape: Shape,
): Modifier = this.graphicsLayer {
    val inGesture = navigationEventStateProvider()?.transitionState is
        NavigationEventTransitionState.InProgress
    shape = cornerShape
    clip = inGesture || holdClipAfterGesture.value
}
