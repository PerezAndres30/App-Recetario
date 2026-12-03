package com.perezgomez.recetario.features.contacto.domain.entities

/**
 * Datos oficiales de los canales de contacto directo.
 * Permanecen en `null` mientras no se definan los datos reales oficiales,
 * evitando mostrar o abrir información inventada en producción.
 */
data class CanalesContacto(
    val correoSoporte: String? = null,
    val telefonoSoporte: String? = null,
    val whatsappSoporte: String? = null,
)
