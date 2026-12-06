package com.perezgomez.recetario.features.contacto.data.datasources.remote

import kotlinx.serialization.Serializable

@Serializable
data class ContactoRequestDto(
    val nombre: String,
    val correo: String,
    val asunto: String,
    val mensaje: String,
)

@Serializable
data class ContactoResponseDto(
    val ok: Boolean = true,
    val id: String? = null,
    val mensaje: String? = null,
)
