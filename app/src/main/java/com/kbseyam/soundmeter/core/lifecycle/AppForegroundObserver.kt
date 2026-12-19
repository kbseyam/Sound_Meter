package com.kbseyam.soundmeter.core.lifecycle

import android.os.Handler
import android.os.Looper
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Qualifier
import javax.inject.Singleton

/**
 * Qualifier marking the process-wide [Lifecycle] from `ProcessLifecycleOwner`.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ProcessLifecycle

/**
 * Observes process-level foreground/background state without reacting to Activity
 * configuration changes (such as screen rotation).
 *
 * Designed to be a `@Singleton` scoped to the application process lifetime.
 * Registration is always performed on the main thread without blocking the caller.
 */
@Singleton
class AppForegroundObserver internal constructor(
    private val processLifecycle: Lifecycle,
    private val isMainThread: () -> Boolean,
    private val postToMainThread: (() -> Unit) -> Unit,
) {
    @Inject
    constructor(
        @ProcessLifecycle processLifecycle: Lifecycle,
    ) : this(
        processLifecycle = processLifecycle,
        isMainThread = { Looper.myLooper() == Looper.getMainLooper() },
        postToMainThread = { block -> Handler(Looper.getMainLooper()).post(block) },
    )

    private val attached = AtomicBoolean(false)
    private val _isForeground = MutableStateFlow(false)
    val isForeground: StateFlow<Boolean> = _isForeground.asStateFlow()

    private val lifecycleObserver = object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) {
            _isForeground.value = true
        }

        override fun onStop(owner: LifecycleOwner) {
            _isForeground.value = false
        }
    }

    init {
        if (isMainThread()) {
            attachOnMainThread()
        } else {
            postToMainThread(::attachOnMainThread)
        }
    }

    private fun attachOnMainThread() {
        if (!attached.compareAndSet(false, true)) return
        _isForeground.value = processLifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        processLifecycle.addObserver(lifecycleObserver)
    }
}
