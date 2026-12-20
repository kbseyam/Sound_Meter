package com.kbseyam.soundmeter.core.audio

/**
 * Shared acoustic and timing constants for the audio engine.
 *
 * Confirmed DSP parameters:
 * - Preferred sample rate: 48 kHz with fallback probe (44.1 kHz, 16 kHz)
 * - Fast / Slow IEC 61672 exponential time constants: 125 ms / 1000 ms
 * - Fast-path snapshot emission rate: 20 Hz (50 ms)
 * - Reference uncalibrated offset: 0 dBFS ≈ 94 dB SPL, silence floor -94 dBFS
 * - Output display clamp range: 0..120 dB
 * - Peak Hold duration: 3 s monotonic, instant drop on expiry
 * - Resume visual gap: 3 NaN slots (150 ms at 20 Hz)
 * - Auto-retries: 2 retries with 400 ms delay
 */
object AudioConstants {
    val PREFERRED_SAMPLE_RATES_HZ: IntArray = intArrayOf(48_000, 44_100, 16_000)
    const val DEFAULT_SAMPLE_RATE_HZ: Int = 48_000

    const val FAST_TIME_CONSTANT_SEC: Double = 0.125
    const val SLOW_TIME_CONSTANT_SEC: Double = 1.000
    const val DC_BLOCKER_CUTOFF_HZ: Double = 5.0

    const val SNAPSHOT_RATE_HZ: Int = 20
    const val SNAPSHOT_INTERVAL_MS: Long = 1000L / SNAPSHOT_RATE_HZ // 50 ms
    const val MAX_GRAPH_DURATION_SECONDS: Int = 60
    const val DEFAULT_GRAPH_DURATION_SECONDS: Int = 30
    const val RING_BUFFER_CAPACITY: Int = MAX_GRAPH_DURATION_SECONDS * SNAPSHOT_RATE_HZ // 1200

    const val REFERENCE_SPL_DB: Double = 94.0
    const val SILENCE_FLOOR_DBFS: Double = -94.0
    const val MIN_DISPLAY_DB: Float = 0f
    const val MAX_DISPLAY_DB: Float = 120f

    const val PEAK_HOLD_DURATION_NANOS: Long = 3_000_000_000L
    const val RESUME_GAP_SLOTS: Int = 3
    const val WARMUP_MAX_SKIP_MS: Long = 200L

    const val MAX_AUTO_RETRIES: Int = 2
    const val AUTO_RETRY_DELAY_MS: Long = 400L

    const val SESSION_TIMER_TICK_MS: Long = 1_000L

    /**
     * Converts a raw A-weighted dB value to a calibrated display value clamped to
     * [MIN_DISPLAY_DB]..[MAX_DISPLAY_DB].
     */
    fun applyCalibration(rawDb: Float, calibrationOffsetDb: Float): Float {
        if (!rawDb.isFinite()) return Float.NaN
        val safeOffset = if (calibrationOffsetDb.isFinite()) calibrationOffsetDb else 0f
        return (rawDb + safeOffset).coerceIn(MIN_DISPLAY_DB, MAX_DISPLAY_DB)
    }
}

/**
 * Acoustic time-weighting mode consumed by `core/audio`.
 *
 * Intentionally separate from `core/settings` so the audio engine has zero dependency
 * on settings persistence or repository layers.
 */
enum class AudioResponseMode(val timeConstantSeconds: Double) {
    FAST(AudioConstants.FAST_TIME_CONSTANT_SEC),
    SLOW(AudioConstants.SLOW_TIME_CONSTANT_SEC),
}

/**
 * Immutable engine configuration pushed from the ViewModel layer into [SessionCoordinator].
 */
