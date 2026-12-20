package com.kbseyam.soundmeter.core.audio

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultSessionCoordinatorTest {

    private class FakeClock(var nowNanos: Long = 1_000_000_000L) : MonotonicClock {
        override fun nanoTime(): Long = nowNanos

        fun advanceMs(ms: Long) {
            nowNanos += ms * 1_000_000L
        }
    }

    private class FakeAudioSource : AudioSource {
        var startCount = 0
        var stopCount = 0
        var releaseCount = 0
        var activeListener: AudioSourceListener? = null
            private set

        override fun start(config: AudioStartConfig, listener: AudioSourceListener) {
            startCount += 1
            activeListener = listener
        }

        override fun stop() {
            stopCount += 1
        }

        override fun release() {
            releaseCount += 1
            stop()
        }

        fun emitStarted(sampleRateHz: Int = 48_000) {
            activeListener?.onStarted(sampleRateHz)
        }

        fun emitSine(
            sampleRateHz: Int = 48_000,
            durationSec: Double = 0.05,
            amplitude: Double = 0.2,
            frequencyHz: Double = 1_000.0,
        ) {
            val count = (sampleRateHz * durationSec).roundToInt()
            val pcm = ShortArray(count) { i ->
                val s = amplitude * sin(2.0 * PI * frequencyHz * i / sampleRateHz)
                (s * 32767.0).roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
            activeListener?.onPcmBatch(pcm, pcm.size, sampleRateHz)
        }

        fun emitWarmup(sampleRateHz: Int = 48_000) {
            emitSine(
                sampleRateHz = sampleRateHz,
                durationSec = AudioConstants.WARMUP_SKIP_MS / 1_000.0,
                amplitude = 0.0,
            )
        }

        fun emitError(reason: AudioErrorReason, cause: Throwable? = null) {
            activeListener?.onError(reason, cause)
        }
    }

    private fun TestScope.createCoordinator(
        source: FakeAudioSource,
        clock: FakeClock,
    ): DefaultSessionCoordinator = DefaultSessionCoordinator(
        audioSource = source,
        clock = clock,
        backgroundDispatcher = StandardTestDispatcher(testScheduler),
        autoRetryDelayMs = AudioConstants.AUTO_RETRY_DELAY_MS,
    )

    @Test
    fun calibrationAppliesUniformlyAfterRingBufferToGraphStatsAndPeakHold() = runTest {
        val source = FakeAudioSource()
        val clock = FakeClock()
        val coordinator = createCoordinator(source, clock)

        coordinator.start()
        source.emitStarted()
        source.emitWarmup()
        repeat(10) {
            clock.advanceMs(50)
            source.emitSine(durationSec = 0.05, amplitude = 0.1)
        }

        val baseSnapshot = coordinator.snapshot.value
        val baseStats = coordinator.stats.value
        assertTrue(baseStats.hasData)

        // Apply +6 dB calibration mid-session while paused.
        coordinator.setManualPaused(true)
        coordinator.updateConfig(AudioEngineConfig(calibrationOffsetDb = 6f))

        val shiftedSnapshot = coordinator.snapshot.value
        val shiftedStats = coordinator.stats.value

        assertEquals(baseSnapshot.graphSamples.size, shiftedSnapshot.graphSamples.size)
        for (i in baseSnapshot.graphSamples.indices) {
            assertEquals(baseSnapshot.graphSamples[i] + 6f, shiftedSnapshot.graphSamples[i], 0.001f)
        }
        assertEquals(baseSnapshot.currentDb + 6f, shiftedSnapshot.currentDb, 0.001f)
        assertEquals(baseSnapshot.peakHoldDb + 6f, shiftedSnapshot.peakHoldDb, 0.001f)
        assertEquals(baseStats.minDb + 6f, shiftedStats.minDb, 0.001f)
        assertEquals(baseStats.avgDb + 6f, shiftedStats.avgDb, 0.001f)
        assertEquals(baseStats.maxDb + 6f, shiftedStats.maxDb, 0.001f)

        coordinator.release()
    }

    @Test
    fun changingGraphDurationSlicesHistoryWithoutLoss() = runTest {
        val source = FakeAudioSource()
        val clock = FakeClock()
        val coordinator = createCoordinator(source, clock)

        coordinator.updateConfig(AudioEngineConfig(graphDurationSeconds = 60))
        coordinator.start()
        source.emitStarted()
        source.emitWarmup()
        repeat(400) { // 20 seconds @ 20 Hz
            clock.advanceMs(50)
            source.emitSine(durationSec = 0.05, amplitude = 0.1)
        }
        assertEquals(400, coordinator.snapshot.value.graphSamples.size)

        // Shrink window to 15 s (300 slots).
        coordinator.updateConfig(AudioEngineConfig(graphDurationSeconds = 15))
        assertEquals(300, coordinator.snapshot.value.graphSamples.size)
        assertEquals(300, coordinator.snapshot.value.graphCapacity)

        // Expand back to 60 s (1200 slots) — original 400 points remain intact!
        coordinator.updateConfig(AudioEngineConfig(graphDurationSeconds = 60))
        assertEquals(400, coordinator.snapshot.value.graphSamples.size)
        assertEquals(1_200, coordinator.snapshot.value.graphCapacity)

        coordinator.release()
    }

    @Test
    fun peakHoldPersistsFor3SecondsThenDropsAndClearsOnReset() = runTest {
        val source = FakeAudioSource()
        val clock = FakeClock()
        val coordinator = createCoordinator(source, clock)

        coordinator.start()
        source.emitStarted()
        source.emitWarmup()

        // Loud burst establishes a high peak.
        repeat(6) {
            clock.advanceMs(50)
            source.emitSine(durationSec = 0.05, amplitude = 0.6)
        }
        val peakAfterBurst = coordinator.snapshot.value.peakHoldDb
        assertTrue(peakAfterBurst > 70f)

        // Quiet signal for 2.5 s — peak MUST remain latched.
        repeat(50) {
            clock.advanceMs(50)
            source.emitSine(durationSec = 0.05, amplitude = 0.01)
        }
        assertEquals(peakAfterBurst, coordinator.snapshot.value.peakHoldDb, 0.001f)

        // Advance past 3 s hold window — peak drops to current live level.
        repeat(15) {
            clock.advanceMs(50)
            source.emitSine(durationSec = 0.05, amplitude = 0.01)
        }
        assertTrue(
            "Expected peak hold (${coordinator.snapshot.value.peakHoldDb}) to drop below $peakAfterBurst",
            coordinator.snapshot.value.peakHoldDb < peakAfterBurst - 10f,
        )

        // Reset clears Peak Hold.
        coordinator.reset()
        assertTrue(coordinator.snapshot.value.peakHoldDb.isNaN())

        coordinator.release()
    }

    @Test
    fun activeOnlySessionTimerFreezesDuringPauseAndResetsCleanly() = runTest {
        val source = FakeAudioSource()
        val clock = FakeClock()
        val coordinator = createCoordinator(source, clock)

        coordinator.start()
        source.emitStarted()

        clock.advanceMs(2_000)
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(2_000L, coordinator.stats.value.elapsedActiveMs)

        // Manual pause freezes timer.
        coordinator.setManualPaused(true)
        clock.advanceMs(10_000)
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(2_000L, coordinator.stats.value.elapsedActiveMs)

        // Resume continues from 2_000 ms.
        coordinator.setManualPaused(false)
        source.emitStarted()
        clock.advanceMs(3_000)
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(5_000L, coordinator.stats.value.elapsedActiveMs)

        // Reset zeroes active timer.
        coordinator.reset()
        assertEquals(0L, coordinator.stats.value.elapsedActiveMs)

        coordinator.release()
    }

    @Test
    fun manualPausePersistsAcrossAutoPauseRoundTripsAndAutoResumeInsertsGap() = runTest {
        val source = FakeAudioSource()
        val clock = FakeClock()
        val coordinator = createCoordinator(source, clock)

        coordinator.start()
        source.emitStarted()
        source.emitWarmup()
        source.emitSine(durationSec = 0.1, amplitude = 0.1)
        val initialCount = coordinator.snapshot.value.graphSamples.size
        assertTrue(initialCount > 0)
        assertFalse(coordinator.snapshot.value.graphSamples[0].isNaN())

        // Auto-pause (Settings open) then auto-resume inserts 3-slot NaN gap.
        coordinator.setAutoPauseReason(AutoPauseReason.SETTINGS_OPEN, true)
        assertEquals(
            AudioSessionStatus.PausedAuto(setOf(AutoPauseReason.SETTINGS_OPEN)),
            coordinator.stats.value.status,
        )
        assertEquals(1, source.stopCount)

        coordinator.setAutoPauseReason(AutoPauseReason.SETTINGS_OPEN, false)
        assertEquals(AudioSessionStatus.Starting, coordinator.stats.value.status)
        source.emitStarted()
        source.emitWarmup()
        source.emitSine(durationSec = 0.05, amplitude = 0.1)

        val samplesAfterAutoResume = coordinator.snapshot.value.graphSamples
        assertEquals(initialCount + AudioConstants.RESUME_GAP_SLOTS + 1, samplesAfterAutoResume.size)
        assertTrue(samplesAfterAutoResume[initialCount].isNaN())
        assertTrue(samplesAfterAutoResume[initialCount + 1].isNaN())
        assertTrue(samplesAfterAutoResume[initialCount + 2].isNaN())
        assertTrue(samplesAfterAutoResume[initialCount + 3].isFinite())

        // Now manual pause + auto-pause round-trip must STAY manually paused!
        val startsBeforeManual = source.startCount
        coordinator.setManualPaused(true)
        coordinator.setAutoPauseReason(AutoPauseReason.APP_BACKGROUNDED, true)
        coordinator.setAutoPauseReason(AutoPauseReason.APP_BACKGROUNDED, false)

        assertTrue(coordinator.stats.value.isManuallyPaused)
        assertEquals(AudioSessionStatus.PausedManual, coordinator.stats.value.status)
        assertEquals(startsBeforeManual, source.startCount)

        coordinator.release()
    }

    @Test
    fun autoRetryAttemptsExactlyTwiceBeforeErrorAndManualRetryRecovers() = runTest {
        val source = FakeAudioSource()
        val clock = FakeClock()
        val coordinator = createCoordinator(source, clock)

        coordinator.start()
        assertEquals(1, source.startCount)

        // Initial attempt fails -> retry 1 scheduled after 400 ms.
        source.emitError(AudioErrorReason.INITIALIZATION_FAILED)
        assertEquals(
            AudioSessionStatus.Retrying(1, 2, AudioErrorReason.INITIALIZATION_FAILED),
            coordinator.stats.value.status,
        )
        advanceTimeBy(AudioConstants.AUTO_RETRY_DELAY_MS)
        runCurrent()
        assertEquals(2, source.startCount)

        // Retry 1 fails -> retry 2 scheduled after 400 ms.
        source.emitError(AudioErrorReason.READ_ERROR)
        assertEquals(
            AudioSessionStatus.Retrying(2, 2, AudioErrorReason.READ_ERROR),
            coordinator.stats.value.status,
        )
        advanceTimeBy(AudioConstants.AUTO_RETRY_DELAY_MS)
        runCurrent()
        assertEquals(3, source.startCount)

        // Retry 2 fails -> transitions to Error (no 3rd auto-retry).
        source.emitError(AudioErrorReason.READ_ERROR)
        assertEquals(AudioSessionStatus.Error(AudioErrorReason.READ_ERROR), coordinator.stats.value.status)
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(3, source.startCount)

        // Manual retry recovers cleanly.
        coordinator.retry()
        assertEquals(4, source.startCount)
        source.emitStarted()
        assertEquals(AudioSessionStatus.Running, coordinator.stats.value.status)

        coordinator.release()
    }

    @Test
    fun securityExceptionTransitionsToErrorWithoutRetrying() = runTest {
        val source = FakeAudioSource()
        val clock = FakeClock()
        val coordinator = createCoordinator(source, clock)

        coordinator.start()
        source.emitError(AudioErrorReason.PERMISSION_DENIED, SecurityException("No RECORD_AUDIO"))

        assertEquals(
            AudioSessionStatus.Error(AudioErrorReason.PERMISSION_DENIED),
            coordinator.stats.value.status,
        )
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(1, source.startCount)

        coordinator.release()
    }

    @Test
    fun staleListenerCallbacksAfterRestartOrReleaseAreIgnored() = runTest {
        val source = FakeAudioSource()
        val clock = FakeClock()
        val coordinator = createCoordinator(source, clock)

        coordinator.start()
        val staleListener = source.activeListener!!
        staleListener.onStarted(48_000)
        staleListener.onPcmBatch(ShortArray(2_400) { 10_000 }, 2_400, 48_000)

        // Restart via manual pause/resume and capture new listener.
        coordinator.setManualPaused(true)
        coordinator.setManualPaused(false)
        val freshListener = source.activeListener!!
        val sequenceBeforeStale = coordinator.snapshot.value.sequenceNumber

        // Stale callbacks from old epoch must NOT affect state or trigger errors.
        staleListener.onPcmBatch(ShortArray(2_400) { 20_000 }, 2_400, 48_000)
        staleListener.onError(AudioErrorReason.READ_ERROR)
        assertEquals(sequenceBeforeStale, coordinator.snapshot.value.sequenceNumber)
        assertEquals(AudioSessionStatus.Starting, coordinator.stats.value.status)

        // Fresh listener still works.
        freshListener.onStarted(48_000)
        assertEquals(AudioSessionStatus.Running, coordinator.stats.value.status)

        // Release ignores subsequent callbacks cleanly.
        coordinator.release()
        assertEquals(1, source.releaseCount)
        freshListener.onPcmBatch(ShortArray(2_400) { 20_000 }, 2_400, 48_000)
        freshListener.onError(AudioErrorReason.READ_ERROR)
        assertEquals(AudioSessionStatus.Running, coordinator.stats.value.status)
    }

    @Test
    fun firstValidPcmBatchResetsAutoRetryBudgetForLaterInterruptions() = runTest {
        val source = FakeAudioSource()
        val clock = FakeClock()
        val coordinator = createCoordinator(source, clock)

        coordinator.start()
        source.emitError(AudioErrorReason.INITIALIZATION_FAILED) // retry 1
        advanceTimeBy(AudioConstants.AUTO_RETRY_DELAY_MS)
        runCurrent()

        source.emitError(AudioErrorReason.INITIALIZATION_FAILED) // retry 2
        advanceTimeBy(AudioConstants.AUTO_RETRY_DELAY_MS)
        runCurrent()

        // Third attempt succeeds AND receives real PCM audio!
        source.emitStarted()
        source.emitSine(durationSec = 0.05, amplitude = 0.2)

        // A later unrelated interruption should get a fresh retry #1 of 2!
        source.emitError(AudioErrorReason.INTERRUPTED)
        assertEquals(
            AudioSessionStatus.Retrying(1, 2, AudioErrorReason.INTERRUPTED),
            coordinator.stats.value.status,
        )

        coordinator.release()
    }
}
