package com.kbseyam.soundmeter.core.ui.theme

import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Shapes

/**
 * App shape scale explicitly referencing Material 3 Expressive [ShapeDefaults.Full]
 * and [ShapeDefaults.None] alongside the standard corner tokens.
 */
val SoundMeterShapes: Shapes = Shapes(
    extraSmall = ShapeDefaults.ExtraSmall,
    small = ShapeDefaults.Small,
    medium = ShapeDefaults.Medium,
    large = ShapeDefaults.Large,
    extraLarge = ShapeDefaults.ExtraLarge,
    largeIncreased = ShapeDefaults.LargeIncreased,
    extraLargeIncreased = ShapeDefaults.ExtraLargeIncreased,
    extraExtraLarge = ShapeDefaults.ExtraExtraLarge,
    full = ShapeDefaults.Full,
    none = ShapeDefaults.None,
)
