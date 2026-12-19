package com.kbseyam.soundmeter.core.settings

import kotlin.math.roundToInt

/**
 * Acoustic time-weighting response mode for the live meter.
 */
enum class ResponseMode {
    FAST,
    SLOW;

    companion object {
        val DEFAULT: ResponseMode = FAST

        fun fromStorageValue(value: String?): ResponseMode =
            entries.firstOrNull { it.name == value } ?: DEFAULT
    }
}

/**
 * User-selected app theme mode.
 *
 * Dynamic Color is always enabled (API 31+) and intentionally has no toggle here.
 */
enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT;

    companion object {
        val DEFAULT: ThemeMode = SYSTEM

        fun fromStorageValue(value: String?): ThemeMode =
            entries.firstOrNull { it.name == value } ?: DEFAULT
    }
}

/**
 * Supported visible window durations for the live time-series graph.
 *
 * The audio engine's RingBuffer allocates once for [MAX_SECONDS] so changing
 * this setting slices existing history without reallocation or lost samples.
 */
enum class GraphDuration(val seconds: Int) {
    SECONDS_15(15),
    SECONDS_30(30),
    SECONDS_60(60);

    companion object {
        val DEFAULT: GraphDuration = SECONDS_30
        val MAX: GraphDuration = entries.maxBy { it.seconds }
        val MAX_SECONDS: Int = MAX.seconds

        fun fromSeconds(seconds: Int?): GraphDuration =
            entries.firstOrNull { it.seconds == seconds } ?: DEFAULT
    }
}

/**
 * Allowed range, step size, and sanitization helper for user calibration offset.
 */
object CalibrationConfig {
    const val MIN_OFFSET_DB: Float = -20f
    const val MAX_OFFSET_DB: Float = 20f
    const val STEP_DB: Float = 1f
    const val DEFAULT_OFFSET_DB: Float = 0f

    /**
     * Replaces non-finite values with [DEFAULT_OFFSET_DB], clamps to
     * [MIN_OFFSET_DB]..[MAX_OFFSET_DB], snaps to [STEP_DB], and normalizes `-0f` to `0f`.
     */
    fun sanitize(rawOffsetDb: Float): Float {
        if (!rawOffsetDb.isFinite()) return DEFAULT_OFFSET_DB
        val clamped = rawOffsetDb.coerceIn(MIN_OFFSET_DB, MAX_OFFSET_DB)
        val snapped = (clamped / STEP_DB).roundToInt() * STEP_DB
        return if (snapped == 0f) 0f else snapped
    }
}

/**
 * Immutable snapshot of persisted application preferences.
 */
data class AppSettings(
    val responseMode: ResponseMode = ResponseMode.DEFAULT,
    val calibrationOffsetDb: Float = CalibrationConfig.DEFAULT_OFFSET_DB,
    val graphDuration: GraphDuration = GraphDuration.DEFAULT,
    val showDecimal: Boolean = DEFAULT_SHOW_DECIMAL,
    val themeMode: ThemeMode = ThemeMode.DEFAULT,
    val keepScreenOn: Boolean = DEFAULT_KEEP_SCREEN_ON,
) {
    companion object {
        const val DEFAULT_SHOW_DECIMAL: Boolean = false
        const val DEFAULT_KEEP_SCREEN_ON: Boolean = false

        val DEFAULT = AppSettings()
    }
}
