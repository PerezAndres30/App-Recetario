package com.perezgomez.recetario.core.notificaciones.domain.fcm

import com.perezgomez.recetario.core.notificaciones.domain.NotificadorSistema
import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import javax.inject.Inject

/**
 * Desasocia el dispositivo mediante `DELETE /devices` antes de limpiar el token JWT local al cerrar sesión,
 * cancela las notificaciones activas en la barra del sistema y garantiza respaldo de revocación FCM
 * (`deleteToken()` o marca local no sensible `invalidacionPendiente`) ante fallos de red o `401`.
 */
class DesasociarDispositivoFcmUseCase @Inject constructor(
    private val dispositivoFcmRepository: DispositivoFcmRepository,
    private val authRepository: AuthRepository,
    private val notificadorSistema: NotificadorSistema,
) {
    suspend operator fun invoke(): Result<Unit> {
        notificadorSistema.cancelarTodas()
        if (!authRepository.haySesion()) {
            return dispositivoFcmRepository.invalidarPorSesionExpirada()
        }
        return dispositivoFcmRepository.desasociarDispositivoActual()
    }

    /** Limpia notificaciones activas y revoca el token FCM tras un `401` sin conservar el JWT expirado. */
    suspend fun porSesionExpirada(): Result<Unit> {
        notificadorSistema.cancelarTodas()
        return dispositivoFcmRepository.invalidarPorSesionExpirada()
    }

    /** Respaldo síncrono en caso de timeout durante el cierre de sesión para garantizar revocación posterior. */
    fun marcarInvalidacionPendiente() {
        notificadorSistema.cancelarTodas()
        dispositivoFcmRepository.marcarInvalidacionPendiente()
    }

    fun limpiarEstadoLocal() {
        notificadorSistema.cancelarTodas()
        dispositivoFcmRepository.limpiarEstadoLocal()
    }
}
