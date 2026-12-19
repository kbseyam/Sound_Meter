package com.kbseyam.soundmeter.core.audio

/**
 * Configuration passed to [AudioSource.start].
 */
data class AudioStartConfig(
    val preferredSampleRatesHz: IntArray = AudioConstants.PREFERRED_SAMPLE_RATES_HZ,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AudioStartConfig) return false
        return preferredSampleRatesHz.contentEquals(other.preferredSampleRatesHz)
    }

    override fun hashCode(): Int = preferredSampleRatesHz.contentHashCode()
}

/**
 * Callbacks invoked directly on the dedicated audio capture thread (zero queue hand-off).
 *
 * Implementations must execute quickly without blocking or allocating per batch.
 */
interface AudioSourceListener {
    /** Called once the microphone stream has opened and started reading. */
    fun onStarted(sampleRateHz: Int)

    /**
     * Delivers a batch of mono 16-bit signed linear PCM samples.
     *
     * The [buffer] array is reused across calls; read only indices `0 until sampleCount`
     * during the callback invocation.
     */
    fun onPcmBatch(buffer: ShortArray, sampleCount: Int, sampleRateHz: Int)

    /** Called when capture fails to start or terminates unexpectedly. */
    fun onError(reason: AudioErrorReason, cause: Throwable? = null)
}

/**
 * Boundary interface for low-level microphone PCM capture.
 *
 * Production uses [AudioRecordAudioSource]; JVM unit tests supply a fake implementation.
 */
interface AudioSource {
    /**
     * Starts audio capture asynchronously on a dedicated background thread.
     * Must never block the caller (e.g., Main thread).
     */
    fun start(config: AudioStartConfig, listener: AudioSourceListener)

    /**
     * Signals capture to stop and release native resources without blocking the caller.
     * Safe to call repeatedly, from any thread, or before [start].
     */
    fun stop()

    /**
     * Stops capture and permanently releases any internal executor/helper resources.
     * Safe to call from the Main thread (e.g., `ViewModel.onCleared()`) without blocking.
     */
    fun release() {
        stop()
    }
}
