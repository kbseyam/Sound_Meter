package com.kbseyam.soundmeter.core.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin acoustic DSP analyzer (zero Android framework dependencies).
 *
 * Processing pipeline (executes directly on the dedicated audio thread with zero per-batch
 * allocations):
 * 1. 16-bit PCM normalization (`sample / 32768.0`).
 * 2. First-order DC-blocking high-pass filter (~5 Hz cutoff) to remove microphone DC bias.
 * 3. Cascaded 3-biquad IEC 61672-1 A-weighting filter dynamically computed via bilinear
 *    transform for the active sample rate and normalized to 0 dB at 1 kHz.
 * 4. Exponential time-weighting on squared pressure (`125 ms` Fast / `1000 ms` Slow).
 * 5. Exact session energy accumulator (`Double`) for running `Leq` average.
 * 6. Sample-accurate emission every 50 ms (20 Hz) of raw A-weighted dB (before calibration).
 */
class SoundLevelAnalyzer(
    initialSampleRateHz: Int = AudioConstants.DEFAULT_SAMPLE_RATE_HZ,
    initialResponseMode: AudioResponseMode = AudioResponseMode.FAST,
) {
    /** Active sample rate used for filter coefficients and 20 Hz emission cadence. */
    var sampleRateHz: Int = initialSampleRateHz
        private set

    /** Active time-weighting response mode (`FAST` 125 ms or `SLOW` 1000 ms). */
    @Volatile
    private var requestedResponseMode: AudioResponseMode = initialResponseMode
    private var appliedResponseMode: AudioResponseMode = initialResponseMode

    // DC blocker state: y[n] = x[n] - x[n-1] + r * y[n-1]
    private var dcCoeffR: Double = 0.0
    private var dcPrevX: Double = 0.0
    private var dcPrevY: Double = 0.0

    // 3 cascaded Direct Form II Transposed biquads (raw Double fields for zero-allocation hot loop)
    private var b1 = BiquadSection()
    private var b2 = BiquadSection()
    private var b3 = BiquadSection()

    // Exponential smoother state (squared pressure)
    private var alpha: Double = 0.0
    private var oneMinusAlpha: Double = 0.0
    private var smoothedEnergy: Double = 0.0

    // Warmup state: skip leading all-zero HAL buffers (up to WARMUP_MAX_SKIP_MS) and seed
    // the exponential smoother from the first active 50 ms window so start/resume never
    // dips to 0 dB or drags Min/Leq down.
    private var warmupMaxSkipSamples: Int = 0
    private var warmupSkippedSamples: Int = 0
    private var awaitingFirstNonZeroSample: Boolean = true
    private var needsEnergySeed: Boolean = true
    private var firstWindowEnergySum: Double = 0.0
    private var firstWindowSampleCount: Int = 0

    // Emission cadence accumulator
    private var samplesPerEmission: Int = 1
    private var samplesSinceEmission: Int = 0

    // Session Leq accumulator (exact linear energy average in Double domain)
    private var totalEnergySum: Double = 0.0
    private var totalSampleCount: Long = 0L

    // Last computed raw A-weighted dB (before calibration)
    private var lastRawDb: Float = Float.NaN

    init {
        configureCoefficients(initialSampleRateHz, initialResponseMode)
        resetFilterState()
    }

    /**
     * Thread-safe setter called when the user toggles Fast / Slow mode.
     * The audio thread picks up the change on the next [processPcm] call without locking.
     */
    fun setResponseMode(mode: AudioResponseMode) {
        requestedResponseMode = mode
    }

    /**
     * Reconfigures coefficients if the opened `AudioRecord` sample rate changed
     * (e.g., fallback from 48 kHz to 44.1 kHz or 16 kHz).
     *
     * Preserves session `Leq` accumulators; resets filter delay lines to prevent transients.
     */
    fun configureSampleRate(newSampleRateHz: Int) {
        require(newSampleRateHz > 0) { "sampleRateHz must be positive, was $newSampleRateHz" }
        if (newSampleRateHz == sampleRateHz) return
        val mode = requestedResponseMode
        configureCoefficients(newSampleRateHz, mode)
        resetFilterState()
    }

    /**
     * Processes a batch of mono 16-bit signed PCM samples in-place on the audio thread.
     *
     * Invokes [onReading] once every 50 ms (20 Hz) worth of processed samples, passing the raw
     * A-weighted dB value (before calibration offset).
     */
    inline fun processPcm(
        buffer: ShortArray,
        sampleCount: Int,
        onReading: (rawDb: Float) -> Unit,
    ) {
        prepareBatch()
        val count = sampleCount.coerceIn(0, buffer.size)
        for (i in 0 until count) {
            val rawDb = processSingleSample(buffer[i])
            if (rawDb.isFinite()) {
                onReading(rawDb)
            }
        }
    }

    /**
     * Returns the current raw A-weighted session energy average (`Leq`) in dB before calibration,
     * or [Float.NaN] if no samples have been processed yet.
     */
    fun currentRawLeqDb(): Float {
        if (totalSampleCount <= 0L) return Float.NaN
        val meanEnergy = totalEnergySum / totalSampleCount.toDouble()
        return energyToRawDb(meanEnergy)
    }

    /**
     * Returns the latest emitted raw A-weighted dB value, or [Float.NaN] if none yet.
     */
    fun latestRawDb(): Float = lastRawDb

    /**
     * Clears filter delay lines, exponential smoother, and partial emission counter on resume
     * to prevent stale transient spikes while preserving session `Leq` history.
     */
    fun resetFilterState() {
        dcPrevX = 0.0
        dcPrevY = 0.0
        b1.reset()
        b2.reset()
        b3.reset()
        smoothedEnergy = 0.0
        samplesSinceEmission = 0
        warmupSkippedSamples = 0
        awaitingFirstNonZeroSample = true
        needsEnergySeed = true
        firstWindowEnergySum = 0.0
        firstWindowSampleCount = 0
    }

    /**
     * Clears both filter state and all accumulated session statistics (`Leq`, last raw dB).
     */
    fun resetAll() {
        resetFilterState()
        totalEnergySum = 0.0
        totalSampleCount = 0L
        lastRawDb = Float.NaN
    }

    /**
     * Computes the exact theoretical magnitude response (in dB) of the active digital
     * A-weighting filter cascade at [frequencyHz]. Useful for unit-test verification.
     */
    fun aWeightingMagnitudeDb(frequencyHz: Double): Double {
        val omega = 2.0 * PI * frequencyHz / sampleRateHz.toDouble()
        val mag = b1.magnitudeAt(omega) * b2.magnitudeAt(omega) * b3.magnitudeAt(omega)
        return 20.0 * log10(max(mag, 1e-18))
    }

    @PublishedApi
    internal fun prepareBatch() {
        val desiredMode = requestedResponseMode
        if (desiredMode != appliedResponseMode) {
            updateTimeWeightingAlpha(sampleRateHz, desiredMode)
            appliedResponseMode = desiredMode
        }
    }

    @PublishedApi
    internal fun processSingleSample(sample: Short): Float {
        if (awaitingFirstNonZeroSample) {
            if (sample == 0.toShort() && warmupSkippedSamples < warmupMaxSkipSamples) {
                warmupSkippedSamples += 1
                return Float.NaN
            }
            awaitingFirstNonZeroSample = false
        }

        val x = sample.toDouble() * PCM_16BIT_SCALE

        // 1. DC blocker
        val dcOut = x - dcPrevX + dcCoeffR * dcPrevY
        dcPrevX = x
        dcPrevY = dcOut

        // 2. IEC 61672-1 A-weighting biquad cascade
        val w1 = b1.process(dcOut)
        val w2 = b2.process(w1)
        val weighted = b3.process(w2)

        // 3. Squared pressure (acoustic energy)
        val energy = weighted * weighted

        // 4. Exponential time-weighting (Fast / Slow), seeded on the first active window
        if (needsEnergySeed) {
            firstWindowEnergySum += energy
            firstWindowSampleCount += 1
        } else {
            smoothedEnergy = alpha * smoothedEnergy + oneMinusAlpha * energy
        }

        // 5. Session Leq accumulator
        totalEnergySum += energy
        totalSampleCount += 1L

        // 6. Emit at sample-accurate 20 Hz cadence
        samplesSinceEmission += 1
        if (samplesSinceEmission >= samplesPerEmission) {
            samplesSinceEmission -= samplesPerEmission
            if (needsEnergySeed) {
                smoothedEnergy = if (firstWindowSampleCount > 0) {
                    firstWindowEnergySum / firstWindowSampleCount.toDouble()
                } else {
                    energy
                }
                needsEnergySeed = false
                firstWindowEnergySum = 0.0
                firstWindowSampleCount = 0
            }
            val rawDb = energyToRawDb(smoothedEnergy)
            lastRawDb = rawDb
            return rawDb
        }
        return Float.NaN
    }

    private fun configureCoefficients(rateHz: Int, mode: AudioResponseMode) {
        sampleRateHz = rateHz
        dcCoeffR = exp(-2.0 * PI * AudioConstants.DC_BLOCKER_CUTOFF_HZ / rateHz.toDouble())
        samplesPerEmission = samplesPerEmissionFor(rateHz)
        warmupMaxSkipSamples =
            ((rateHz.toLong() * AudioConstants.WARMUP_MAX_SKIP_MS) / 1_000L).toInt().coerceAtLeast(0)
        updateTimeWeightingAlpha(rateHz, mode)
        appliedResponseMode = mode

        val design = designAWeightingBiquads(rateHz.toDouble())
        b1.setCoefficients(design.s1)
        b2.setCoefficients(design.s2)
        b3.setCoefficients(design.s3)
    }

    private fun updateTimeWeightingAlpha(rateHz: Int, mode: AudioResponseMode) {
        alpha = exp(-1.0 / (rateHz.toDouble() * mode.timeConstantSeconds))
        oneMinusAlpha = 1.0 - alpha
    }

    private fun energyToRawDb(meanSquareEnergy: Double): Float {
        val clampedEnergy = max(meanSquareEnergy, MIN_ENERGY)
        val dbFs = 10.0 * log10(clampedEnergy)
        val rawSpl = dbFs + AudioConstants.REFERENCE_SPL_DB
        return rawSpl.toFloat().coerceAtLeast(0f)
    }

    private class BiquadCoeffs(
        val b0: Double,
        val b1: Double,
        val b2: Double,
        val a1: Double,
        val a2: Double,
    )

    private class BiquadDesign(
        val s1: BiquadCoeffs,
        val s2: BiquadCoeffs,
        val s3: BiquadCoeffs,
    )

    private class BiquadSection {
        private var b0 = 1.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var a1 = 0.0
        private var a2 = 0.0
        private var z1 = 0.0
        private var z2 = 0.0

        fun setCoefficients(coeffs: BiquadCoeffs) {
            b0 = coeffs.b0
            b1 = coeffs.b1
            b2 = coeffs.b2
            a1 = coeffs.a1
            a2 = coeffs.a2
        }

        fun reset() {
            z1 = 0.0
            z2 = 0.0
        }

        fun process(x: Double): Double {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }

        fun magnitudeAt(omega: Double): Double {
            val cos1 = cos(omega)
            val sin1 = sin(omega)
            val cos2 = cos(2.0 * omega)
            val sin2 = sin(2.0 * omega)

            val numRe = b0 + b1 * cos1 + b2 * cos2
            val numIm = -(b1 * sin1 + b2 * sin2)
            val denRe = 1.0 + a1 * cos1 + a2 * cos2
            val denIm = -(a1 * sin1 + a2 * sin2)

            val numMag = sqrt(numRe * numRe + numIm * numIm)
            val denMag = sqrt(denRe * denRe + denIm * denIm)
            return if (denMag > 0.0) numMag / denMag else 0.0
        }
    }

    companion object {
        private const val PCM_16BIT_SCALE = 1.0 / 32768.0
        private val MIN_ENERGY = 10.0.pow(AudioConstants.SILENCE_FLOOR_DBFS / 10.0)

        // IEC 61672-1 analog prototype corner frequencies (Hz)
        private const val F1_HZ = 20.598997
        private const val F2_HZ = 107.65265
        private const val F3_HZ = 737.86223
        private const val F4_HZ = 12194.217
        private const val REF_FREQ_HZ = 1000.0

        /**
         * Derives 3 cascaded second-order digital sections via the standard bilinear transform
         * `s = 2*fs*(1 - z^-1)/(1 + z^-1)` and normalizes total gain to 0 dB at 1 kHz.
         *
         * Works cleanly for 48 kHz, 44.1 kHz, and 16 kHz without unstable tan() prewarping
         * above Nyquist for F4 (12194 Hz).
         */
        private fun designAWeightingBiquads(sampleRateHz: Double): BiquadDesign {
            val c = 2.0 * sampleRateHz
            val cSq = c * c
            val w1 = 2.0 * PI * F1_HZ
            val w2 = 2.0 * PI * F2_HZ
            val w3 = 2.0 * PI * F3_HZ
            val w4 = 2.0 * PI * F4_HZ

            // Section 1: s^2 / (s + w1)^2
            val a01 = (c + w1) * (c + w1)
            val s1 = BiquadCoeffs(
                b0 = cSq / a01,
                b1 = (-2.0 * cSq) / a01,
                b2 = cSq / a01,
                a1 = (2.0 * (w1 * w1 - cSq)) / a01,
                a2 = ((w1 - c) * (w1 - c)) / a01,
            )

            // Section 2: s^2 / ((s + w2)(s + w3))
            val a02 = (c + w2) * (c + w3)
            val s2 = BiquadCoeffs(
                b0 = cSq / a02,
                b1 = (-2.0 * cSq) / a02,
                b2 = cSq / a02,
                a1 = (2.0 * (w2 * w3 - cSq)) / a02,
                a2 = ((w2 - c) * (w3 - c)) / a02,
            )

            // Section 3: w4^2 / (s + w4)^2 (normalized below so cascade equals 1.0 at 1 kHz)
            val w4Sq = w4 * w4
            val a03 = (c + w4) * (c + w4)
            val rawS3 = BiquadCoeffs(
                b0 = w4Sq / a03,
                b1 = (2.0 * w4Sq) / a03,
                b2 = w4Sq / a03,
                a1 = (2.0 * (w4Sq - cSq)) / a03,
                a2 = ((w4 - c) * (w4 - c)) / a03,
            )

            val refOmega = 2.0 * PI * REF_FREQ_HZ / sampleRateHz
            val mag1k = magnitudeOf(s1, refOmega) *
                magnitudeOf(s2, refOmega) *
                magnitudeOf(rawS3, refOmega)
            val normGain = if (mag1k > 0.0) 1.0 / mag1k else 1.0

            val s3 = BiquadCoeffs(
                b0 = rawS3.b0 * normGain,
                b1 = rawS3.b1 * normGain,
                b2 = rawS3.b2 * normGain,
                a1 = rawS3.a1,
                a2 = rawS3.a2,
            )

            return BiquadDesign(s1 = s1, s2 = s2, s3 = s3)
        }

        private fun magnitudeOf(c: BiquadCoeffs, omega: Double): Double {
            val cos1 = cos(omega)
            val sin1 = sin(omega)
            val cos2 = cos(2.0 * omega)
            val sin2 = sin(2.0 * omega)

            val numRe = c.b0 + c.b1 * cos1 + c.b2 * cos2
            val numIm = -(c.b1 * sin1 + c.b2 * sin2)
            val denRe = 1.0 + c.a1 * cos1 + c.a2 * cos2
            val denIm = -(c.a1 * sin1 + c.a2 * sin2)

            val numMag = sqrt(numRe * numRe + numIm * numIm)
            val denMag = sqrt(denRe * denRe + denIm * denIm)
            return if (denMag > 0.0) numMag / denMag else 0.0
        }

        /** Utility for calculating exact sample interval per emission for a given rate. */
        fun samplesPerEmissionFor(sampleRateHz: Int): Int =
            (sampleRateHz.toDouble() / AudioConstants.SNAPSHOT_RATE_HZ.toDouble())
                .roundToInt()
                .coerceAtLeast(1)
    }
}
