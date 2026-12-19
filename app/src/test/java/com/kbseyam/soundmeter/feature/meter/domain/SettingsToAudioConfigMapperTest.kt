package com.kbseyam.soundmeter.feature.meter.domain

import com.kbseyam.soundmeter.core.audio.AudioResponseMode
import com.kbseyam.soundmeter.core.settings.AppSettings
import com.kbseyam.soundmeter.core.settings.GraphDuration
import com.kbseyam.soundmeter.core.settings.ResponseMode
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsToAudioConfigMapperTest {

    private val mapper = SettingsToAudioConfigMapper()

    @Test
    fun mapsFastAndSlowSettingsAccurately() {
        val fastConfig = mapper.map(
            AppSettings(
                responseMode = ResponseMode.FAST,
                calibrationOffsetDb = -3f,
                graphDuration = GraphDuration.SECONDS_15,
            ),
        )
        assertEquals(AudioResponseMode.FAST, fastConfig.responseMode)
        assertEquals(-3f, fastConfig.calibrationOffsetDb, 0f)
        assertEquals(15, fastConfig.graphDurationSeconds)

        val slowConfig = mapper.map(
            AppSettings(
                responseMode = ResponseMode.SLOW,
                calibrationOffsetDb = 7f,
                graphDuration = GraphDuration.SECONDS_60,
            ),
        )
        assertEquals(AudioResponseMode.SLOW, slowConfig.responseMode)
        assertEquals(7f, slowConfig.calibrationOffsetDb, 0f)
        assertEquals(60, slowConfig.graphDurationSeconds)
    }

    @Test
    fun sanitizesCalibrationOffsetBeforePassingToEngine() {
        val clampedHigh = mapper.map(AppSettings(calibrationOffsetDb = 42.4f))
        assertEquals(20f, clampedHigh.calibrationOffsetDb, 0f)

        val nanOffset = mapper.map(AppSettings(calibrationOffsetDb = Float.NaN))
        assertEquals(0f, nanOffset.calibrationOffsetDb, 0f)

        val negZero = mapper.map(AppSettings(calibrationOffsetDb = -0f))
        assertEquals(0f.toRawBits(), negZero.calibrationOffsetDb.toRawBits())
    }
}
