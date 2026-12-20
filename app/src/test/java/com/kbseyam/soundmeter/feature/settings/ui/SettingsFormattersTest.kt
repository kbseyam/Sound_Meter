package com.kbseyam.soundmeter.feature.settings.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class SettingsFormattersTest {

    private val enFormatter = SettingsFormatter(Locale.ENGLISH)
    private val arFormatter = SettingsFormatter(Locale.forLanguageTag("ar"))

    @Test
    fun buildCalibrationOptions_generatesExactRangeWithoutDrift() {
        val options = buildCalibrationOptions(minOffsetDb = -20f, maxOffsetDb = 20f, stepDb = 1f)
        assertEquals(41, options.size)
        assertEquals(-20f, options.first(), 0f)
        assertEquals(0f, options[20], 0f)
        assertEquals(20f, options.last(), 0f)
    }

    @Test
    fun buildCalibrationOptions_handlesInvalidInputsSafely() {
        assertEquals(listOf(0f), buildCalibrationOptions(-20f, 20f, 0f))
        assertEquals(listOf(0f), buildCalibrationOptions(20f, -20f, 1f))
        assertEquals(listOf(0f), buildCalibrationOptions(Float.NaN, 20f, 1f))
    }

    @Test
    fun findClosestOptionIndex_selectsExpectedOption() {
        val options = buildCalibrationOptions(minOffsetDb = -20f, maxOffsetDb = 20f, stepDb = 1f)
        assertEquals(0, findClosestOptionIndex(options, -25f))
        assertEquals(20, findClosestOptionIndex(options, 0f))
        assertEquals(20, findClosestOptionIndex(options, Float.NaN))
        assertEquals(24, findClosestOptionIndex(options, 3.8f))
        assertEquals(40, findClosestOptionIndex(options, 42f))
    }

    @Test
    fun formatCalibrationValue_isolatesSignsAndRespectsNumerals() {
        assertEquals("\u2066+2\u2069", enFormatter.formatCalibrationValue(2f, stepDb = 1f))
        assertEquals("\u2066-3\u2069", enFormatter.formatCalibrationValue(-3f, stepDb = 1f))
        assertEquals("\u20660\u2069", enFormatter.formatCalibrationValue(0f, stepDb = 1f))
        assertEquals("\u20660\u2069", enFormatter.formatCalibrationValue(-0f, stepDb = 1f))

        assertEquals("\u2066+٢\u2069", arFormatter.formatCalibrationValue(2f, stepDb = 1f))
        assertEquals("\u2066-٣\u2069", arFormatter.formatCalibrationValue(-3f, stepDb = 1f))
        assertEquals("\u2066٠\u2069", arFormatter.formatCalibrationValue(0f, stepDb = 1f))
    }

    @Test
    fun formatCalibrationWithUnit_isolatesSignedValueAndUnit() {
        assertEquals("\u2066+4\u00A0dB\u2069", enFormatter.formatCalibrationWithUnit(4f, 1f, "dB"))
        assertEquals("\u2066-2\u00A0dB\u2069", enFormatter.formatCalibrationWithUnit(-2f, 1f, "dB"))
        assertEquals("\u20660\u00A0dB\u2069", enFormatter.formatCalibrationWithUnit(0f, 1f, "dB"))
        assertEquals("\u2066+2.5\u00A0dB\u2069", enFormatter.formatCalibrationWithUnit(2.5f, 0.5f, "dB"))
        assertEquals("\u2066-2.5\u00A0dB\u2069", enFormatter.formatCalibrationWithUnit(-2.5f, 0.5f, "dB"))

        val arNeg = arFormatter.formatCalibrationWithUnit(-3f, 1f, "dB")
        assertEquals("\u2066-٣\u00A0dB\u2069", arNeg)
        assertFalse(arNeg.any { it in '0'..'9' })
        assertTrue(arNeg.contains("dB"))
    }

    @Test
    fun formatInt_respectsLocaleDefaultNumerals() {
        assertEquals("30", enFormatter.formatInt(30))
        assertEquals("٣٠", arFormatter.formatInt(30))
    }
}
