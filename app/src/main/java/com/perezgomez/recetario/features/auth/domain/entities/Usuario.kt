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
        /**
         * Mapea el rol recibido desde el servidor o almacenamiento local:
         * - `null` o vacío: conserva [COCINERO] por compatibilidad con sesiones previas al campo `rol`.
         * - `"COCINERO"`: [COCINERO].
         * - `"EXPLORADOR"` o cualquier valor desconocido/legacy de solo lectura: [EXPLORADOR]
         *   (principio de menor privilegio, evitando conceder permisos de gestión indebidos).
         */
        fun fromRaw(raw: String?): RolUsuario {
            val normalizado = raw?.trim()?.uppercase()
            return when {
                normalizado.isNullOrEmpty() -> COCINERO
                normalizado == "COCINERO" -> COCINERO
                else -> EXPLORADOR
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
