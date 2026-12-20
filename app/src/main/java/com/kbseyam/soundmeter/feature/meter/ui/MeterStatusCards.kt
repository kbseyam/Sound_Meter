package com.kbseyam.soundmeter.feature.meter.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kbseyam.soundmeter.R
import com.kbseyam.soundmeter.core.audio.AudioErrorReason
import com.kbseyam.soundmeter.core.ui.components.ExpressiveContainedLoadingIndicator
import com.kbseyam.soundmeter.core.ui.components.ExpressiveIndicatorShapes
import com.kbseyam.soundmeter.feature.meter.domain.MicPermissionState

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
    val iconRes = if (isPermanent) R.drawable.ic_mic_off_24 else R.drawable.ic_mic_24
    val titleRes = if (isPermanent) {
        R.string.permission_permanent_title
    } else {
        R.string.permission_denied_title
    }
    val bodyRes = if (isPermanent) {
        R.string.permission_permanent_body
    } else {
        R.string.permission_denied_body
    }
    val actionRes = if (isPermanent) {
        R.string.action_open_app_settings
    } else {
        R.string.action_grant_permission
    }
    val containerColor = if (isPermanent) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val onContainerColor = if (isPermanent) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }

    Surface(
        modifier = modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = if (compact) 20.dp else 28.dp,
                vertical = if (compact) 16.dp else 32.dp,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 56.dp else 88.dp)
                    .clip(badgeShape)
                    .background(containerColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = stringResource(R.string.cd_permission_badge),
                    tint = onContainerColor,
                    modifier = Modifier.size(if (compact) 26.dp else 38.dp),
                )
            }

            if (!compact) {
                Spacer(modifier = Modifier.height(4.dp))
            }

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

            Button(
                onClick = if (isPermanent) onOpenAppSettings else onGrantPermission,
            ) {
                Text(text = stringResource(actionRes))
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
    Surface(
        modifier = modifier
            .widthIn(max = 400.dp)
            .fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = if (compact) 20.dp else 24.dp,
                vertical = if (compact) 16.dp else 28.dp,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 14.dp),
        ) {
            ExpressiveContainedLoadingIndicator(
                modifier = Modifier.size(if (compact) 48.dp else 64.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = body,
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
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val badgeShape = ExpressiveIndicatorShapes.toShape(ExpressiveIndicatorShapes.errorBadgePolygon)
    val messageRes = when (reason) {
        AudioErrorReason.PERMISSION_DENIED -> R.string.error_permission_revoked
        AudioErrorReason.INITIALIZATION_FAILED -> R.string.error_init_failed
        AudioErrorReason.READ_ERROR -> R.string.error_read_failed
        AudioErrorReason.INTERRUPTED -> R.string.error_interrupted
    }

    Surface(
        modifier = modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = if (compact) 20.dp else 24.dp,
                vertical = if (compact) 16.dp else 28.dp,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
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

            Button(onClick = onRetry) {
                Text(text = stringResource(R.string.action_retry))
            }
        }
    }
}
