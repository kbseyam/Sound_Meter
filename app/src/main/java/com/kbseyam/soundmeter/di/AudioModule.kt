package com.kbseyam.soundmeter.di

import com.kbseyam.soundmeter.core.audio.AudioRecordAudioSource
import com.kbseyam.soundmeter.core.audio.AudioSource
import com.kbseyam.soundmeter.core.audio.DefaultSessionCoordinator
import com.kbseyam.soundmeter.core.audio.SessionCoordinator
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.components.ViewModelComponent
import dagger.hilt.android.scopes.ViewModelScoped

/**
 * ViewModel-scoped Hilt bindings for the audio engine.
 *
 * Ties capture and session history lifetime to `MeterViewModel` (`@ViewModelScoped`).
 * Kept completely decoupled from `SettingsRepository` and `DataStore`.
 */
@Module
@InstallIn(ViewModelComponent::class)
abstract class AudioModule {

    @Binds
    @ViewModelScoped
    abstract fun bindAudioSource(
        impl: AudioRecordAudioSource,
    ): AudioSource

    @Binds
    @ViewModelScoped
    abstract fun bindSessionCoordinator(
        impl: DefaultSessionCoordinator,
    ): SessionCoordinator
}
