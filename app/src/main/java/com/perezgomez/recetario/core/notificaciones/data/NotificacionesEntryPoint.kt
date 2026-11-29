package com.perezgomez.recetario.core.notificaciones.data

import com.perezgomez.recetario.core.notificaciones.domain.RecomendarRecetaUseCase
import com.perezgomez.recetario.core.notificaciones.domain.RevisarLikesNuevosUseCase
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Permite que los Workers (que crea WorkManager, no Hilt) obtengan los casos de uso. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface NotificacionesEntryPoint {
    fun revisarLikes(): RevisarLikesNuevosUseCase
    fun recomendarReceta(): RecomendarRecetaUseCase
}
