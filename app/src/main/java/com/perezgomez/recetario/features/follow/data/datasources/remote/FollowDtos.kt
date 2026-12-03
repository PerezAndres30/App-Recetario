package com.perezgomez.recetario.features.follow.data.datasources.remote

import kotlinx.serialization.Serializable

@Serializable
data class EstadoSeguimientoDto(
    val autorId: String,
    val siguiendo: Boolean,
    val seguidores: Int? = null,
)

@Serializable
data class CocineroSeguidoDto(
    val autorId: String,
    val autorNombre: String? = null,
    val siguiendoDesde: String = "",
)

@Serializable
data class SeguidosResponseDto(
    val seguidos: List<CocineroSeguidoDto> = emptyList(),
)
