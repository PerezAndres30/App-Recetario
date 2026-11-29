package com.perezgomez.recetario.core.notificaciones.domain

import com.perezgomez.recetario.features.recetas.domain.entities.Receta

/** Likes que una receta propia recibió desde la última revisión. */
data class LikeNuevo(
    val recetaId: String,
    val titulo: String,
    val nuevos: Int,
    val total: Int,
)

/** Muestra avisos en la barra de notificaciones del teléfono (fuera de la app). */
interface NotificadorSistema {
    fun avisarLikes(nuevos: List<LikeNuevo>)
    fun avisarRecomendacion(receta: Receta)
}
