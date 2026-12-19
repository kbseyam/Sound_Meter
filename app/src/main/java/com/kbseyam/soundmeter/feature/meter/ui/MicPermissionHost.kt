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
)

/**
 * Evaluates `RECORD_AUDIO` dynamically without caching grant state in memory.
 *
 * Uses [hasCompletedRequest] solely to distinguish an untouched initial launch
 * (`!shouldShowRequestPermissionRationale`) from permanent denial after a request.
 */
internal fun evaluateMicPermissionState(
    context: Context,
    hasCompletedRequest: Boolean,
): MicPermissionState {
    val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO,
    ) == PackageManager.PERMISSION_GRANTED
    if (granted) return MicPermissionState.GRANTED

    val activity = context.findActivity()
    val shouldShowRationale = activity?.let {
        ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.RECORD_AUDIO)
    } ?: false

    return when {
        shouldShowRationale -> MicPermissionState.DENIED
        hasCompletedRequest -> MicPermissionState.PERMANENTLY_DENIED
        else -> MicPermissionState.DENIED
    }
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
    runCatching { context.startActivity(intent) }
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
            )
        }
    }

    val context = LocalContext.current
    val currentCallback by rememberUpdatedState(onPermissionStateChanged)
    var hasCompletedRequest by rememberSaveable { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { isGranted ->
        if (!isGranted) {
            hasCompletedRequest = true
        }
        val state = if (isGranted) {
            MicPermissionState.GRANTED
        } else {
            evaluateMicPermissionState(context, hasCompletedRequest = true)
        }
        currentCallback(state)
    }

    // Re-check freshly on initial composition's ON_RESUME and on every subsequent resume.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        currentCallback(evaluateMicPermissionState(context, hasCompletedRequest))
    }

    return remember(context, launcher) {
        MicPermissionActions(
            requestPermission = {
                val freshState = evaluateMicPermissionState(context, hasCompletedRequest)
                if (freshState == MicPermissionState.GRANTED) {
                    currentCallback(MicPermissionState.GRANTED)
                } else {
                    launcher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            openAppSettings = {
                openApplicationSettings(context)
            },
        )
    }
}
