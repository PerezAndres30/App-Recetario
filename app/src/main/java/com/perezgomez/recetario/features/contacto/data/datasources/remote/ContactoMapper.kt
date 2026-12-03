package com.perezgomez.recetario.features.contacto.data.datasources.remote

import com.perezgomez.recetario.features.contacto.domain.entities.SolicitudContacto

fun SolicitudContacto.toDto() = ContactoRequestDto(
    nombre = nombre.trim(),
    correo = correo.trim(),
    asunto = asunto.trim(),
    mensaje = mensaje.trim(),
)
