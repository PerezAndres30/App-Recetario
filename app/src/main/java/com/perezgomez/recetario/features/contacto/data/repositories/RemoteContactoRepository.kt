package com.perezgomez.recetario.features.contacto.data.repositories

import com.perezgomez.recetario.core.network.ApiCaller
import com.perezgomez.recetario.features.contacto.data.datasources.remote.ContactoApiService
import com.perezgomez.recetario.features.contacto.data.datasources.remote.toDto
import com.perezgomez.recetario.features.contacto.domain.entities.CanalesContacto
import com.perezgomez.recetario.features.contacto.domain.entities.SolicitudContacto
import com.perezgomez.recetario.features.contacto.domain.repositories.ContactoRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implementación remota de [ContactoRepository] conectada a `POST /contact`.
 */
@Singleton
class RemoteContactoRepository @Inject constructor(
    private val api: ContactoApiService,
    private val apiCaller: ApiCaller,
) : ContactoRepository {

    override fun obtenerCanalesContacto(): CanalesContacto = CANALES_OFICIALES

    override suspend fun enviarMensaje(solicitud: SolicitudContacto): Result<Unit> {
        return apiCaller
            .call { api.enviarMensaje(solicitud.toDto()) }
            .map { Unit }
    }

    /** Datos oficiales de atención de Recetario (México, lada 52). */
    companion object {
        const val CORREO_SOPORTE = "alexperez071130@gmail.com"
        const val TELEFONO_SOPORTE = "+529625996018"
        const val WHATSAPP_SOPORTE = "+529681176457"

        val CANALES_OFICIALES = CanalesContacto(
            correoSoporte = CORREO_SOPORTE,
            telefonoSoporte = TELEFONO_SOPORTE,
            whatsappSoporte = WHATSAPP_SOPORTE,
        )
    }
}
