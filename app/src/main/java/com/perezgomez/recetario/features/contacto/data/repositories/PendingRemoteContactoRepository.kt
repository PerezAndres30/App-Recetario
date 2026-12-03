package com.perezgomez.recetario.features.contacto.data.repositories

import com.perezgomez.recetario.core.domain.error.AppException
import com.perezgomez.recetario.features.contacto.domain.entities.CanalesContacto
import com.perezgomez.recetario.features.contacto.domain.entities.SolicitudContacto
import com.perezgomez.recetario.features.contacto.domain.repositories.ContactoRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implementación provisional de [ContactoRepository] mientras se recibe el contrato
 * oficial del backend y los datos oficiales de soporte (correo, teléfono y WhatsApp).
 *
 * Restricciones de honestidad y producción:
 * - No inventa direcciones de correo, teléfonos ni cuentas de WhatsApp.
 * - No inventa endpoints HTTP ni altera contratos actuales del backend.
 * - No simula envíos exitosos en producción: informa de forma transparente que la
 *   conexión remota está pendiente de integración con el servidor oficial.
 */
@Singleton
class PendingRemoteContactoRepository @Inject constructor() : ContactoRepository {

    override fun obtenerCanalesContacto(): CanalesContacto = CanalesContacto(
        correoSoporte = null,
        telefonoSoporte = null,
        whatsappSoporte = null,
    )

    override suspend fun enviarMensaje(solicitud: SolicitudContacto): Result<Unit> =
        Result.failure(
            AppException(
                "Tus datos fueron validados, pero el envío al servidor aún está pendiente del contrato oficial de la API.",
            ),
        )
}
