package com.perezgomez.recetario.core.notificaciones.di

import com.perezgomez.recetario.core.notificaciones.data.AndroidNotificador
import com.perezgomez.recetario.core.notificaciones.data.ProgramadorNotificaciones
import com.perezgomez.recetario.core.notificaciones.data.SharedPrefsNotificacionesPrefs
import com.perezgomez.recetario.core.notificaciones.domain.NotificacionesPrefs
import com.perezgomez.recetario.core.notificaciones.domain.NotificadorSistema
import com.perezgomez.recetario.core.notificaciones.domain.ProgramadorNotificacionesPeriodicas
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class NotificacionesModule {

    @Binds
    @Singleton
    abstract fun bindNotificador(impl: AndroidNotificador): NotificadorSistema

    @Binds
    @Singleton
    abstract fun bindPrefs(impl: SharedPrefsNotificacionesPrefs): NotificacionesPrefs

    @Binds
    @Singleton
    abstract fun bindProgramador(impl: ProgramadorNotificaciones): ProgramadorNotificacionesPeriodicas
}
