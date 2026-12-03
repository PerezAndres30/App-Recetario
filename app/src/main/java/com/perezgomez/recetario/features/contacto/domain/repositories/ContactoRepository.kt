package com.perezgomez.recetario.features.contacto.domain.repositories

import com.perezgomez.recetario.features.contacto.domain.entities.CanalesContacto
import com.perezgomez.recetario.features.contacto.domain.entities.SolicitudContacto

/**
 * Contrato de dominio para el envío del formulario de contacto y la obtención
 * de los canales oficiales configurados por la aplicación o el servidor.
 */
interface ContactoRepository {

    /** Devuelve los canales oficiales de contacto directo configurados (nulos si aún no existen). */
    fun obtenerCanalesContacto(): CanalesContacto

    /** Envía el mensaje de contacto validado al backend oficial cuando el contrato esté disponible. */
    suspend fun enviarMensaje(solicitud: SolicitudContacto): Result<Unit>
}
