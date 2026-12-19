package com.kbseyam.soundmeter.di

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.kbseyam.soundmeter.core.lifecycle.ProcessLifecycle
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object LifecycleModule {

    @Provides
    @Singleton
    @ProcessLifecycle
    fun provideProcessLifecycle(): Lifecycle = ProcessLifecycleOwner.get().lifecycle
}
