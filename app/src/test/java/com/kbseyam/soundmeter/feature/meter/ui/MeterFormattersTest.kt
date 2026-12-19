package com.kbseyam.soundmeter.feature.meter.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class MeterFormattersTest {

    private val enFormatter = MeterFormatter(Locale.ENGLISH)
    private val arFormatter = MeterFormatter(Locale.forLanguageTag("ar"))

    @Test
    fun englishDbValue_formatsIntegerAndDecimalWithWesternDigits() {
        assertEquals("64", enFormatter.formatDbValue(64.4f, showDecimal = false))
        assertEquals("64.2", enFormatter.formatDbValue(64.24f, showDecimal = true))
        assertEquals("0", enFormatter.formatDbValue(-0.01f, showDecimal = false))
        assertEquals("0.0", enFormatter.formatDbValue(-0.01f, showDecimal = true))
        assertEquals("—", enFormatter.formatDbValue(Float.NaN, showDecimal = true))
        assertEquals("—", enFormatter.formatDbValue(Float.POSITIVE_INFINITY, showDecimal = false))
    }

    @Test
    fun arabicDbValue_usesEasternArabicDigits() {
        val intText = arFormatter.formatDbValue(64.2f, showDecimal = false)
        val decText = arFormatter.formatDbValue(64.2f, showDecimal = true)
        assertTrue("Expected Eastern Arabic digits in '$intText'", intText.contains('٦') && intText.contains('٤'))
        assertTrue("Expected Eastern Arabic digits in '$decText'", decText.contains('٦') && decText.contains('٤') && decText.contains('٢'))
        assertFalse("Did not expect Western digits in '$intText'", intText.any { it in '0'..'9' })
    }

    @Test
    fun formatDbWithUnit_wrapsInLtrIsolate() {
        val en = enFormatter.formatDbWithUnit(64.2f, showDecimal = true, unit = "dB")
        assertEquals("\u206664.2\u00A0dB\u2069", en)

        val ar = arFormatter.formatDbWithUnit(64f, showDecimal = false, unit = "dB")
        assertTrue(ar.startsWith(LTR_ISOLATE_START))
        assertTrue(ar.endsWith(BIDI_ISOLATE_END))
        assertTrue(ar.contains("dB"))
        assertTrue(ar.contains('٦') && ar.contains('٤'))
    }

    @Test
    fun formatCalibrationOffset_includesExplicitSignAndIsolate() {
        assertEquals("\u2066+2\u00A0dB\u2069", enFormatter.formatCalibrationOffset(2f, "dB"))
        assertEquals("\u2066-3\u00A0dB\u2069", enFormatter.formatCalibrationOffset(-3f, "dB"))
        assertEquals("\u20660\u00A0dB\u2069", enFormatter.formatCalibrationOffset(0f, "dB"))
        assertEquals("\u20660\u00A0dB\u2069", enFormatter.formatCalibrationOffset(-0.0f, "dB"))
        assertEquals("\u20660\u00A0dB\u2069", enFormatter.formatCalibrationOffset(Float.NaN, "dB"))

        val arPos = arFormatter.formatCalibrationOffset(5f, "dB")
        assertEquals("\u2066+٥\u00A0dB\u2069", arPos)
        val arNeg = arFormatter.formatCalibrationOffset(-2f, "dB")
        assertEquals("\u2066-٢\u00A0dB\u2069", arNeg)
    }

    @Test
    fun formatElapsedTime_formatsMmSsAndHhMmSsWithIsolate() {
        assertEquals("\u206600:00\u2069", enFormatter.formatElapsedTime(0L))
        assertEquals("\u206600:00\u2069", enFormatter.formatElapsedTime(-5_000L))
        assertEquals("\u206601:24\u2069", enFormatter.formatElapsedTime(84_900L))
        assertEquals("\u206601:02:03\u2069", enFormatter.formatElapsedTime(3_723_000L))

        val arTimer = arFormatter.formatElapsedTime(84_000L)
        assertEquals("\u2066٠١:٢٤\u2069", arTimer)
    }

    @Test
    fun formatInt_respectsLocaleNumerals() {
        assertEquals("120", enFormatter.formatInt(120))
        assertEquals("١٢٠", arFormatter.formatInt(120))
    }

    @Test
    fun resolveFormattingLocale_addsNuArabOnlyForArabic() {
        assertEquals("arab", resolveFormattingLocale(Locale.forLanguageTag("ar")).getUnicodeLocaleType("nu"))
        assertEquals("arab", resolveFormattingLocale(Locale.forLanguageTag("ar-EG")).getUnicodeLocaleType("nu"))
        assertEquals(null, resolveFormattingLocale(Locale.ENGLISH).getUnicodeLocaleType("nu"))
    }
}
