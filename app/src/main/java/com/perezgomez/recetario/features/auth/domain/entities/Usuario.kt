package com.perezgomez.recetario.features.auth.domain.entities

/**
 * Roles autenticados del sistema. El visitante anónimo no es un rol autenticado.
 * - [COCINERO]: puede crear, editar y eliminar sus propias recetas además de interactuar.
 * - [EXPLORADOR]: usuario autenticado enfocado en consulta, likes, favoritos y contacto.
 */
enum class RolUsuario {
    COCINERO,
    EXPLORADOR,
    ;

    val puedeGestionarRecetas: Boolean
        get() = this == COCINERO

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
