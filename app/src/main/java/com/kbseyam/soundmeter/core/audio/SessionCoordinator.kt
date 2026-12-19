package com.kbseyam.soundmeter.core.audio

import kotlinx.coroutines.flow.StateFlow

/**
 * Boundary interface orchestrating live audio capture, DSP analysis, fixed-capacity history,
 * Peak Hold, active-only session timing, retry policy, and dual UI state streams.
 *
 * Scoped to the meter session lifetime (`@ViewModelScoped`). Always call [release] when the
 * owning ViewModel is cleared.
 */
interface SessionCoordinator {
    /** Fast-path immutable stream (~20 Hz) driving the Canvas gauge, Peak Hold, and graph. */
    val snapshot: StateFlow<MeterSnapshot>

    /** Slow-path immutable stream (~1 Hz + state transitions) for stats, timer, and status. */
    val stats: StateFlow<SessionStatsState>

    /** Applies updated response mode, calibration offset, and graph duration without restart. */
    fun updateConfig(config: AudioEngineConfig)

    /**
     * Requests the session to start capturing if idle, not manually paused, and no automatic
     * pause reason is active. Safe to call repeatedly.
     */
    fun start()

    /**
     * Sets user-initiated manual pause. Manual pause stays active across settings/background
     * automatic pause round-trips until explicitly cleared.
     */
    fun setManualPaused(paused: Boolean)

    /**
     * Toggles an automatic pause cause (settings open, app backgrounded, missing permission).
     * Automatically resumes with a short graph gap once all reasons clear, unless manually paused.
     */
    fun setAutoPauseReason(reason: AutoPauseReason, active: Boolean)

    /** Manually retries microphone capture after entering an error state. */
    fun retry()

    /** Clears graph history, Min / Avg / Max, Peak Hold, and active session timer. */
    fun reset()

    /**
     * Stops capture, cancels timers/retries, and releases resources without blocking the caller.
     * Safe to invoke on the Main thread (e.g., `ViewModel.onCleared()`).
     */
    fun release()
}
