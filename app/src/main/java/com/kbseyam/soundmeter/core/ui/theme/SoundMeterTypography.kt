package com.kbseyam.soundmeter.core.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * OpenType feature flag enforcing tabular (fixed-width) numerals so live dB readings,
 * stats, Peak Hold values, and session timers do not jitter horizontally on updates.
 */
const val TABULAR_NUMERALS_FEATURE: String = "tnum"

/**
 * App typography preserving all Material 3 Expressive baseline and `*Emphasized` styles
 * aligned to the system default sans-serif [FontFamily].
 */
val SoundMeterTypography: Typography = Typography(fontFamily = FontFamily.Default)

/**
 * Returns a copy of this [TextStyle] with tabular numeral spacing (`tnum`).
 * Preserves any existing unrelated font feature settings when appended.
 */
fun TextStyle.withTabularFigures(): TextStyle {
    val existing = fontFeatureSettings
    val updated = when {
        existing.isNullOrBlank() -> TABULAR_NUMERALS_FEATURE
        existing.split(',').any { it.trim() == TABULAR_NUMERALS_FEATURE } -> existing
        else -> "$existing, $TABULAR_NUMERALS_FEATURE"
    }
    return copy(fontFeatureSettings = updated)
}

/**
 * Dedicated numeric readout text styles for live measurement UI.
 *
 * Pair formatted numeric values with LTR BiDi isolation when rendering inside RTL locales.
 */
object SoundMeterReadoutTextStyles {
    /** Hero live decibel readout (72.sp, tabular figures, tight line height). */
    val liveDbReadout: TextStyle
        @Composable
        @ReadOnlyComposable
        get() {
            val isArabic = LocalLocale.current.platformLocale.language.equals("ar", ignoreCase = true)
            return MaterialTheme.typography.displayLargeEmphasized.copy(
                fontSize = 72.sp,
                lineHeight = 76.sp,
                // Negative letter-spacing causes Arabic decimal numerals (e.g. `٦٤٫٢`) to wrap to two lines.
                letterSpacing = if (isArabic) 0.sp else (-1.5).sp,
                fontWeight = FontWeight.SemiBold,
            ).withTabularFigures()
        }

    /** Unit label paired beside the live decibel readout (`dB`). */
    val liveDbUnit: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.typography.headlineSmallEmphasized

    /** Tabular style for session stats (`Min / Avg / Max`). */
    val statValue: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.typography.titleLargeEmphasized.withTabularFigures()

    /** Tabular style for the Peak Hold readout. */
    val peakHoldValue: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.typography.titleMediumEmphasized.withTabularFigures()

    /** Tabular style for the active session timer (`MM:SS` / `HH:MM:SS`). */
    val sessionTimer: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.typography.labelLargeEmphasized.withTabularFigures()
}
