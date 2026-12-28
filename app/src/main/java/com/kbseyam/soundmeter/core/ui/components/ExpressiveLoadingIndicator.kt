package com.kbseyam.soundmeter.core.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LoadingIndicatorDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import com.kbseyam.soundmeter.core.ui.theme.SoundMeterTheme

/**
 * Curated [RoundedPolygon] morph sequences isolating `@OptIn(ExperimentalMaterial3ExpressiveApi::class)`
 * references to [MaterialShapes] inside `core/ui/components`.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
object ExpressiveIndicatorShapes {
    /** Soft organic morphing sequence for mic initialization and automatic retry states. */
    val initializingPolygons: List<RoundedPolygon> by lazy {
        listOf(
            MaterialShapes.SoftBurst,
            MaterialShapes.Cookie9Sided,
            MaterialShapes.Oval,
            MaterialShapes.SoftBoom,
            MaterialShapes.Circle,
        )
    }

    /** Polygon suitable for permission prompt badge backgrounds. */
    val permissionBadgePolygon: RoundedPolygon
        get() = MaterialShapes.Cookie9Sided

    /** Polygon suitable for recoverable error badge backgrounds. */
    val errorBadgePolygon: RoundedPolygon
        get() = MaterialShapes.SoftBurst

    /** Converts a [RoundedPolygon] into a Compose [Shape] (cached internally by Material 3). */
    @Composable
    fun toShape(polygon: RoundedPolygon): Shape = polygon.toShape()
}

/**
 * Indeterminate wrapper around Material 3 `1.6.0-alpha03` [LoadingIndicator], keeping
 * `@OptIn(ExperimentalMaterial3ExpressiveApi::class)` scoped here.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveLoadingIndicator(
    modifier: Modifier = Modifier,
    color: Color = LoadingIndicatorDefaults.indicatorColor,
    polygons: List<RoundedPolygon> = ExpressiveIndicatorShapes.initializingPolygons,
) {
    LoadingIndicator(
        modifier = modifier,
        color = color,
        polygons = polygons,
    )
}

/**
 * Determinate wrapper around Material 3 `1.6.0-alpha03` [LoadingIndicator].
 * Reads [progress] inside Draw/Layout via lambda deferral.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveLoadingIndicator(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = LoadingIndicatorDefaults.indicatorColor,
    polygons: List<RoundedPolygon> = LoadingIndicatorDefaults.DeterminateIndicatorPolygons,
) {
    LoadingIndicator(
        progress = progress,
        modifier = modifier,
        color = color,
        polygons = polygons,
    )
}

/**
 * Indeterminate wrapper around Material 3 `1.6.0-alpha03` [ContainedLoadingIndicator], keeping
 * `@OptIn(ExperimentalMaterial3ExpressiveApi::class)` scoped here.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveContainedLoadingIndicator(
    modifier: Modifier = Modifier,
    containerColor: Color = LoadingIndicatorDefaults.containedContainerColor,
    indicatorColor: Color = LoadingIndicatorDefaults.containedIndicatorColor,
    containerShape: Shape = LoadingIndicatorDefaults.containerShape,
    polygons: List<RoundedPolygon> = ExpressiveIndicatorShapes.initializingPolygons,
) {
    ContainedLoadingIndicator(
        modifier = modifier,
        containerColor = containerColor,
        indicatorColor = indicatorColor,
        containerShape = containerShape,
        polygons = polygons,
    )
}

/**
 * Determinate wrapper around Material 3 `1.6.0-alpha03` [ContainedLoadingIndicator].
 * Reads [progress] inside Draw/Layout via lambda deferral.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveContainedLoadingIndicator(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    containerColor: Color = LoadingIndicatorDefaults.containedContainerColor,
    indicatorColor: Color = LoadingIndicatorDefaults.containedIndicatorColor,
    containerShape: Shape = LoadingIndicatorDefaults.containerShape,
    polygons: List<RoundedPolygon> = LoadingIndicatorDefaults.DeterminateIndicatorPolygons,
) {
    ContainedLoadingIndicator(
        progress = progress,
        modifier = modifier,
        containerColor = containerColor,
        indicatorColor = indicatorColor,
        containerShape = containerShape,
        polygons = polygons,
    )
}

@Composable
private fun LoadingIndicatorPreviewFixture() {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExpressiveLoadingIndicator()
            ExpressiveContainedLoadingIndicator()
        }
    }
}

@Preview(name = "LoadingIndicator — Light", showBackground = true)
@Composable
private fun ExpressiveLoadingIndicatorLightPreview() {
    SoundMeterTheme(darkTheme = false) {
        LoadingIndicatorPreviewFixture()
    }
}

@Preview(
    name = "LoadingIndicator — Dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    showBackground = true,
)
@Composable
private fun ExpressiveLoadingIndicatorDarkPreview() {
    SoundMeterTheme(darkTheme = true) {
        LoadingIndicatorPreviewFixture()
    }
}
