package com.kbseyam.soundmeter.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

class SoundLevelAnalyzerTest {

    @Test
    fun aWeightingMagnitudeMatchesIec61672AcrossSupportedSampleRates() {
        val sampleRates = intArrayOf(48_000, 44_100, 16_000)
        for (rate in sampleRates) {
            val analyzer = SoundLevelAnalyzer(initialSampleRateHz = rate)
            assertEquals("1 kHz @ $rate Hz", 0.0, analyzer.aWeightingMagnitudeDb(1_000.0), 0.01)
            assertEquals("100 Hz @ $rate Hz", -19.1, analyzer.aWeightingMagnitudeDb(100.0), 0.6)
            assertEquals("50 Hz @ $rate Hz", -30.2, analyzer.aWeightingMagnitudeDb(50.0), 0.6)
        }

        // At 48 kHz, high-mid frequency response matches IEC 61672 Class 1 closely.
        val analyzer48k = SoundLevelAnalyzer(initialSampleRateHz = 48_000)
        assertEquals("2 kHz @ 48 kHz", 1.2, analyzer48k.aWeightingMagnitudeDb(2_000.0), 0.3)
        assertEquals("4 kHz @ 48 kHz", 1.0, analyzer48k.aWeightingMagnitudeDb(4_000.0), 0.5)
    }

    @Test
    fun sineWaveAt1kHzMapsToExpectedRawSplDb() {
        val rate = 48_000
        val analyzer = SoundLevelAnalyzer(
            initialSampleRateHz = rate,
            initialResponseMode = AudioResponseMode.FAST,
        )
        // Amplitude 0.5 => RMS = 0.5/sqrt(2) => -9.03 dBFS => 94 - 9.03 = 84.97 dB SPL (raw).
        val sine = generateSine(sampleRateHz = rate, frequencyHz = 1_000.0, durationSec = 2.0, amplitude = 0.5)
        var last = Float.NaN
        analyzer.processPcm(sine, sine.size) { last = it }

        assertEquals(84.97f, last, 0.3f)
        assertEquals(84.97f, analyzer.currentRawLeqDb(), 0.3f)
    }

    @Test
    fun lowFrequency100HzSineIsAttenuatedRelativeTo1kHz() {
        val rate = 48_000
        val analyzer1k = SoundLevelAnalyzer(rate, AudioResponseMode.FAST)
        val analyzer100 = SoundLevelAnalyzer(rate, AudioResponseMode.FAST)

        val tone1k = generateSine(rate, 1_000.0, 2.0, 0.5)
        val tone100 = generateSine(rate, 100.0, 2.0, 0.5)

        var db1k = Float.NaN
        var db100 = Float.NaN
        analyzer1k.processPcm(tone1k, tone1k.size) { db1k = it }
        analyzer100.processPcm(tone100, tone100.size) { db100 = it }

        val delta = db100 - db1k
        assertEquals(-19.1f, delta, 0.7f)
    }

    @Test
    fun silenceReadsZeroDbFloorAfterWarmupSkip() {
        val rate = 48_000
        val analyzer = SoundLevelAnalyzer(rate, AudioResponseMode.FAST)
        val silence = ShortArray(rate)
        val readings = mutableListOf<Float>()
        analyzer.processPcm(silence, silence.size) { readings.add(it) }

        val skippedWindows = (AudioConstants.WARMUP_SKIP_MS / AudioConstants.SNAPSHOT_INTERVAL_MS).toInt()
        assertEquals(AudioConstants.SNAPSHOT_RATE_HZ - skippedWindows, readings.size)
        assertTrue(readings.all { it == 0f })
        assertEquals(0f, analyzer.currentRawLeqDb(), 0.001f)
    }

    @Test
    fun dcOffsetIsRejected() {
        val rate = 48_000
        val analyzer = SoundLevelAnalyzer(rate, AudioResponseMode.FAST)
        val dc = ShortArray(rate * 3) { 12_000 }
        var last = Float.NaN
        analyzer.processPcm(dc, dc.size) { last = it }

        assertTrue("Expected DC signal to attenuate well below 20 dB, was $last", last < 20f)
    }

