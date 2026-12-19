package com.kbseyam.soundmeter.core.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatRingBufferTest {

    @Test
    fun wrapAroundPreservesChronologicalOrderAndFixedCapacity() {
        val buffer = FloatRingBuffer(capacity = 5)
        for (i in 1..8) {
            buffer.append(i * 10f)
        }

        assertEquals(5, buffer.size)
        assertArrayEquals(
            floatArrayOf(40f, 50f, 60f, 70f, 80f),
            buffer.copyLatestCalibrated(maxCount = 5, calibrationOffsetDb = 0f),
            0.0001f,
        )
    }

    @Test
    fun slicingShorterThenLongerDoesNotLoseHistory() {
        val buffer = FloatRingBuffer(capacity = AudioConstants.RING_BUFFER_CAPACITY)
        for (i in 1..1_000) {
            buffer.append(50f + (i % 10))
        }

        val shortSlice = buffer.copyLatestCalibrated(maxCount = 300, calibrationOffsetDb = 0f)
        val longSlice = buffer.copyLatestCalibrated(maxCount = 1_200, calibrationOffsetDb = 0f)

        assertEquals(300, shortSlice.size)
        assertEquals(1_000, longSlice.size)
        // Last 300 points of the long slice equal the short slice exactly.
        assertArrayEquals(
            shortSlice,
            longSlice.copyOfRange(longSlice.size - 300, longSlice.size),
            0.0001f,
        )
    }

    @Test
    fun calibrationShiftsFiniteValuesAndClampsWithoutMutatingGapsOrRawStorage() {
        val buffer = FloatRingBuffer(capacity = 10)
        buffer.append(50f)
        buffer.append(118f)
        buffer.appendGap(slots = 3)
        buffer.append(2f)

        val shiftedPlus = buffer.copyLatestCalibrated(maxCount = 10, calibrationOffsetDb = 5f)
        assertEquals(55f, shiftedPlus[0], 0.0001f)
        assertEquals(120f, shiftedPlus[1], 0.0001f) // clamped at max 120
        assertTrue(shiftedPlus[2].isNaN())
        assertTrue(shiftedPlus[3].isNaN())
        assertTrue(shiftedPlus[4].isNaN())
        assertEquals(7f, shiftedPlus[5], 0.0001f)

        val shiftedMinus = buffer.copyLatestCalibrated(maxCount = 10, calibrationOffsetDb = -5f)
        assertEquals(45f, shiftedMinus[0], 0.0001f)
        assertEquals(113f, shiftedMinus[1], 0.0001f) // raw 118 was never mutated/clamped
        assertTrue(shiftedMinus[2].isNaN())
        assertEquals(0f, shiftedMinus[5], 0.0001f) // clamped at min 0
    }

    @Test
    fun clearResetsSizeAndReturnsEmptySlice() {
        val buffer = FloatRingBuffer(capacity = 10)
        buffer.append(60f)
        buffer.appendGap(2)
        buffer.clear()

        assertEquals(0, buffer.size)
        assertEquals(0, buffer.copyLatestCalibrated(10, 0f).size)
    }
}
