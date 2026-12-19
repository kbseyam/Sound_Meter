package com.kbseyam.soundmeter.core.audio

/**
 * Fixed-capacity primitive ring buffer storing raw A-weighted dB readings.
 *
 * Allocated once for the maximum supported graph duration (60 s @ 20 Hz = 1200 slots).
 * Changing visible graph duration only changes the slice length passed to [copyLatestCalibrated]
 * — zero reallocation and zero lost history.
 *
 * [Float.NaN] entries represent intentional gaps inserted on pause or interruption resume.
 *
 * Not internally synchronized; callers must serialize access externally.
 */
class FloatRingBuffer(
    val capacity: Int = AudioConstants.RING_BUFFER_CAPACITY,
) {
    init {
        require(capacity > 0) { "capacity must be positive, was $capacity" }
    }

    private val data = FloatArray(capacity) { Float.NaN }
    private var writeIndex: Int = 0
    private var count: Int = 0

    /** Number of slots currently populated (up to [capacity]). */
    val size: Int get() = count

    /** Appends a single raw A-weighted dB value (or [Float.NaN] for a gap). */
    fun append(rawValue: Float) {
        data[writeIndex] = rawValue
        writeIndex = (writeIndex + 1) % capacity
        if (count < capacity) {
            count += 1
        }
    }

    /** Appends [slots] consecutive [Float.NaN] gap markers. */
    fun appendGap(slots: Int = AudioConstants.RESUME_GAP_SLOTS) {
        repeat(slots.coerceAtLeast(0)) {
            append(Float.NaN)
        }
    }

    /**
     * Returns an immutable chronological copy (oldest → newest) of the most recent [maxCount]
     * entries, applying [calibrationOffsetDb] and clamping to display bounds at output time.
     *
     * Gap markers ([Float.NaN]) remain [Float.NaN].
     */
    fun copyLatestCalibrated(
        maxCount: Int,
        calibrationOffsetDb: Float,
    ): FloatArray {
        val sliceSize = count.coerceAtMost(maxCount.coerceIn(0, capacity))
        if (sliceSize == 0) return FloatArray(0)

        val result = FloatArray(sliceSize)
        val startIndex = (writeIndex - sliceSize + capacity) % capacity
        for (i in 0 until sliceSize) {
            val raw = data[(startIndex + i) % capacity]
            result[i] = AudioConstants.applyCalibration(raw, calibrationOffsetDb)
        }
        return result
    }

    /** Clears all stored history and resets indices without reallocating the backing array. */
    fun clear() {
        data.fill(Float.NaN)
        writeIndex = 0
        count = 0
    }
}
