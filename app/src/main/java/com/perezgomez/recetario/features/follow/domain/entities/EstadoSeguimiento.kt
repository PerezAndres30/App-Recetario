package com.perezgomez.recetario.features.follow.domain.entities

/**
 * Estado reactivo de seguimiento entre el usuario autenticado actual y un cocinero.
 *
 * [esSimulado] indica explícitamente cuando el estado proviene de la implementación local
 * simulada (para evitar presentarlo como una operación confirmada por el servidor).
 */
data class EstadoSeguimiento(
    val cocineroId: String,
    val siguiendo: Boolean = false,
    val esSimulado: Boolean = false,
)
