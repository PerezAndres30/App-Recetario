package com.perezgomez.recetario.features.auth.domain.entities

/**
 * Roles autenticados del sistema. El visitante sin registro no es un rol autenticado:
 * puede explorar recetas, ver detalles, dar likes, usar TTS/temporizador/voz y Contáctame,
 * pero no puede seguir cocineros ni recibir notificaciones de seguimiento.
 * - [COCINERO]: gestión completa de sus recetas + favoritos, seguimiento y notificaciones FCM.
 * - [EXPLORADOR]: consulta, likes, favoritos, seguimiento de cocineros, notificaciones FCM y contacto.
 */
enum class RolUsuario {
    COCINERO,
    EXPLORADOR,
    ;

    val puedeGestionarRecetas: Boolean
        get() = this == COCINERO

    val puedeSeguirCocineros: Boolean
        get() = this == COCINERO || this == EXPLORADOR

    val puedeRecibirNotificacionesSeguimiento: Boolean
        get() = this == COCINERO || this == EXPLORADOR

    companion object {
        fun fromRaw(raw: String?): RolUsuario {
            return when (raw?.trim()?.uppercase()) {
                "EXPLORADOR", "LECTOR", "USER", "USUARIO", "VISITANTE" -> EXPLORADOR
                else -> COCINERO
            }
        }
    }
}

data class Usuario(
    val id: String,
    val nombre: String,
    val correo: String,
    val rol: RolUsuario = RolUsuario.COCINERO,
)
