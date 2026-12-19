package com.kbseyam.soundmeter.core.lifecycle

import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/**
 * Exposes process-level foreground/background transitions for consumers that must
 * pause or resume work independently of Activity configuration changes.
 */
class ObserveAppForegroundUseCase @Inject constructor(
    private val appForegroundObserver: AppForegroundObserver,
) {
    operator fun invoke(): Flow<Boolean> = appForegroundObserver.isForeground
}
