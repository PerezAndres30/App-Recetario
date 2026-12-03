package com.perezgomez.recetario.features.contacto.di

import com.perezgomez.recetario.features.contacto.data.repositories.PendingRemoteContactoRepository
import com.perezgomez.recetario.features.contacto.domain.repositories.ContactoRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Punto único de vinculación Hilt para el módulo de Contáctame.
 * Al recibir el contrato oficial del backend, basta sustituir
 * [PendingRemoteContactoRepository] por la implementación remota real.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class ContactoModule {

    @Binds
    @Singleton
    abstract fun bindContactoRepository(
        impl: PendingRemoteContactoRepository,
    ): ContactoRepository
}
