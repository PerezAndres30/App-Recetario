package com.perezgomez.recetario.core.hardware.vibracion.di

import com.perezgomez.recetario.core.hardware.vibracion.data.VibradorRepositoryImpl
import com.perezgomez.recetario.core.hardware.vibracion.domain.VibradorEngine
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class VibracionModule {

    @Binds
    @Singleton
    abstract fun bindVibradorEngine(
        impl: VibradorRepositoryImpl,
    ): VibradorEngine
}
