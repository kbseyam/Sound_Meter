package com.kbseyam.soundmeter.feature.meter.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kbseyam.soundmeter.R
import com.kbseyam.soundmeter.core.audio.AudioErrorReason
import com.kbseyam.soundmeter.core.ui.components.ExpressiveContainedLoadingIndicator
import com.kbseyam.soundmeter.core.ui.components.ExpressiveIndicatorShapes
import com.kbseyam.soundmeter.core.ui.theme.SoundMeterTheme
import com.kbseyam.soundmeter.feature.meter.domain.MicPermissionState

/**
 * Shared centered card shell for inline meter status states (permission, loading, error).
 * Keeps inner copy, badges, and animations custom via [content].
 */
@Composable
private fun MeterStatusCard(
    compact: Boolean,
    modifier: Modifier = Modifier,
    maxWidth: Dp = 420.dp,
    shape: Shape = MaterialTheme.shapes.extraLarge,
    tonalElevation: Dp = 0.dp,
    horizontalPadding: Dp = if (compact) 20.dp else 24.dp,
    verticalPadding: Dp = if (compact) 16.dp else 28.dp,
    verticalSpacing: Dp = if (compact) 8.dp else 12.dp,
    animateSize: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val columnModifier = Modifier
        .padding(horizontal = horizontalPadding, vertical = verticalPadding)
        .let { base ->
            if (animateSize) {
                base.animateContentSize(animationSpec = MaterialTheme.motionScheme.fastSpatialSpec())
            } else {
                base
            }
        }
    Surface(
        modifier = modifier
            .widthIn(max = maxWidth)
            .fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = tonalElevation,
    ) {
        Column(
            modifier = columnModifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(verticalSpacing),
            content = content,
        )
    }
}

/**
 * Responsive primary CTA button shared by meter status cards.
 */
