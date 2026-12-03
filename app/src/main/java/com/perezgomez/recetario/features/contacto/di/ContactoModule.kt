package com.perezgomez.recetario.features.contacto.di

import com.perezgomez.recetario.features.contacto.data.repositories.RemoteContactoRepository
import com.perezgomez.recetario.features.contacto.domain.repositories.ContactoRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Punto único de vinculación Hilt para el módulo de Contáctame.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class ContactoModule {

    @Binds
    @Singleton
    abstract fun bindContactoRepository(
        impl: RemoteContactoRepository,
    ): ContactoRepository
}
