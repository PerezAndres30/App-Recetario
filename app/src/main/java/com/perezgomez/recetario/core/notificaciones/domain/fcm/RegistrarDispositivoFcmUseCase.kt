package com.perezgomez.recetario.core.notificaciones.domain.fcm

import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import javax.inject.Inject

/**
 * Registra el token FCM del dispositivo contra `POST /devices` tras iniciar sesión, al abrir la app
 * con sesión vigente o al recuperar conectividad.
 *
 * Según `Api_Recetario/main` (`src/handlers/fcmRegistrar.ts`), `POST /devices` exige JWT (`COCINERO` o
 * `EXPLORADOR`). Los visitantes anónimos no se registran en el backend.
 */
class RegistrarDispositivoFcmUseCase @Inject constructor(
    private val dispositivoFcmRepository: DispositivoFcmRepository,
    private val authRepository: AuthRepository,
) {
    suspend operator fun invoke(forzar: Boolean = false): Result<Unit> {
        val usuario = authRepository.usuarioActual()
        if (!authRepository.haySesion() || usuario?.rol?.puedeRecibirNotificacionesSeguimiento != true) {
            return Result.success(Unit)
        }
        return dispositivoFcmRepository.registrarDispositivoActual(forzar = forzar)
    }
}
