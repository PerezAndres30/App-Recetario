package com.perezgomez.recetario.core.notificaciones.domain.fcm

import javax.inject.Inject

/**
 * Gestiona la renovación de token emitida por `FirebaseMessagingService.onNewToken`.
 * Siempre guarda el nuevo token localmente y, si hay sesión autenticada, sincroniza el reemplazo con el servidor.
 */
class ActualizarTokenFcmUseCase @Inject constructor(
    private val dispositivoFcmRepository: DispositivoFcmRepository,
) {
    suspend operator fun invoke(nuevoToken: String): Result<Unit> {
        val limpio = nuevoToken.trim()
        if (limpio.length < 10) {
            return Result.failure(IllegalArgumentException("Token FCM inválido."))
        }
        return dispositivoFcmRepository.actualizarTokenRenovado(limpio)
    }
}