data class AudioEngineConfig(
    val responseMode: AudioResponseMode = AudioResponseMode.FAST,
    val calibrationOffsetDb: Float = 0f,
    val graphDurationSeconds: Int = AudioConstants.DEFAULT_GRAPH_DURATION_SECONDS,
) {
    init {
        require(graphDurationSeconds in 1..AudioConstants.MAX_GRAPH_DURATION_SECONDS) {
            "graphDurationSeconds must be in 1..${AudioConstants.MAX_GRAPH_DURATION_SECONDS}, was $graphDurationSeconds"
        }
    }
}

/**
 * Non-recoverable or transient microphone failure causes reported by [AudioSource].
 */
enum class AudioErrorReason {
    PERMISSION_DENIED,
    INITIALIZATION_FAILED,
    READ_ERROR,
    INTERRUPTED,
}

/**
 * Automatic pause causes tracked independently from manual user pause.
 */
enum class AutoPauseReason {
    SETTINGS_OPEN,
    APP_BACKGROUNDED,
    PERMISSION_MISSING,
}

/**
 * High-level runtime status of the audio capture session (slow path).
 */
sealed interface AudioSessionStatus {
    data object Idle : AudioSessionStatus
    data object Starting : AudioSessionStatus
    data object Running : AudioSessionStatus
    data object PausedManual : AudioSessionStatus
    data class PausedAuto(val reasons: Set<AutoPauseReason>) : AudioSessionStatus
    data class Retrying(val attempt: Int, val maxAttempts: Int, val lastReason: AudioErrorReason) :
        AudioSessionStatus

    data class Error(val reason: AudioErrorReason) : AudioSessionStatus
}

/**
 * Fast-path immutable UI snapshot emitted at ~20 Hz for Canvas gauge and graph rendering.
 *
 * All dB values have calibration applied at output time.
 * Entries equal to [Float.NaN] in [graphSamples] represent pause/interruption gaps.
 */
data class MeterSnapshot(
    val currentDb: Float = Float.NaN,
    val peakHoldDb: Float = Float.NaN,
    val graphSamples: FloatArray = FloatArray(0),
    val graphCapacity: Int =
        AudioConstants.DEFAULT_GRAPH_DURATION_SECONDS * AudioConstants.SNAPSHOT_RATE_HZ,
    val sampleRateHz: Int = AudioConstants.DEFAULT_SAMPLE_RATE_HZ,
    val sequenceNumber: Long = 0L,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MeterSnapshot) return false
        return currentDb.toRawBits() == other.currentDb.toRawBits() &&
            peakHoldDb.toRawBits() == other.peakHoldDb.toRawBits() &&
            graphCapacity == other.graphCapacity &&
            sampleRateHz == other.sampleRateHz &&
            sequenceNumber == other.sequenceNumber &&
            graphSamples.contentEquals(other.graphSamples)
    }

    override fun hashCode(): Int {
        var result = currentDb.toRawBits()
        result = 31 * result + peakHoldDb.toRawBits()
        result = 31 * result + graphSamples.contentHashCode()
        result = 31 * result + graphCapacity
        result = 31 * result + sampleRateHz
        result = 31 * result + sequenceNumber.hashCode()
        return result
    }
}

/**
 * Slow-path immutable session statistics and lifecycle status.
 *
 * `minDb`, `avgDb` (energy average Leq), and `maxDb` have calibration applied at output time.
 * They are `Float.NaN` until at least one valid reading has been recorded.
 */
data class SessionStatsState(
    val status: AudioSessionStatus = AudioSessionStatus.Idle,
    val minDb: Float = Float.NaN,
    val avgDb: Float = Float.NaN,
    val maxDb: Float = Float.NaN,
    val elapsedActiveMs: Long = 0L,
    val isManuallyPaused: Boolean = false,
    val activeAutoPauseReasons: Set<AutoPauseReason> = emptySet(),
    val hasData: Boolean = false,
)

/**
 * Injectable monotonic clock for deterministic JVM unit tests of Peak Hold and Session Timer.
 */
fun interface MonotonicClock {
    fun nanoTime(): Long

    companion object {
        val SYSTEM: MonotonicClock = MonotonicClock { System.nanoTime() }
    }
}
