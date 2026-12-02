package com.perezgomez.recetario.features.follow.di

import com.perezgomez.recetario.features.follow.data.repositories.SimulatedFollowRepository
import com.perezgomez.recetario.features.follow.domain.repositories.FollowRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Módulo Hilt dedicado para la funcionalidad de seguimiento de cocineros (Follow).
 *
 * Punto único de sustitución: cuando el backend publique los contratos oficiales de Follow,
 * bastará con enlazar aquí la futura implementación remota (`RemoteFollowRepository`) sin
 * alterar dominio, casos de uso ni ViewModels.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class FollowModule {

    @Binds
    @Singleton
    abstract fun bindFollowRepository(
        impl: SimulatedFollowRepository,
    ): FollowRepository
}
