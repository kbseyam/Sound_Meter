package com.kbseyam.soundmeter.core.lifecycle

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppForegroundObserverTest {

    private class FakeLifecycleOwner : LifecycleOwner {
        val registry: LifecycleRegistry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle = registry
    }

    @Test
    fun mainThreadConstruction_tracksStartAndStopTransitions() = runTest {
        val owner = FakeLifecycleOwner()
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        val observer = AppForegroundObserver(
            processLifecycle = owner.lifecycle,
            isMainThread = { true },
            postToMainThread = { it() },
        )
        val useCase = ObserveAppForegroundUseCase(observer)

        assertFalse(observer.isForeground.value)
        assertFalse(useCase().first())

        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        assertTrue(observer.isForeground.value)
        assertTrue(useCase().first())

        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        assertFalse(observer.isForeground.value)
        assertFalse(useCase().first())

        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        assertTrue(observer.isForeground.value)
    }

    @Test
    fun alreadyStartedLifecycle_initializesForegroundTrue() {
        val owner = FakeLifecycleOwner()
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)

        val observer = AppForegroundObserver(
            processLifecycle = owner.lifecycle,
            isMainThread = { true },
            postToMainThread = { it() },
        )

        assertTrue(observer.isForeground.value)
    }

    @Test
    fun offMainThreadConstruction_defersRegistrationToMainThread() {
        val owner = FakeLifecycleOwner()
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val postedActions = mutableListOf<() -> Unit>()

        val observer = AppForegroundObserver(
            processLifecycle = owner.lifecycle,
            isMainThread = { false },
            postToMainThread = { action -> postedActions.add(action) },
        )

        assertEquals(1, postedActions.size)
        assertFalse(observer.isForeground.value)

        postedActions.single().invoke()
        assertTrue(observer.isForeground.value)

        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        assertFalse(observer.isForeground.value)
    }
}
