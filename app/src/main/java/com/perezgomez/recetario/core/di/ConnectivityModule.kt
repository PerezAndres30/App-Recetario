package com.perezgomez.recetario.core.di

import com.perezgomez.recetario.core.network.AndroidObservadorConectividad
import com.perezgomez.recetario.core.network.ObservadorConectividad
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ConnectivityModule {

    @Binds
    @Singleton
    abstract fun bindObservadorConectividad(
        impl: AndroidObservadorConectividad,
    ): ObservadorConectividad
}
