package com.perezgomez.recetario.features.contacto.domain.entities

/** Carga útil validada del formulario provisional de Contáctame. */
data class SolicitudContacto(
    val nombre: String,
    val correo: String,
    val asunto: String,
    val mensaje: String,
)