@Composable
private fun MeterStatusActionButton(
    label: String,
    onClick: () -> Unit,
    compact: Boolean,
) {
    val buttonHeight = if (compact) {
        ButtonDefaults.MinHeight
    } else {
        ButtonDefaults.MediumContainerHeight
    }
    Button(
        onClick = onClick,
        shapes = ButtonDefaults.shapesFor(buttonHeight),
        contentPadding = ButtonDefaults.contentPaddingFor(buttonHeight),
        modifier = Modifier.heightIn(min = buttonHeight),
    ) {
        Text(
            text = label,
            style = ButtonDefaults.textStyleFor(buttonHeight),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Calm expressive inline card guiding the user through denied or permanently denied
 * microphone permission states using `MaterialShapes` via `core/ui/components`.
 */
@Composable
internal fun MicPermissionCard(
    permissionState: MicPermissionState,
    onGrantPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val isPermanent = permissionState == MicPermissionState.PERMANENTLY_DENIED
    val badgeShape = ExpressiveIndicatorShapes.toShape(ExpressiveIndicatorShapes.permissionBadgePolygon)
    val motionScheme = MaterialTheme.motionScheme
    val colorSpec = motionScheme.fastEffectsSpec<Color>()
    val sizeSpec = motionScheme.fastSpatialSpec<IntSize>()

    val containerColor by animateColorAsState(
        targetValue = if (isPermanent) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
        animationSpec = colorSpec,
        label = "permission_badge_container",
    )
    val onContainerColor by animateColorAsState(
        targetValue = if (isPermanent) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onPrimaryContainer
        },
        animationSpec = colorSpec,
        label = "permission_badge_content",
    )

    MeterStatusCard(
        compact = compact,
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLargeIncreased,
        tonalElevation = 1.dp,
        horizontalPadding = if (compact) 20.dp else 28.dp,
        verticalPadding = if (compact) 16.dp else 32.dp,
        animateSize = true,
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 56.dp else 88.dp)
                .clip(badgeShape)
                .background(containerColor),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = isPermanent,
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
                label = "permission_badge_icon",
            ) { permanent ->
                Icon(
                    painter = painterResource(
                        if (permanent) R.drawable.ic_mic_off_24 else R.drawable.ic_mic_24,
                    ),
                    contentDescription = stringResource(R.string.cd_permission_badge),
                    tint = onContainerColor,
                    modifier = Modifier.size(if (compact) 26.dp else 38.dp),
                )
            }
        }

        if (!compact) {
            Spacer(modifier = Modifier.height(4.dp))
        }

        AnimatedContent(
            targetState = isPermanent,
            transitionSpec = {
                fadeIn(motionScheme.defaultEffectsSpec()) togetherWith
                    fadeOut(motionScheme.fastEffectsSpec()) using
                    SizeTransform(clip = false) { _, _ -> sizeSpec }
            },
            label = "permission_card_copy",
        ) { permanent ->
            val titleRes = if (permanent) {
                R.string.permission_permanent_title
            } else {
                R.string.permission_denied_title
            }
            val bodyRes = if (permanent) {
                R.string.permission_permanent_body
            } else {
                R.string.permission_denied_body
            }
            val actionRes = if (permanent) {
                R.string.action_open_app_settings
            } else {
                R.string.action_grant_permission
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
            ) {
                Text(
                    text = stringResource(titleRes),
                    style = if (compact) {
                        MaterialTheme.typography.titleLargeEmphasized
                    } else {
                        MaterialTheme.typography.headlineSmallEmphasized
                    },
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = stringResource(bodyRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                if (!compact) {
                    Spacer(modifier = Modifier.height(8.dp))
                }

                MeterStatusActionButton(
                    label = stringResource(actionRes),
                    onClick = if (permanent) onOpenAppSettings else onGrantPermission,
                    compact = compact,
                )
            }
        }
    }
}

/**
 * Expressive loading / auto-retry status card displaying [ExpressiveContainedLoadingIndicator].
 */
@Composable
internal fun MicLoadingCard(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val motionScheme = MaterialTheme.motionScheme
    val sizeSpec = motionScheme.fastSpatialSpec<IntSize>()

    MeterStatusCard(
        compact = compact,
        modifier = modifier,
        maxWidth = 400.dp,
        verticalSpacing = if (compact) 8.dp else 14.dp,
        animateSize = true,
    ) {
        ExpressiveContainedLoadingIndicator(
            modifier = Modifier.size(if (compact) 48.dp else 64.dp),
        )
        AnimatedContent(
            targetState = title,
            transitionSpec = {
                fadeIn(motionScheme.fastEffectsSpec()) togetherWith
                    fadeOut(motionScheme.fastEffectsSpec()) using
                    SizeTransform(clip = false) { _, _ -> sizeSpec }
            },
            label = "loading_card_title",
        ) { currentTitle ->
            Text(
                text = currentTitle,
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
        AnimatedContent(
            targetState = body,
            transitionSpec = {
                fadeIn(motionScheme.fastEffectsSpec()) togetherWith
                    fadeOut(motionScheme.fastEffectsSpec()) using
                    SizeTransform(clip = false) { _, _ -> sizeSpec }
            },
            label = "loading_card_body",
        ) { currentBody ->
            Text(
                text = currentBody,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Recoverable error card shown after automatic retries are exhausted, using `MaterialShapes`
 * via `core/ui/components` and a manual Retry CTA.
 */
@Composable
internal fun MicErrorCard(
    reason: AudioErrorReason,
    isPermissionPermanentlyDenied: Boolean,
    onRetry: () -> Unit,
    onGrantPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val isPermissionError = reason == AudioErrorReason.PERMISSION_DENIED
    val badgeShape = ExpressiveIndicatorShapes.toShape(ExpressiveIndicatorShapes.errorBadgePolygon)
    val messageRes = when (reason) {
        AudioErrorReason.PERMISSION_DENIED -> R.string.error_permission_revoked
        AudioErrorReason.INITIALIZATION_FAILED -> R.string.error_init_failed
        AudioErrorReason.READ_ERROR -> R.string.error_read_failed
        AudioErrorReason.INTERRUPTED -> R.string.error_interrupted
    }
    val actionLabelRes = when {
        isPermissionError && isPermissionPermanentlyDenied -> R.string.action_open_app_settings
        isPermissionError -> R.string.action_grant_permission
        else -> R.string.action_retry
    }
    val haptics = LocalHapticFeedback.current
    val actionClick = when {
        isPermissionError && isPermissionPermanentlyDenied -> onOpenAppSettings
        isPermissionError -> onGrantPermission
        else -> {
            {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onRetry()
            }
        }
    }

    MeterStatusCard(
        compact = compact,
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 52.dp else 76.dp)
                .clip(badgeShape)
                .background(MaterialTheme.colorScheme.errorContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_error_outline_24),
                contentDescription = stringResource(R.string.cd_error_badge),
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(if (compact) 24.dp else 34.dp),
            )
        }

        Text(
            text = stringResource(R.string.error_title),
            style = MaterialTheme.typography.titleLargeEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )

        Text(
            text = stringResource(messageRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        if (!compact) {
            Spacer(modifier = Modifier.height(4.dp))
        }

        MeterStatusActionButton(
            label = stringResource(actionLabelRes),
            onClick = actionClick,
            compact = compact,
        )
    }
}

@Preview(
    name = "MicPermissionCard — Compact 360dp EN (1.3x)",
    showBackground = true,
    widthDp = 360,
    fontScale = 1.3f,
)
@Composable
private fun MicPermissionCardCompactEnPreview() {
    SoundMeterTheme(darkTheme = false) {
        Box(modifier = Modifier.padding(16.dp), contentAlignment = Alignment.Center) {
            MicPermissionCard(
                permissionState = MicPermissionState.PERMANENTLY_DENIED,
                onGrantPermission = {},
                onOpenAppSettings = {},
            )
        }
    }
}

@Preview(
    name = "MicPermissionCard — Compact 360dp AR (1.3x)",
    locale = "ar",
    showBackground = true,
    widthDp = 360,
    fontScale = 1.3f,
)
@Composable
private fun MicPermissionCardCompactArPreview() {
    SoundMeterTheme(darkTheme = false) {
        Box(modifier = Modifier.padding(16.dp), contentAlignment = Alignment.Center) {
            MicPermissionCard(
                permissionState = MicPermissionState.PERMANENTLY_DENIED,
                onGrantPermission = {},
                onOpenAppSettings = {},
            )
        }
    }
}
