package com.perezgomez.recetario.core.notificaciones.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.perezgomez.recetario.core.domain.error.UnauthorizedException
import com.perezgomez.recetario.core.network.ObservadorConectividad
import com.perezgomez.recetario.core.notificaciones.domain.NotificadorSistema
import com.perezgomez.recetario.core.notificaciones.domain.fcm.DesasociarDispositivoFcmUseCase
import com.perezgomez.recetario.core.notificaciones.domain.fcm.DestinoNotificacion
import com.perezgomez.recetario.core.notificaciones.domain.fcm.DispositivoFcmRepository
import com.perezgomez.recetario.core.notificaciones.domain.fcm.EstadoRegistroFcm
import com.perezgomez.recetario.core.notificaciones.domain.fcm.NotificacionNavBus
import com.perezgomez.recetario.core.notificaciones.domain.fcm.RegistrarDispositivoFcmUseCase
import com.perezgomez.recetario.features.auth.domain.usecases.CerrarSesionUseCase
import com.perezgomez.recetario.features.auth.domain.usecases.ObtenerSesionActualUseCase
import com.perezgomez.recetario.features.auth.domain.usecases.SincronizarPerfilUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * ViewModel de alcance de Activity para coordinar:
 * - Sincronización inicial de perfil y registro de token FCM (`POST /devices`).
 * - Reintento automático de registro FCM al recuperar conectividad.
 * - Recepción y consumo de destinos deep-link al pulsar notificaciones push.
 */
@HiltViewModel
class FcmSesionViewModel @Inject constructor(
    private val registrarDispositivoFcmUseCase: RegistrarDispositivoFcmUseCase,
    private val desasociarDispositivoFcmUseCase: DesasociarDispositivoFcmUseCase,
    private val sincronizarPerfilUseCase: SincronizarPerfilUseCase,
    private val obtenerSesionActualUseCase: ObtenerSesionActualUseCase,
    private val cerrarSesionUseCase: CerrarSesionUseCase,
    private val notificadorSistema: NotificadorSistema,
    private val notificacionNavBus: NotificacionNavBus,
    private val observadorConectividad: ObservadorConectividad,
    dispositivoFcmRepository: DispositivoFcmRepository,
) : ViewModel() {

    val destinoPendiente: StateFlow<DestinoNotificacion?> = notificacionNavBus.destinoPendiente
    val estadoRegistroFcm: StateFlow<EstadoRegistroFcm> = dispositivoFcmRepository.estadoSincronizacion

    init {
        viewModelScope.launch {
            observadorConectividad.reconexion.collect {
                if (obtenerSesionActualUseCase().autenticado) {
                    registrarDispositivoFcmUseCase()
                }
            }
        }
    }

    /** Sincroniza el perfil y el token FCM al abrir la app con sesión activa. */
    fun sincronizarSesionInicial(onSesionExpirada: () -> Unit) {
        viewModelScope.launch {
            if (!obtenerSesionActualUseCase().autenticado) return@launch
            sincronizarPerfilUseCase()
                .onSuccess {
                    registrarDispositivoFcmUseCase()
                }
                .onFailure { error ->
                    if (error is UnauthorizedException) {
                        desasociarDispositivoFcmUseCase.limpiarEstadoLocal()
                        cerrarSesionUseCase()
                        onSesionExpirada()
                    } else {
                        // Error transitorio en /users/me: igualmente intentamos registrar el dispositivo si hay JWT.
                        registrarDispositivoFcmUseCase()
                    }
                }
        }
    }

    /** Llamado tras completar login o registro exitoso; vive en el alcance de MainActivity para no cancelarse al navegar. */
    fun onSesionAutenticada() {
        viewModelScope.launch {
            registrarDispositivoFcmUseCase(forzar = false)
        }
    }

    /** Llamado cuando el usuario concede `POST_NOTIFICATIONS` en Android 13+. */
    fun onPermisoNotificacionesConcedido() {
        notificadorSistema.inicializarCanales()
        if (obtenerSesionActualUseCase().autenticado) {
            viewModelScope.launch {
                registrarDispositivoFcmUseCase(forzar = false)
            }
        }
    }

    /** Publica un destino de navegación a partir de los extras de una notificación push. */
    fun procesarExtrasNotificacion(recetaId: String?, tipo: String?): Boolean =
        notificacionNavBus.publicarDesdeExtras(recetaId = recetaId, tipo = tipo)

    /** Marca como consumido un destino de notificación ya navegado. */
    fun consumirDestino(destino: DestinoNotificacion) {
        notificacionNavBus.consumir(destino)
    }
}
