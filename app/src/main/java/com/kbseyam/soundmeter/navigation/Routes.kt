package com.kbseyam.soundmeter.navigation

import androidx.navigation3.runtime.NavKey
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic

/**
 * Root live sound level meter destination. Never popped from the back stack.
 */
@Serializable
data object MeterRoute : NavKey

/**
 * Modal-like settings destination pushed on top of [MeterRoute].
 */
@Serializable
data object SettingsRoute : NavKey

/**
 * Explicit [SavedStateConfiguration] for R8-safe, reflection-free Navigation 3 back stack
 * serialization on Android.
 */
val SoundMeterSavedStateConfiguration: SavedStateConfiguration = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(MeterRoute::class, MeterRoute.serializer())
            subclass(SettingsRoute::class, SettingsRoute.serializer())
        }
    }
}
