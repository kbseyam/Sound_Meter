package com.kbseyam.soundmeter.core.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Process
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject

/**
 * Android [AudioRecord] implementation of [AudioSource].
 *
 * Design guarantees:
 * - Capture loop runs on a dedicated thread with [Process.THREAD_PRIORITY_AUDIO].
 * - PCM batches are delivered directly to [AudioSourceListener.onPcmBatch] on that same thread
 *   (no Producer-Consumer queue, no per-batch array allocations).
 * - [stop] is completely non-blocking for callers such as `ViewModel.onCleared()` on the Main
 *   thread: it flips an atomic flag, interrupts the capture thread, and dispatches
 *   `AudioRecord.stop()` onto a daemon cleanup executor.
 * - Each session's capture thread releases its own [AudioRecord] in `finally` under a
 *   per-session lock so concurrent stop helpers never race with `release()`.
 * - Rapid start/stop cycles wait on the previous session's finish latch **inside the new worker
 *   thread**, never on the caller's thread, preventing overlapping `AudioRecord` instances.
 */
class AudioRecordAudioSource @Inject constructor() : AudioSource {

    private val activeSession = AtomicReference<CaptureSession?>(null)
    private val released = AtomicBoolean(false)

    private val stopExecutor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "AudioStopHelper").apply { isDaemon = true }
    }

    override fun start(config: AudioStartConfig, listener: AudioSourceListener) {
        if (released.get()) return
        val newSession = CaptureSession(config = config, listener = listener)
        val previous = activeSession.getAndSet(newSession)
        if (previous != null) {
            signalStop(previous)
        }
        newSession.previousDoneLatch = previous?.doneLatch

        val worker = Thread(
            { runCaptureSession(newSession) },
            "SoundMeterAudioThread",
        ).apply {
            isDaemon = true
        }
        newSession.workerThread = worker
        worker.start()
    }

    override fun stop() {
        val session = activeSession.getAndSet(null) ?: return
        signalStop(session)
    }

    override fun release() {
        if (!released.compareAndSet(false, true)) return
        val session = activeSession.getAndSet(null)
        if (session != null) {
            signalStop(session)
        }
        stopExecutor.shutdown()
    }

    private fun signalStop(session: CaptureSession) {
        if (!session.stopRequested.compareAndSet(false, true)) return
        session.workerThread?.interrupt()
        // Dispatch AudioRecord.stop() off the calling thread so the Main thread never stalls
        // if an OEM audio HAL takes time to exit read().
        if (!stopExecutor.isShutdown) {
            try {
                stopExecutor.execute {
                    session.stopRecordIfOpen()
                }
            } catch (_: java.util.concurrent.RejectedExecutionException) {
                // release() raced with stop(); worker thread's finally block still stops & releases.
            }
        }
    }

    private fun runCaptureSession(session: CaptureSession) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        var audioRecord: AudioRecord? = null
        try {
            // Wait for any prior capture session to finish releasing its AudioRecord on THIS
            // background worker thread (never on the Main thread).
            session.previousDoneLatch?.await()
            if (session.stopRequested.get()) return

            val openResult = openAudioRecordWithFallback(session.config.preferredSampleRatesHz)
            if (openResult == null) {
                if (!session.stopRequested.get()) {
                    session.listener.onError(AudioErrorReason.INITIALIZATION_FAILED)
                }
                return
            }

            audioRecord = openResult.record
            val sampleRateHz = openResult.sampleRateHz
            val pcmBuffer = ShortArray(openResult.bufferSamples)

            synchronized(session.recordLock) {
                if (session.stopRequested.get()) return
                session.audioRecord = audioRecord
                audioRecord.startRecording()
            }

            if (audioRecord.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                if (!session.stopRequested.get()) {
                    session.listener.onError(AudioErrorReason.INITIALIZATION_FAILED)
                }
                return
            }

            session.listener.onStarted(sampleRateHz)

            while (!session.stopRequested.get() && !Thread.currentThread().isInterrupted) {
                val readCount = audioRecord.read(pcmBuffer, 0, pcmBuffer.size, AudioRecord.READ_BLOCKING)
                if (session.stopRequested.get()) break

                when {
                    readCount > 0 -> {
                        session.listener.onPcmBatch(pcmBuffer, readCount, sampleRateHz)
                    }
                    readCount == 0 -> {
                        // Continue waiting for next PCM frames unless stop was requested.
                        continue
                    }
                    else -> {
                        session.listener.onError(
                            reason = AudioErrorReason.READ_ERROR,
                            cause = IllegalStateException("AudioRecord.read failed with code $readCount"),
                        )
                        return
                    }
                }
            }
        } catch (se: SecurityException) {
            if (!session.stopRequested.get()) {
                session.listener.onError(AudioErrorReason.PERMISSION_DENIED, se)
            }
        } catch (_: InterruptedException) {
            // Expected during rapid stop/restart; exit quietly.
            if (!session.stopRequested.get()) {
                session.listener.onError(AudioErrorReason.INTERRUPTED)
            }
        } catch (ise: IllegalStateException) {
            if (!session.stopRequested.get()) {
                session.listener.onError(AudioErrorReason.INITIALIZATION_FAILED, ise)
            }
        } catch (t: Throwable) {
            if (!session.stopRequested.get()) {
                session.listener.onError(AudioErrorReason.READ_ERROR, t)
            }
        } finally {
            synchronized(session.recordLock) {
                val recordToRelease = session.audioRecord ?: audioRecord
                session.audioRecord = null
                if (recordToRelease != null) {
                    try {
                        if (recordToRelease.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                            recordToRelease.stop()
                        }
                    } catch (_: IllegalStateException) {
                        // Ignore if already stopped or uninitialized.
                    } finally {
                        recordToRelease.release()
                    }
                }
            }
            activeSession.compareAndSet(session, null)
            session.doneLatch.countDown()
        }
    }

    @SuppressLint("MissingPermission")
    private fun openAudioRecordWithFallback(preferredRates: IntArray): OpenAudioRecordResult? {
        for (sampleRateHz in preferredRates) {
            val minBufferBytes = AudioRecord.getMinBufferSize(
                sampleRateHz,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBufferBytes <= 0) continue

            // Target ~20–40 ms read chunks (aligned to even bytes) and never below 2x minBuffer.
            val targetChunkBytes = ((sampleRateHz / 25) * 2).coerceAtLeast(minBufferBytes)
            val bufferSizeBytes = maxOf(minBufferBytes * 2, targetChunkBytes)

            val candidate = try {
                AudioRecord.Builder()
                    .setAudioSource(MediaRecorder.AudioSource.MIC)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRateHz)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                            .build(),
                    )
                    .setBufferSizeInBytes(bufferSizeBytes)
                    .build()
            } catch (se: SecurityException) {
                throw se
            } catch (_: IllegalArgumentException) {
                continue
            } catch (_: UnsupportedOperationException) {
                continue
            }

            if (candidate.state == AudioRecord.STATE_INITIALIZED) {
                val chunkSamples = (sampleRateHz / 50).coerceAtLeast(256)
                    .coerceAtMost(bufferSizeBytes / 2)
                return OpenAudioRecordResult(
                    record = candidate,
                    sampleRateHz = sampleRateHz,
                    bufferSamples = chunkSamples,
                )
            } else {
                candidate.release()
            }
        }
        return null
    }

    private data class OpenAudioRecordResult(
        val record: AudioRecord,
        val sampleRateHz: Int,
        val bufferSamples: Int,
    )

    private class CaptureSession(
        val config: AudioStartConfig,
        val listener: AudioSourceListener,
    ) {
        val stopRequested = AtomicBoolean(false)
        val recordLock = Any()
        val doneLatch = CountDownLatch(1)

        @Volatile
        var previousDoneLatch: CountDownLatch? = null

        @Volatile
        var workerThread: Thread? = null

        @Volatile
        var audioRecord: AudioRecord? = null

        fun stopRecordIfOpen() {
            synchronized(recordLock) {
                val record = audioRecord ?: return
                try {
                    if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        record.stop()
                    }
                } catch (_: IllegalStateException) {
                    // Ignore if already stopped or released.
                }
            }
        }
    }
}
