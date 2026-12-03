package com.perezgomez.recetario.core.notificaciones.domain.fcm

import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import javax.inject.Inject

/**
 * Desasocia el dispositivo mediante `DELETE /devices` antes de limpiar el token JWT local al cerrar sesión.
 * Si la sesión ya expiró (401), permite limpiar únicamente el estado local para no bloquear nuevas cuentas.
 */
class DesasociarDispositivoFcmUseCase @Inject constructor(
    private val dispositivoFcmRepository: DispositivoFcmRepository,
    private val authRepository: AuthRepository,
) {
    suspend operator fun invoke(): Result<Unit> {
        if (!authRepository.haySesion()) {
            dispositivoFcmRepository.limpiarEstadoLocal()
            return Result.success(Unit)
        }
        return dispositivoFcmRepository.desasociarDispositivoActual()
    }

    fun limpiarEstadoLocal() {
        dispositivoFcmRepository.limpiarEstadoLocal()
    }
}
