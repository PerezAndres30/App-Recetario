package com.perezgomez.recetario.core.hardware.storage.di

import com.perezgomez.recetario.core.hardware.storage.data.AndroidAlmacenTemporalFotos
import com.perezgomez.recetario.core.hardware.storage.domain.AlmacenTemporalFotos
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class StorageModule {

    @Binds
    @Singleton
    abstract fun bindAlmacenTemporalFotos(
        impl: AndroidAlmacenTemporalFotos,
    ): AlmacenTemporalFotos
}