    @Test
    fun fastModeRespondsFasterThanSlowModeOnStepSine() {
        val rate = 48_000
        val fast = SoundLevelAnalyzer(rate, AudioResponseMode.FAST)
        val slow = SoundLevelAnalyzer(rate, AudioResponseMode.SLOW)

        // Establish active silence first so warmup/seeding completes before the step burst.
        val silence = ShortArray(rate)
        fast.processPcm(silence, silence.size) {}
        slow.processPcm(silence, silence.size) {}

        // 200 ms burst of 1 kHz sine from active silence.
        val burst = generateSine(rate, 1_000.0, 0.2, 0.5)
        var fastReading = Float.NaN
        var slowReading = Float.NaN
        fast.processPcm(burst, burst.size) { fastReading = it }
        slow.processPcm(burst, burst.size) { slowReading = it }

        assertTrue(
            "FAST ($fastReading dB) must rise significantly higher than SLOW ($slowReading dB) after 200 ms",
            fastReading > slowReading + 4f,
        )
    }

    @Test
    fun irregularChunkSizesEmitExact20HzCadence() {
        val rate = 48_000
        val analyzer = SoundLevelAnalyzer(rate, AudioResponseMode.FAST)
        val total = generateSine(rate, 1_000.0, 1.0, 0.25)

        var emittedCount = 0
        var offset = 0
        val chunkSizes = intArrayOf(333, 512, 1024, 1920, 777)
        var chunkIdx = 0
        while (offset < total.size) {
            val len = minOf(chunkSizes[chunkIdx % chunkSizes.size], total.size - offset)
            val slice = total.copyOfRange(offset, offset + len)
            analyzer.processPcm(slice, slice.size) { emittedCount += 1 }
            offset += len
            chunkIdx += 1
        }

        val skippedWindows = (AudioConstants.WARMUP_SKIP_MS / AudioConstants.SNAPSHOT_INTERVAL_MS).toInt()
        assertEquals(AudioConstants.SNAPSHOT_RATE_HZ - skippedWindows, emittedCount)
    }

    @Test
    fun resetFilterStatePreservesLeqWhileResetAllClearsIt() {
        val rate = 48_000
        val analyzer = SoundLevelAnalyzer(rate, AudioResponseMode.FAST)
        val tone = generateSine(rate, 1_000.0, 1.0, 0.5)
        analyzer.processPcm(tone, tone.size) {}

        val leqBefore = analyzer.currentRawLeqDb()
        assertTrue(leqBefore.isFinite() && leqBefore > 50f)

        analyzer.resetFilterState()
        assertEquals(leqBefore, analyzer.currentRawLeqDb(), 0.001f)

        analyzer.resetAll()
        assertFalse(analyzer.currentRawLeqDb().isFinite())
        assertFalse(analyzer.latestRawDb().isFinite())
    }

    @Test
    fun leadingWarmupNoiseAndFadeInAfterResumeAreSkippedWithoutDroppingLevelOrLeq() {
        val rate = 48_000
        val analyzer = SoundLevelAnalyzer(rate, AudioResponseMode.SLOW)
        val tone = generateSine(rate, 1_000.0, 0.8, 0.5)
        analyzer.processPcm(tone, tone.size) {}
        val leqBeforeResume = analyzer.currentRawLeqDb()

        // Simulate pause/resume where HAL emits 300 ms of ±1 LSB noise / quiet ramp-in before real audio.
        analyzer.resetFilterState()
        val warmupCount = ((rate.toLong() * AudioConstants.WARMUP_SKIP_MS) / 1_000L).toInt()
        val halWarmup = ShortArray(warmupCount) { i -> if (i % 2 == 0) 1 else -1 }
        val resumeTone = generateSine(rate, 1_000.0, 0.2, 0.5)
        val readings = mutableListOf<Float>()

        analyzer.processPcm(halWarmup, halWarmup.size) { readings.add(it) }
        assertTrue("Leading warmup window must not emit readings even with ±1 LSB noise", readings.isEmpty())

        analyzer.processPcm(resumeTone, resumeTone.size) { readings.add(it) }
        assertTrue("Expected readings once real audio arrives after warmup", readings.isNotEmpty())
        assertTrue(
            "First reading after resume in SLOW mode should be seeded near 85 dB, was ${readings.first()}",
            readings.first() in 82f..88f,
        )
        assertEquals(leqBeforeResume, analyzer.currentRawLeqDb(), 0.5f)
    }

    private fun generateSine(
        sampleRateHz: Int,
        frequencyHz: Double,
        durationSec: Double,
        amplitude: Double,
    ): ShortArray {
        val count = (sampleRateHz * durationSec).roundToInt()
        return ShortArray(count) { i ->
            val sample = amplitude * sin(2.0 * PI * frequencyHz * i / sampleRateHz)
            (sample * 32767.0).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
    }
}
