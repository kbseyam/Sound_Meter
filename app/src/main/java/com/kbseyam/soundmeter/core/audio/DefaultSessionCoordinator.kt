package com.kbseyam.soundmeter.core.audio

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Default implementation of [SessionCoordinator].
 *
 * Key guarantees:
 * - Zero dependency on `SettingsRepository` or `DataStore`.
 * - Fixed-capacity [FloatRingBuffer] allocated once for 60 s @ 20 Hz (1200 raw floats).
 * - Raw A-weighted values stored internally; calibration applied strictly at output time so
 *   mid-session calibration changes shift graph points, `Min / Avg / Max`, and `Peak Hold`
 *   uniformly without step jumps.
 * - `Peak Hold` tracked raw via [MonotonicClock] (3 s hold, instant drop on expiry).
 * - Active-only session timer driven by [MonotonicClock] (~1 Hz slow-path ticker).
 * - Separate manual pause vs. [AutoPauseReason] set.
 * - Up to 2 automatic retries (400 ms delay) on transient mic failures before entering
 *   [AudioSessionStatus.Error]; `SecurityException` never loops retries.
 * - Non-blocking `release()` safe to call from `ViewModel.onCleared()` on the Main thread.
 */
class DefaultSessionCoordinator internal constructor(
    private val audioSource: AudioSource,
    private val clock: MonotonicClock,
    private val backgroundDispatcher: CoroutineDispatcher,
    private val autoRetryDelayMs: Long = AudioConstants.AUTO_RETRY_DELAY_MS,
) : SessionCoordinator {

    @Inject
    constructor(
        audioSource: AudioSource,
    ) : this(
        audioSource = audioSource,
        clock = MonotonicClock.SYSTEM,
        backgroundDispatcher = Dispatchers.Default,
        autoRetryDelayMs = AudioConstants.AUTO_RETRY_DELAY_MS,
    )

    private val scope = CoroutineScope(SupervisorJob() + backgroundDispatcher)
    private val stateLock = Any()

    // Owned DSP engine and fixed-capacity ring buffer (raw A-weighted values, pre-calibration).
    private val analyzer = SoundLevelAnalyzer()
    private val ringBuffer = FloatRingBuffer(AudioConstants.RING_BUFFER_CAPACITY)

    private var config = AudioEngineConfig()
    private var activeSampleRateHz: Int = AudioConstants.DEFAULT_SAMPLE_RATE_HZ

    // Raw session stats (pre-calibration).
    private var latestRawDb: Float = Float.NaN
    private var minRawDb: Float = Float.NaN
    private var maxRawDb: Float = Float.NaN
    private var peakHoldRawDb: Float = Float.NaN
    private var peakHoldSetAtNanos: Long = 0L
    private var hasData: Boolean = false
    private var needsResumeGap: Boolean = false
    private var snapshotSequence: Long = 0L

    // Active-only session timer state (monotonic nanoseconds).
    private var accumulatedActiveNanos: Long = 0L
    private var activeSegmentStartNanos: Long? = null

    // Lifecycle & pause state.
    private var isManuallyPaused: Boolean = false
    private val activeAutoPauseReasons = mutableSetOf<AutoPauseReason>()
    private var status: AudioSessionStatus = AudioSessionStatus.Idle
    private var retryCount: Int = 0
    private var captureEpoch: Long = 0L
    private var isCaptureActive: Boolean = false
    private var isReleased: Boolean = false

    private var retryJob: Job? = null
    private var timerJob: Job? = null

    private val _snapshot = MutableStateFlow(
        MeterSnapshot(
            graphCapacity = config.graphDurationSeconds * AudioConstants.SNAPSHOT_RATE_HZ,
        ),
    )
    override val snapshot: StateFlow<MeterSnapshot> = _snapshot.asStateFlow()

    private val _stats = MutableStateFlow(SessionStatsState())
    override val stats: StateFlow<SessionStatsState> = _stats.asStateFlow()

    override fun updateConfig(config: AudioEngineConfig) {
        val snapshotToEmit: MeterSnapshot?
        val statsToEmit: SessionStatsState?
        synchronized(stateLock) {
            if (isReleased) return
            val previous = this.config
            if (previous == config) return
            this.config = config
            analyzer.setResponseMode(config.responseMode)

            val outputChanged = previous.calibrationOffsetDb != config.calibrationOffsetDb ||
                previous.graphDurationSeconds != config.graphDurationSeconds
            snapshotToEmit = if (outputChanged) buildSnapshotLocked() else null
            statsToEmit = if (previous.calibrationOffsetDb != config.calibrationOffsetDb) {
                buildStatsLocked(clock.nanoTime())
            } else {
                null
            }
        }
        snapshotToEmit?.let { _snapshot.value = it }
        statsToEmit?.let { _stats.value = it }
    }

    override fun start() {
        var startEpoch: Long? = null
        val statsToEmit: SessionStatsState?
        synchronized(stateLock) {
            if (isReleased || status !is AudioSessionStatus.Idle) return
            val now = clock.nanoTime()
            if (!canCaptureLocked()) {
                if (isManuallyPaused) {
                    status = AudioSessionStatus.PausedManual
                } else if (activeAutoPauseReasons.isNotEmpty()) {
                    status = AudioSessionStatus.PausedAuto(activeAutoPauseReasons.toSet())
                }
                statsToEmit = buildStatsLocked(now)
            } else {
                retryCount = 0
                startEpoch = beginCaptureStateLocked()
                statsToEmit = buildStatsLocked(now)
            }
        }
        statsToEmit?.let { _stats.value = it }
        startEpoch?.let { launchCapture(it) }
    }

    override fun setManualPaused(paused: Boolean) {
        var shouldStopSource = false
        var startEpoch: Long? = null
        val statsToEmit: SessionStatsState?

        synchronized(stateLock) {
            if (isReleased || isManuallyPaused == paused) return
            isManuallyPaused = paused
            val now = clock.nanoTime()

            if (paused) {
                shouldStopSource = stopCaptureStateLocked(now)
                status = AudioSessionStatus.PausedManual
                statsToEmit = buildStatsLocked(now)
            } else {
                if (activeAutoPauseReasons.isEmpty()) {
                    retryCount = 0
                    startEpoch = beginCaptureStateLocked()
                    statsToEmit = buildStatsLocked(now)
                } else {
                    status = AudioSessionStatus.PausedAuto(activeAutoPauseReasons.toSet())
                    statsToEmit = buildStatsLocked(now)
                }
            }
        }

        if (shouldStopSource) {
            audioSource.stop()
        }
        statsToEmit?.let { _stats.value = it }
        startEpoch?.let { launchCapture(it) }
    }

    override fun setAutoPauseReason(reason: AutoPauseReason, active: Boolean) {
        var shouldStopSource = false
        var startEpoch: Long? = null
        val statsToEmit: SessionStatsState?

        synchronized(stateLock) {
            if (isReleased) return
            val changed = if (active) {
                activeAutoPauseReasons.add(reason)
            } else {
                activeAutoPauseReasons.remove(reason)
            }
            if (!changed) return

            val now = clock.nanoTime()
            if (activeAutoPauseReasons.isNotEmpty()) {
                // Pause if currently capturing (or retrying/starting).
                shouldStopSource = stopCaptureStateLocked(now)
                if (!isManuallyPaused) {
                    status = AudioSessionStatus.PausedAuto(activeAutoPauseReasons.toSet())
                }
                statsToEmit = buildStatsLocked(now)
            } else {
                // All automatic pause reasons cleared.
                if (isManuallyPaused) {
                    // Respect persistent manual pause across settings/background round-trips.
                    statsToEmit = buildStatsLocked(now)
                } else {
                    retryCount = 0
                    startEpoch = beginCaptureStateLocked()
                    statsToEmit = buildStatsLocked(now)
                }
            }
        }

        if (shouldStopSource) {
            audioSource.stop()
        }
        statsToEmit?.let { _stats.value = it }
        startEpoch?.let { launchCapture(it) }
    }

    override fun retry() {
        var shouldStopSource = false
        var startEpoch: Long? = null
        val statsToEmit: SessionStatsState?

        synchronized(stateLock) {
            if (isReleased) return
            val now = clock.nanoTime()
            if (!canCaptureLocked()) {
                statsToEmit = buildStatsLocked(now)
            } else {
                shouldStopSource = stopCaptureStateLocked(now)
                retryCount = 0
                startEpoch = beginCaptureStateLocked()
                statsToEmit = buildStatsLocked(now)
            }
        }

        if (shouldStopSource) {
            audioSource.stop()
        }
        statsToEmit?.let { _stats.value = it }
        startEpoch?.let { launchCapture(it) }
    }

    override fun reset() {
        val snapshotToEmit: MeterSnapshot
        val statsToEmit: SessionStatsState
        synchronized(stateLock) {
            if (isReleased) return
            val now = clock.nanoTime()
            analyzer.resetAll()
            ringBuffer.clear()
            latestRawDb = Float.NaN
            minRawDb = Float.NaN
            maxRawDb = Float.NaN
            peakHoldRawDb = Float.NaN
            peakHoldSetAtNanos = 0L
            hasData = false
            needsResumeGap = false
            accumulatedActiveNanos = 0L
            if (activeSegmentStartNanos != null) {
                activeSegmentStartNanos = now
            }
            snapshotToEmit = buildSnapshotLocked()
            statsToEmit = buildStatsLocked(now)
        }
        _snapshot.value = snapshotToEmit
        _stats.value = statsToEmit
    }

    override fun release() {
        val jobToCancelRetry: Job?
        val jobToCancelTimer: Job?
        synchronized(stateLock) {
            if (isReleased) return
            isReleased = true
            captureEpoch += 1L
            isCaptureActive = false
            pauseTimerSegmentLocked(clock.nanoTime())
            jobToCancelRetry = retryJob
            retryJob = null
            jobToCancelTimer = timerJob
            timerJob = null
        }
        jobToCancelRetry?.cancel()
        jobToCancelTimer?.cancel()
        audioSource.release()
        scope.cancel()
    }

    private fun canCaptureLocked(): Boolean =
        !isReleased && !isManuallyPaused && activeAutoPauseReasons.isEmpty()

    private fun beginCaptureStateLocked(): Long {
        retryJob?.cancel()
        retryJob = null
        captureEpoch += 1L
        isCaptureActive = true
        status = AudioSessionStatus.Starting
        return captureEpoch
    }

    private fun stopCaptureStateLocked(nowNanos: Long): Boolean {
        val wasActive = isCaptureActive
        captureEpoch += 1L
        isCaptureActive = false
        retryJob?.cancel()
        retryJob = null
        timerJob?.cancel()
        timerJob = null
        pauseTimerSegmentLocked(nowNanos)
        if (hasData) {
            needsResumeGap = true
        }
        return wasActive
    }

    private fun pauseTimerSegmentLocked(nowNanos: Long) {
        val startedAt = activeSegmentStartNanos ?: return
        accumulatedActiveNanos += (nowNanos - startedAt).coerceAtLeast(0L)
        activeSegmentStartNanos = null
    }

    private fun elapsedActiveMillisLocked(nowNanos: Long): Long {
        val activePortion = activeSegmentStartNanos?.let { (nowNanos - it).coerceAtLeast(0L) } ?: 0L
        return (accumulatedActiveNanos + activePortion) / NANOS_PER_MS
    }

    private fun launchCapture(epoch: Long) {
        val listener = object : AudioSourceListener {
            override fun onStarted(sampleRateHz: Int) {
                handleStarted(epoch, sampleRateHz)
            }

            override fun onPcmBatch(buffer: ShortArray, sampleCount: Int, sampleRateHz: Int) {
                handlePcmBatch(epoch, buffer, sampleCount, sampleRateHz)
            }

            override fun onError(reason: AudioErrorReason, cause: Throwable?) {
                handleError(epoch, reason)
            }
        }
        audioSource.start(AudioStartConfig(), listener)
    }

    private fun handleStarted(epoch: Long, sampleRateHz: Int) {
        val statsToEmit: SessionStatsState
        synchronized(stateLock) {
            if (isReleased || epoch != captureEpoch || !isCaptureActive) return
            activeSampleRateHz = sampleRateHz
            analyzer.configureSampleRate(sampleRateHz)
            analyzer.resetFilterState()
            if (needsResumeGap && hasData) {
                ringBuffer.appendGap(AudioConstants.RESUME_GAP_SLOTS)
                needsResumeGap = false
            }
            status = AudioSessionStatus.Running
            val now = clock.nanoTime()
            if (activeSegmentStartNanos == null) {
                activeSegmentStartNanos = now
            }
            statsToEmit = buildStatsLocked(now)
        }
        _stats.value = statsToEmit
        startSessionTimerTicker(epoch)
    }

    private fun handlePcmBatch(
        epoch: Long,
        buffer: ShortArray,
        sampleCount: Int,
        sampleRateHz: Int,
    ) {
        if (sampleCount <= 0) return

        var snapshotToEmit: MeterSnapshot? = null
        var statsToEmit: SessionStatsState? = null

        synchronized(stateLock) {
            if (isReleased || epoch != captureEpoch || !isCaptureActive) return

            // Reset auto-retry counter only after real PCM data arrives, preventing infinite
            // retry loops if open succeeds but the first read immediately fails.
            retryCount = 0

            if (activeSampleRateHz != sampleRateHz) {
                activeSampleRateHz = sampleRateHz
                analyzer.configureSampleRate(sampleRateHz)
            }

            var emittedReading = false
            var minOrMaxOrHasDataChanged = false
            val now = clock.nanoTime()

            analyzer.processPcm(buffer, sampleCount) { rawDb ->
                emittedReading = true
                latestRawDb = rawDb
                ringBuffer.append(rawDb)

                if (!hasData) {
                    hasData = true
                    minRawDb = rawDb
                    maxRawDb = rawDb
                    peakHoldRawDb = rawDb
                    peakHoldSetAtNanos = now
                    minOrMaxOrHasDataChanged = true
                } else {
                    if (rawDb < minRawDb) {
                        minRawDb = rawDb
                        minOrMaxOrHasDataChanged = true
                    }
                    if (rawDb > maxRawDb) {
                        maxRawDb = rawDb
                        minOrMaxOrHasDataChanged = true
                    }
                    val holdExpired = (now - peakHoldSetAtNanos) >= AudioConstants.PEAK_HOLD_DURATION_NANOS
                    if (!peakHoldRawDb.isFinite() || rawDb >= peakHoldRawDb || holdExpired) {
                        peakHoldRawDb = rawDb
                        peakHoldSetAtNanos = now
                    }
                }
            }

            if (emittedReading) {
                snapshotToEmit = buildSnapshotLocked()
                if (minOrMaxOrHasDataChanged) {
                    statsToEmit = buildStatsLocked(now)
                }
            }
        }

        snapshotToEmit?.let { _snapshot.value = it }
        statsToEmit?.let { _stats.value = it }
    }

    private fun handleError(epoch: Long, reason: AudioErrorReason) {
        val statsToEmit: SessionStatsState
        var scheduledRetryAttempt: Int? = null
        var retryEpoch: Long? = null

        synchronized(stateLock) {
            if (isReleased || epoch != captureEpoch) return

            val now = clock.nanoTime()
            isCaptureActive = false
            timerJob?.cancel()
            timerJob = null
            pauseTimerSegmentLocked(now)
            if (hasData) {
                needsResumeGap = true
            }

            if (reason == AudioErrorReason.PERMISSION_DENIED) {
                status = AudioSessionStatus.Error(AudioErrorReason.PERMISSION_DENIED)
                statsToEmit = buildStatsLocked(now)
            } else if (canCaptureLocked() && retryCount < AudioConstants.MAX_AUTO_RETRIES) {
                retryCount += 1
                scheduledRetryAttempt = retryCount
                status = AudioSessionStatus.Retrying(
                    attempt = retryCount,
                    maxAttempts = AudioConstants.MAX_AUTO_RETRIES,
                    lastReason = reason,
                )
                captureEpoch += 1L
                retryEpoch = captureEpoch
                statsToEmit = buildStatsLocked(now)
            } else {
                status = AudioSessionStatus.Error(reason)
                statsToEmit = buildStatsLocked(now)
            }
        }

        _stats.value = statsToEmit

        val targetEpoch = retryEpoch
        if (scheduledRetryAttempt != null && targetEpoch != null) {
            scheduleAutoRetry(targetEpoch)
        }
    }

    private fun scheduleAutoRetry(expectedEpoch: Long) {
        val job = scope.launch {
            delay(autoRetryDelayMs)
            val startEpoch: Long?
            val statsToEmit: SessionStatsState?
            synchronized(stateLock) {
                if (isReleased || expectedEpoch != captureEpoch || !canCaptureLocked()) {
                    return@launch
                }
                isCaptureActive = true
                status = AudioSessionStatus.Starting
                startEpoch = expectedEpoch
                statsToEmit = buildStatsLocked(clock.nanoTime())
            }
            statsToEmit?.let { _stats.value = it }
            startEpoch?.let { launchCapture(it) }
        }
        synchronized(stateLock) {
            if (isReleased || expectedEpoch != captureEpoch) {
                job.cancel()
            } else {
                retryJob = job
            }
        }
    }

    private fun startSessionTimerTicker(expectedEpoch: Long) {
        val newJob = scope.launch {
            while (isActive) {
                delay(AudioConstants.SESSION_TIMER_TICK_MS)
                val tickStats = synchronized(stateLock) {
                    if (isReleased || expectedEpoch != captureEpoch || !isCaptureActive ||
                        status != AudioSessionStatus.Running
                    ) {
                        return@launch
                    }
                    buildStatsLocked(clock.nanoTime())
                }
                _stats.value = tickStats
            }
        }
        synchronized(stateLock) {
            timerJob?.cancel()
            if (isReleased || expectedEpoch != captureEpoch || !isCaptureActive) {
                newJob.cancel()
            } else {
                timerJob = newJob
            }
        }
    }

    private fun buildSnapshotLocked(): MeterSnapshot {
        val cal = config.calibrationOffsetDb
        val sliceCapacity = config.graphDurationSeconds * AudioConstants.SNAPSHOT_RATE_HZ
        snapshotSequence += 1L
        return MeterSnapshot(
            currentDb = AudioConstants.applyCalibration(latestRawDb, cal),
            peakHoldDb = AudioConstants.applyCalibration(peakHoldRawDb, cal),
            graphSamples = ringBuffer.copyLatestCalibrated(sliceCapacity, cal),
            graphCapacity = sliceCapacity,
            sampleRateHz = activeSampleRateHz,
            sequenceNumber = snapshotSequence,
        )
    }

    private fun buildStatsLocked(nowNanos: Long): SessionStatsState {
        val cal = config.calibrationOffsetDb
        val rawLeq = analyzer.currentRawLeqDb()
        return SessionStatsState(
            status = status,
            minDb = AudioConstants.applyCalibration(minRawDb, cal),
            avgDb = AudioConstants.applyCalibration(rawLeq, cal),
            maxDb = AudioConstants.applyCalibration(maxRawDb, cal),
            elapsedActiveMs = elapsedActiveMillisLocked(nowNanos),
            isManuallyPaused = isManuallyPaused,
            activeAutoPauseReasons = activeAutoPauseReasons.toSet(),
            hasData = hasData,
        )
    }

    companion object {
        private const val NANOS_PER_MS = 1_000_000L
    }
}
