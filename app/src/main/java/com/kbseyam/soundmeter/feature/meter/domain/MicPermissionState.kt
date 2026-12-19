package com.kbseyam.soundmeter.feature.meter.domain

/**
 * Freshly evaluated runtime status of `RECORD_AUDIO` permission pushed from the UI layer.
 *
 * Never cache grant state permanently across process/resume boundaries — always re-evaluate
 * on launch, permission request callback, and every `ON_RESUME`.
 */
enum class MicPermissionState {
    GRANTED,
    DENIED,
    PERMANENTLY_DENIED,
}
