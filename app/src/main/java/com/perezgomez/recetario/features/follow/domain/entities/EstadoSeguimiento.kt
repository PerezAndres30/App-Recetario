package com.perezgomez.recetario.features.follow.domain.entities

/**
 * Estado reactivo de seguimiento entre el usuario autenticado actual y un cocinero.
 */
data class EstadoSeguimiento(
    val cocineroId: String,
    val siguiendo: Boolean = false,
    val seguidores: Int? = null,
    val esSimulado: Boolean = false,
)

/** Resumen de un cocinero seguido devuelto por `GET /seguidos`. */
data class CocineroSeguido(
    val autorId: String,
    val autorNombre: String? = null,
    val siguiendoDesde: String = "",
)
