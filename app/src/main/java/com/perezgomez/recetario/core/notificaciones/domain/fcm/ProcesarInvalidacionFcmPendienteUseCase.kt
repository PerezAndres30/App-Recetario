package com.perezgomez.recetario.core.notificaciones.domain.fcm

import javax.inject.Inject

/**
 * Ejecuta cualquier invalidación de token FCM pendiente (`FirebaseMessaging.deleteToken()`)
 * tras un cierre de sesión sin conexión o una expiración de JWT (`401`), sin requerir sesión activa.
 */
class ProcesarInvalidacionFcmPendienteUseCase @Inject constructor(
    private val dispositivoFcmRepository: DispositivoFcmRepository,
) {
    suspend operator fun invoke(): Result<Unit> =
        dispositivoFcmRepository.procesarInvalidacionPendiente()
}
