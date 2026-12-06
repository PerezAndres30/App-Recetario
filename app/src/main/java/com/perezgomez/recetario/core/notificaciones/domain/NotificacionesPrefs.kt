package com.perezgomez.recetario.core.notificaciones.domain

/** Memoria local de lo que ya se avisó, separada por usuario para no mezclar cuentas del mismo teléfono. */
interface NotificacionesPrefs {
    /** Likes por receta en la última revisión; null si es la primera vez (solo se toma como línea base). */
    fun likesConocidos(userId: String): Map<String, Int>?
    fun guardarLikesConocidos(userId: String, likes: Map<String, Int>)

    fun recomendadas(userId: String): Set<String>
    fun guardarRecomendadas(userId: String, ids: Set<String>)

    fun yaNotificadoPushReciente(clave: String, ventanaMs: Long, ahoraMs: Long): Boolean
    fun registrarPushReciente(clave: String, ahoraMs: Long)
}
