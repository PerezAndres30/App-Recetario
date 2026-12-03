package com.perezgomez.recetario.core.hardware.voz.di

import com.perezgomez.recetario.core.hardware.voz.data.AndroidSpeechRecognizerEngine
import com.perezgomez.recetario.core.hardware.voz.domain.ReconocedorVozEngine
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class VozModule {

    @Binds
    @Singleton
    abstract fun bindReconocedorVozEngine(
        impl: AndroidSpeechRecognizerEngine,
    ): ReconocedorVozEngine
}
