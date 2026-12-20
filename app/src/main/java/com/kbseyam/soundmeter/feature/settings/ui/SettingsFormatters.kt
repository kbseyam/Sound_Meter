package com.kbseyam.soundmeter.feature.settings.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLocale
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Unicode Left-to-Right Isolate (LRI) and Pop Directional Isolate (PDI). */
private const val LTR_ISOLATE_START: String = "\u2066"
private const val BIDI_ISOLATE_END: String = "\u2069"

/** Wraps [text] in Unicode LTR isolate characters so signs and units stay ordered in RTL. */
internal fun isolateSettingsLtr(text: String): String =
    "$LTR_ISOLATE_START$text$BIDI_ISOLATE_END"

/**
 * Resolves the numeric formatting [Locale] honoring Part 6's confirmed locale-default policy:
 * Western digits (`0-9`) in English/non-Arabic locales and Eastern Arabic digits (`٠-٩`) in Arabic.
 */
internal fun resolveSettingsFormattingLocale(locale: Locale): Locale {
    if (locale.language.equals("ar", ignoreCase = true)) {
        return Locale.Builder()
            .setLocale(locale)
            .setUnicodeLocaleKeyword("nu", "arab")
            .build()
    }
    return locale
}

/**
 * Generates discrete calibration offset values from [minOffsetDb] to [maxOffsetDb] in [stepDb]
 * increments using integer multiplication to avoid floating-point drift.
 */
internal fun buildCalibrationOptions(
    minOffsetDb: Float,
    maxOffsetDb: Float,
    stepDb: Float,
): List<Float> {
    if (!minOffsetDb.isFinite() || !maxOffsetDb.isFinite() || !stepDb.isFinite() || stepDb <= 0f) {
        return listOf(0f)
    }
    if (maxOffsetDb < minOffsetDb) return listOf(0f)
    val count = ((maxOffsetDb - minOffsetDb) / stepDb).roundToInt().coerceAtLeast(0)
    return List(count + 1) { index ->
        val raw = minOffsetDb + index * stepDb
        if (abs(raw) < 0.0001f) 0f else raw
    }
}

/**
 * Finds the index in [options] closest to [value].
 */
internal fun findClosestOptionIndex(options: List<Float>, value: Float): Int {
    if (options.isEmpty()) return 0
    if (!value.isFinite()) return options.indexOfFirst { it == 0f }.coerceAtLeast(0)
    var bestIndex = 0
    var bestDistance = Float.MAX_VALUE
    for (i in options.indices) {
        val distance = abs(options[i] - value)
        if (distance < bestDistance) {
            bestDistance = distance
            bestIndex = i
        }
    }
    return bestIndex
}

/**
 * Reusable, allocation-light formatter for Settings values bound to a single [Locale].
 * Kept inside `feature/settings/ui` so `feature/settings` has zero imports from `feature/meter`.
 */
internal class SettingsFormatter(locale: Locale) {

    val formattingLocale: Locale = resolveSettingsFormattingLocale(locale)

    private val integerFormat: NumberFormat = NumberFormat.getIntegerInstance(formattingLocale).apply {
        isGroupingUsed = false
    }

    private val decimalFormat: NumberFormat = NumberFormat.getNumberInstance(formattingLocale).apply {
        isGroupingUsed = false
        minimumFractionDigits = 1
        maximumFractionDigits = 1
    }

    /** Formats an integer count (such as graph duration seconds) with locale-appropriate numerals. */
    fun formatInt(value: Int): String = integerFormat.format(value)

    /**
     * Formats a signed calibration offset number (without unit), e.g. `+2`, `-3`, `0`
     * (or `+2.5`, `-2.5`, `0.0` when [stepDb] is fractional), isolated as LTR so the
     * sign stays attached to the leading side in Arabic RTL.
     */
    fun formatCalibrationValue(offsetDb: Float, stepDb: Float): String {
        val useDecimal = stepDb < 1f
        val safeValue = if (offsetDb.isFinite()) offsetDb else 0f
        return if (useDecimal) {
            val rounded = (safeValue * 10f).roundToInt() / 10f
            val normalized = if (abs(rounded) < 0.05f) 0f else rounded
            val sign = when {
                normalized > 0f -> "+"
                normalized < 0f -> "-"
                else -> ""
            }
            isolateSettingsLtr("$sign${decimalFormat.format(abs(normalized).toDouble())}")
        } else {
            val rounded = safeValue.roundToInt()
            val sign = when {
                rounded > 0 -> "+"
                rounded < 0 -> "-"
                else -> ""
            }
            isolateSettingsLtr("$sign${integerFormat.format(abs(rounded))}")
        }
    }

    /**
     * Formats a signed calibration offset paired with its unit (e.g. `+2 dB`, `-2 dB`, `0 dB`)
     * inside an LTR BiDi isolate so sign and Latin `dB` remain correctly ordered in Arabic RTL.
     */
    fun formatCalibrationWithUnit(offsetDb: Float, stepDb: Float, unit: String): String {
        val useDecimal = stepDb < 1f
        val safeValue = if (offsetDb.isFinite()) offsetDb else 0f
        val raw = if (useDecimal) {
            val rounded = (safeValue * 10f).roundToInt() / 10f
            val normalized = if (abs(rounded) < 0.05f) 0f else rounded
            val sign = when {
                normalized > 0f -> "+"
                normalized < 0f -> "-"
                else -> ""
            }
            "$sign${decimalFormat.format(abs(normalized).toDouble())}\u00A0$unit"
        } else {
            val rounded = safeValue.roundToInt()
            val sign = when {
                rounded > 0 -> "+"
                rounded < 0 -> "-"
                else -> ""
            }
            "$sign${integerFormat.format(abs(rounded))}\u00A0$unit"
        }
        return isolateSettingsLtr(raw)
    }
}

/**
 * Remembers a [SettingsFormatter] tied to the active Compose configuration locale.
 */
@Composable
internal fun rememberSettingsFormatter(): SettingsFormatter {
    val activeLocale = LocalLocale.current.platformLocale
    return remember(activeLocale) { SettingsFormatter(activeLocale) }
}
