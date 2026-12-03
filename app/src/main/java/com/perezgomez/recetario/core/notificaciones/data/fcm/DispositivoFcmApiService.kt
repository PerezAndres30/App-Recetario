package com.perezgomez.recetario.core.notificaciones.data.fcm

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.POST
import retrofit2.http.Query

/**
 * Endpoints oficiales de gestión de tokens FCM en `Api_Recetario/main`:
 * - `POST /devices` (requiere `Authorization: Bearer <jwt>`, cualquier rol autenticado)
 * - `DELETE /devices` (requiere `Authorization: Bearer <jwt>`, acepta `?token=...` o sin query para borrar todos)
 */
interface DispositivoFcmApiService {

    @POST("devices")
    suspend fun registrarDispositivo(
        @Body body: RegistrarDispositivoRequestDto,
    ): FcmOkResponseDto

    @DELETE("devices")
    suspend fun desasociarDispositivo(
        @Query("token") token: String? = null,
    ): FcmDesasociarResponseDto
}
