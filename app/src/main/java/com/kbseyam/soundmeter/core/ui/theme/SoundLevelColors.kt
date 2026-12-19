package com.kbseyam.soundmeter.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Visual dB intensity bands used strictly for semantic color mapping.
 *
 * These are pure color tokens (no descriptive noise labels or warning thresholds).
 */
enum class SoundLevelBand {
    Quiet,
    Moderate,
    Loud;

    companion object {
        const val QUIET_UPPER_BOUND_DB: Float = 60f
        const val MODERATE_UPPER_BOUND_DB: Float = 85f

        /** Maps a calibrated dB reading to its semantic visual band. */
        fun fromDecibels(db: Float): SoundLevelBand = when {
            db < QUIET_UPPER_BOUND_DB -> Quiet
            db < MODERATE_UPPER_BOUND_DB -> Moderate
            else -> Loud
        }
    }
}

/**
 * Fixed semantic sound-level color tokens kept independent from dynamic wallpaper surfaces
 * so quiet, moderate, and loud readings remain immediately legible in both light and dark modes.
 */
@Immutable
data class SoundLevelColors(
    val quiet: Color,
    val onQuiet: Color,
    val quietContainer: Color,
    val onQuietContainer: Color,
    val moderate: Color,
    val onModerate: Color,
    val moderateContainer: Color,
    val onModerateContainer: Color,
    val loud: Color,
    val onLoud: Color,
    val loudContainer: Color,
    val onLoudContainer: Color,
) {
    /** Returns the primary semantic color for the given [band]. */
    fun colorFor(band: SoundLevelBand): Color = when (band) {
        SoundLevelBand.Quiet -> quiet
        SoundLevelBand.Moderate -> moderate
        SoundLevelBand.Loud -> loud
    }

    /** Returns the primary semantic color for the given calibrated [db] level. */
    fun colorForDb(db: Float): Color = colorFor(SoundLevelBand.fromDecibels(db))

    /** Returns the tonal container color for the given [band]. */
    fun containerColorFor(band: SoundLevelBand): Color = when (band) {
        SoundLevelBand.Quiet -> quietContainer
        SoundLevelBand.Moderate -> moderateContainer
        SoundLevelBand.Loud -> loudContainer
    }

    /** Returns the high-contrast foreground color paired with [containerColorFor]. */
    fun onContainerColorFor(band: SoundLevelBand): Color = when (band) {
        SoundLevelBand.Quiet -> onQuietContainer
        SoundLevelBand.Moderate -> onModerateContainer
        SoundLevelBand.Loud -> onLoudContainer
    }
}

internal val LightSoundLevelColors = SoundLevelColors(
    quiet = Color(0xFF006E4B),
    onQuiet = Color(0xFFFFFFFF),
    quietContainer = Color(0xFFBFF0D5),
    onQuietContainer = Color(0xFF002114),
    moderate = Color(0xFFA65300),
    onModerate = Color(0xFFFFFFFF),
    moderateContainer = Color(0xFFFFDCC2),
    onModerateContainer = Color(0xFF331700),
    loud = Color(0xFFBA1A20),
    onLoud = Color(0xFFFFFFFF),
    loudContainer = Color(0xFFFFDAD6),
    onLoudContainer = Color(0xFF410002),
)

internal val DarkSoundLevelColors = SoundLevelColors(
    quiet = Color(0xFF6DDBAA),
    onQuiet = Color(0xFF003824),
    quietContainer = Color(0xFF005236),
    onQuietContainer = Color(0xFFBFF0D5),
    moderate = Color(0xFFFFB779),
    onModerate = Color(0xFF4F2500),
    moderateContainer = Color(0xFF733800),
    onModerateContainer = Color(0xFFFFDCC2),
    loud = Color(0xFFFFB4AB),
    onLoud = Color(0xFF690005),
    loudContainer = Color(0xFF93000B),
    onLoudContainer = Color(0xFFFFDAD6),
)

/**
 * Provides [SoundLevelColors] matching the active light/dark app theme.
 * Access through [SoundMeterTheme.soundLevelColors].
 */
val LocalSoundLevelColors = staticCompositionLocalOf { LightSoundLevelColors }
