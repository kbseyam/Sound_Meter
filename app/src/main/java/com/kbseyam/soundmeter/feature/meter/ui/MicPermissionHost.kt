package com.kbseyam.soundmeter.feature.meter.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.kbseyam.soundmeter.feature.meter.domain.MicPermissionState

/**
 * Holds explicit user-triggered callbacks for the 3-state `RECORD_AUDIO` permission flow.
 */
internal class MicPermissionActions(
    val requestPermission: () -> Unit,
    val openAppSettings: () -> Unit,
    val resolveRevokedPermission: () -> Unit,
)

/**
 * Evaluates `RECORD_AUDIO` dynamically without caching grant state in memory.
 *
 * Uses [sawRationale] and [consecutiveSilentDenials] solely to distinguish:
 * - an untouched initial launch or a single dismissed first-time dialog (`DENIED`)
 * - from permanent denial after a rationale cycle or repeated non-rationale denials
 *   (`PERMANENTLY_DENIED`).
 */
internal fun evaluateMicPermissionState(
    context: Context,
    sawRationale: Boolean,
    consecutiveSilentDenials: Int,
): MicPermissionState {
    val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO,
    ) == PackageManager.PERMISSION_GRANTED
    if (granted) return MicPermissionState.GRANTED

    val shouldShowRationale = context.shouldShowMicRationale()
    return when {
        shouldShowRationale -> MicPermissionState.DENIED
        sawRationale || consecutiveSilentDenials >= 2 -> MicPermissionState.PERMANENTLY_DENIED
        else -> MicPermissionState.DENIED
    }
}

private fun Context.shouldShowMicRationale(): Boolean {
    val activity = findActivity() ?: return false
    return ActivityCompat.shouldShowRequestPermissionRationale(
        activity,
        Manifest.permission.RECORD_AUDIO,
    )
}

/**
 * Unwraps nested [ContextWrapper] instances to locate the hosting [Activity], or `null` in previews.
 */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Opens Android's Application Details Settings screen for this package so the user can
 * re-enable a permanently denied microphone permission.
 */
private fun openApplicationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        if (context !is Activity) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
    try {
        context.startActivity(intent)
    } catch (_: android.content.ActivityNotFoundException) {
        // Ignore on devices/profiles without a Settings handler.
    }
}

/**
 * Observes `RECORD_AUDIO` freshly on every `ON_RESUME` (including initial launch and return from
 * system settings) and inside the permission request callback, pushing the 3-state result to
 * [onPermissionStateChanged].
 *
 * Never caches grant state and never auto-loops permission requests.
 * Safe no-op inside Compose Previews (`LocalInspectionMode.current == true`).
 */
@Composable
internal fun rememberMicPermissionActions(
    onPermissionStateChanged: (MicPermissionState) -> Unit,
): MicPermissionActions {
    if (LocalInspectionMode.current) {
        return remember {
            MicPermissionActions(
                requestPermission = {},
                openAppSettings = {},
                resolveRevokedPermission = {},
            )
        }
    }

    val context = LocalContext.current
    val currentCallback by rememberUpdatedState(onPermissionStateChanged)
    var sawRationale by rememberSaveable { mutableStateOf(false) }
    var consecutiveSilentDenials by rememberSaveable { mutableIntStateOf(0) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { isGranted ->
        if (isGranted) {
            sawRationale = false
            consecutiveSilentDenials = 0
            currentCallback(MicPermissionState.GRANTED)
        } else {
            val showingRationale = context.shouldShowMicRationale()
            if (showingRationale) {
                sawRationale = true
            } else {
                consecutiveSilentDenials += 1
            }
            currentCallback(
                evaluateMicPermissionState(
                    context = context,
                    sawRationale = sawRationale,
                    consecutiveSilentDenials = consecutiveSilentDenials,
                ),
            )
        }
    }

    // Re-check freshly on initial composition's ON_RESUME and on every subsequent resume.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val freshState = evaluateMicPermissionState(
            context = context,
            sawRationale = sawRationale,
            consecutiveSilentDenials = consecutiveSilentDenials,
        )
        when (freshState) {
            MicPermissionState.GRANTED -> {
                sawRationale = false
                consecutiveSilentDenials = 0
            }
            MicPermissionState.DENIED -> {
                if (context.shouldShowMicRationale()) {
                    sawRationale = true
                }
            }
            MicPermissionState.PERMANENTLY_DENIED -> Unit
        }
        currentCallback(freshState)
    }

    return remember(context, launcher) {
        MicPermissionActions(
            requestPermission = {
                val freshState = evaluateMicPermissionState(
                    context = context,
                    sawRationale = sawRationale,
                    consecutiveSilentDenials = consecutiveSilentDenials,
                )
                if (freshState == MicPermissionState.GRANTED) {
                    sawRationale = false
                    consecutiveSilentDenials = 0
                    currentCallback(MicPermissionState.GRANTED)
                } else {
                    launcher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            openAppSettings = {
                openApplicationSettings(context)
            },
            resolveRevokedPermission = {
                val freshState = evaluateMicPermissionState(
                    context = context,
                    sawRationale = sawRationale,
                    consecutiveSilentDenials = consecutiveSilentDenials,
                )
                currentCallback(freshState)
                when (freshState) {
                    MicPermissionState.DENIED -> {
                        launcher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                    MicPermissionState.PERMANENTLY_DENIED,
                    MicPermissionState.GRANTED,
                    -> {
                        // Fall back to app settings when permanently denied or when a
                        // SecurityException occurred despite the runtime flag reading GRANTED.
                        openApplicationSettings(context)
                    }
                }
            },
        )
    }
}
