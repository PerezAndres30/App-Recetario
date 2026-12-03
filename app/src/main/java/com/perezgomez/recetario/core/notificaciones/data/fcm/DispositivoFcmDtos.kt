package com.perezgomez.recetario.core.notificaciones.data.fcm

import kotlinx.serialization.Serializable

/**
 * Contrato oficial `POST /devices` (`Api_Recetario/main` -> `src/lib/schema.ts#fcmTokenInput`).
 */
@Serializable
data class RegistrarDispositivoRequestDto(
    val token: String,
    val plataforma: String = "ANDROID",
)

/** Respuesta de `POST /devices` (`src/handlers/fcmRegistrar.ts`). */
@Serializable
data class FcmOkResponseDto(
    val ok: Boolean = true,
)

/** Respuesta de `DELETE /devices` (`src/handlers/fcmDesasociar.ts`). */
@Serializable
data class FcmDesasociarResponseDto(
    val ok: Boolean = true,
    val eliminados: Int = 0,
)
