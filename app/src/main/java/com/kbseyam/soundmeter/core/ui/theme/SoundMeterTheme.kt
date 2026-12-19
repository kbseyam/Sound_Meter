package com.kbseyam.soundmeter.core.ui.theme

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * Convenience accessor for Sound Meter's theme-scoped extensions alongside [MaterialTheme].
 *
 * For motion specs, continue reading [MaterialTheme.motionScheme] directly
 * (`LocalMotionScheme` is no longer present in Material 3 1.6.0-alpha03).
 */
object SoundMeterTheme {
    val soundLevelColors: SoundLevelColors
        @Composable
        @ReadOnlyComposable
        get() = LocalSoundLevelColors.current
}

/**
 * Root theme for Sound Meter built on [MaterialExpressiveTheme] with:
 * - Always-on Dynamic Color (API 31+ minimum SDK; no static fallback palette).
 * - [MotionScheme.expressive] for UI chrome and navigation (never applied to live dB gauge/graph).
 * - Fixed semantic [SoundLevelColors] exposed via [LocalSoundLevelColors].
 * - [SoundMeterTypography] keeping baseline and `*Emphasized` styles aligned.
 * - [SoundMeterShapes] explicitly wired with [androidx.compose.material3.ShapeDefaults.Full]
 *   and [androidx.compose.material3.ShapeDefaults.None].
 *
 * Callers map app theme preference (`System / Dark / Light`) into [darkTheme], keeping this
 * package decoupled from `core/settings`.
 */
@Composable
fun SoundMeterTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = if (darkTheme) {
        dynamicDarkColorScheme(context)
    } else {
        dynamicLightColorScheme(context)
    }
    val soundLevelColors = if (darkTheme) DarkSoundLevelColors else LightSoundLevelColors

    CompositionLocalProvider(LocalSoundLevelColors provides soundLevelColors) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive(),
            shapes = SoundMeterShapes,
            typography = SoundMeterTypography,
            content = content,
        )
    }
}

@Composable
private fun ThemeTokensPreviewFixture() {
    val semanticColors = SoundMeterTheme.soundLevelColors
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "64.2",
                        style = SoundMeterReadoutTextStyles.liveDbReadout,
                        color = semanticColors.colorForDb(64.2f),
                    )
                    Text(
                        text = "dB",
                        style = SoundMeterReadoutTextStyles.liveDbUnit,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SemanticSwatch(semanticColors.quiet, semanticColors.quietContainer)
                SemanticSwatch(semanticColors.moderate, semanticColors.moderateContainer)
                SemanticSwatch(semanticColors.loud, semanticColors.loudContainer)
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = "01:24",
                    style = SoundMeterReadoutTextStyles.sessionTimer,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SemanticSwatch(primary: Color, container: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(MaterialTheme.shapes.full)
                .background(primary),
        )
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(MaterialTheme.shapes.small)
                .background(container),
        )
    }
}

@Preview(name = "Theme Tokens — Light", showBackground = true)
@Composable
private fun SoundMeterThemeLightPreview() {
    SoundMeterTheme(darkTheme = false) {
        ThemeTokensPreviewFixture()
    }
}

@Preview(
    name = "Theme Tokens — Dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    showBackground = true,
)
@Composable
private fun SoundMeterThemeDarkPreview() {
    SoundMeterTheme(darkTheme = true) {
        ThemeTokensPreviewFixture()
    }
}

@Preview(name = "Theme Tokens — Arabic RTL", locale = "ar", showBackground = true)
@Composable
private fun SoundMeterThemeRtlPreview() {
    SoundMeterTheme(darkTheme = false) {
        ThemeTokensPreviewFixture()
    }
}
