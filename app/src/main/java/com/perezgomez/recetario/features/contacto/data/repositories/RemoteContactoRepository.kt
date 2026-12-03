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

    override fun obtenerCanalesContacto(): CanalesContacto = CanalesContacto(
        correoSoporte = null,
        telefonoSoporte = null,
        whatsappSoporte = null,
    )

    override suspend fun enviarMensaje(solicitud: SolicitudContacto): Result<Unit> {
        return apiCaller
            .call { api.enviarMensaje(solicitud.toDto()) }
            .map { Unit }
    }
}
