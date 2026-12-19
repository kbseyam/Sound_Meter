package com.kbseyam.soundmeter.feature.meter.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLocale
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Unicode Left-to-Right Isolate (LRI) and Pop Directional Isolate (PDI). */
internal const val LTR_ISOLATE_START: String = "\u2066"
internal const val BIDI_ISOLATE_END: String = "\u2069"

/** Wraps [text] in Unicode LTR isolate characters so signs, colons, and units stay ordered in RTL. */
fun isolateLtr(text: String): String = "$LTR_ISOLATE_START$text$BIDI_ISOLATE_END"

/**
 * Resolves the numeric formatting [Locale] honoring the project's locale-default numeral policy:
 * Western digits (`0-9`) in English/non-Arabic locales and Eastern Arabic digits (`٠-٩`) in Arabic.
 */
fun resolveFormattingLocale(locale: Locale): Locale {
    if (locale.language.equals("ar", ignoreCase = true)) {
        return Locale.Builder()
            .setLocale(locale)
            .setUnicodeLocaleKeyword("nu", "arab")
            .build()
    }
    return locale
}

/**
 * Reusable, allocation-light formatter bound to a single [Locale].
 *
 * Cache an instance with `remember(locale)` in Compose UI; do NOT instantiate inside `Canvas.onDraw`.
 */
class MeterFormatter(locale: Locale) {

    val formattingLocale: Locale = resolveFormattingLocale(locale)

    private val integerFormat: NumberFormat = NumberFormat.getIntegerInstance(formattingLocale).apply {
        isGroupingUsed = false
    }

    private val decimalFormat: NumberFormat = NumberFormat.getNumberInstance(formattingLocale).apply {
        isGroupingUsed = false
        minimumFractionDigits = 1
        maximumFractionDigits = 1
    }

    private val twoDigitFormat: NumberFormat = NumberFormat.getIntegerInstance(formattingLocale).apply {
        isGroupingUsed = false
        minimumIntegerDigits = 2
    }

    /** Formats a raw or calibrated dB reading using integer (`64`) or 1-decimal (`64.2`) mode. */
    fun formatDbValue(
        value: Float,
        showDecimal: Boolean,
        placeholder: String = "—",
    ): String {
        if (!value.isFinite()) return placeholder
        return if (showDecimal) {
            val rounded = (value * 10f).roundToInt() / 10f
            val normalized = if (abs(rounded) < 0.05f) 0f else rounded
            decimalFormat.format(normalized.toDouble())
        } else {
            val rounded = value.roundToInt()
            integerFormat.format(if (rounded == 0) 0 else rounded)
        }
    }

    /** Formats a dB reading paired with its unit inside an LTR BiDi isolate. */
    fun formatDbWithUnit(
        value: Float,
        showDecimal: Boolean,
        unit: String,
        placeholder: String = "—",
    ): String {
        if (!value.isFinite()) return placeholder
        val numeric = formatDbValue(value, showDecimal, placeholder)
        return isolateLtr("$numeric\u00A0$unit")
    }

    /** Formats a calibration offset such as `+2 dB`, `-3 dB`, or `0 dB` inside an LTR BiDi isolate. */
    fun formatCalibrationOffset(offsetDb: Float, unit: String): String {
        if (!offsetDb.isFinite()) return isolateLtr("${integerFormat.format(0)}\u00A0$unit")
        val rounded = offsetDb.roundToInt()
        val sign = when {
            rounded > 0 -> "+"
            rounded < 0 -> "-"
            else -> ""
        }
        val magnitude = integerFormat.format(abs(rounded))
        return isolateLtr("$sign$magnitude\u00A0$unit")
    }

    /** Formats an integer count or graph tick using locale-appropriate numerals. */
    fun formatInt(value: Int): String = integerFormat.format(value)

    /**
     * Formats active elapsed duration as `MM:SS` (or `HH:MM:SS` once >= 1 hour)
     * wrapped in an LTR BiDi isolate so colons never flip inside RTL text.
     */
    fun formatElapsedTime(elapsedMs: Long): String {
        val totalSeconds = (elapsedMs.coerceAtLeast(0L)) / 1_000L
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        val formatted = if (hours > 0L) {
            "${twoDigitFormat.format(hours)}:${twoDigitFormat.format(minutes)}:${twoDigitFormat.format(seconds)}"
        } else {
            "${twoDigitFormat.format(minutes)}:${twoDigitFormat.format(seconds)}"
        }
        return isolateLtr(formatted)
    }
}

/**
 * Remembers a [MeterFormatter] tied to the active Compose configuration locale.
 */
@Composable
fun rememberMeterFormatter(): MeterFormatter {
    val activeLocale = LocalLocale.current.platformLocale
    return remember(activeLocale) { MeterFormatter(activeLocale) }
}
