package com.perezgomez.recetario.features.follow.di

import com.perezgomez.recetario.features.follow.data.repositories.RemoteFollowRepository
import com.perezgomez.recetario.features.follow.domain.repositories.FollowRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Módulo Hilt para la funcionalidad de seguimiento de cocineros (Follow),
 * conectado a la implementación remota real [RemoteFollowRepository].
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class FollowModule {

    @Binds
    @Singleton
    abstract fun bindFollowRepository(
        impl: RemoteFollowRepository,
    ): FollowRepository
}
