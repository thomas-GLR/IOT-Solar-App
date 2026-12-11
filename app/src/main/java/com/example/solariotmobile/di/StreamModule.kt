package com.example.solariotmobile.di

import com.example.solariotmobile.repository.SseTemperatureStream
import com.example.solariotmobile.repository.TemperatureStream
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * StreamModule tells Hilt which class to use when someone asks for the TemperatureStream interface.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class StreamModule {

    @Binds
    abstract fun bindTemperatureStream(impl: SseTemperatureStream): TemperatureStream
}
