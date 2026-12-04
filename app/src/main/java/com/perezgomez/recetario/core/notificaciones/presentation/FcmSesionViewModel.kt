package com.perezgomez.recetario.core.notificaciones.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.perezgomez.recetario.core.domain.error.UnauthorizedException
import com.perezgomez.recetario.core.network.ObservadorConectividad
import com.perezgomez.recetario.core.notificaciones.domain.NotificadorSistema
import com.perezgomez.recetario.core.notificaciones.domain.fcm.DesasociarDispositivoFcmUseCase
import com.perezgomez.recetario.core.notificaciones.domain.fcm.DestinoNotificacion
import com.perezgomez.recetario.core.notificaciones.domain.fcm.EstadoRegistroFcm
import com.perezgomez.recetario.core.notificaciones.domain.fcm.NotificacionNavBus
import com.perezgomez.recetario.core.notificaciones.domain.fcm.NotificacionPushParser
import com.perezgomez.recetario.core.notificaciones.domain.fcm.ObservarEstadoFcmUseCase
import com.perezgomez.recetario.core.notificaciones.domain.fcm.ProcesarInvalidacionFcmPendienteUseCase
import com.perezgomez.recetario.core.notificaciones.domain.fcm.RegistrarDispositivoFcmUseCase
import com.perezgomez.recetario.core.notificaciones.domain.fcm.TipoNotificacionPush
import com.perezgomez.recetario.features.auth.domain.usecases.CerrarSesionUseCase
import com.perezgomez.recetario.features.auth.domain.usecases.ObtenerSesionActualUseCase
import com.perezgomez.recetario.features.auth.domain.usecases.SincronizarPerfilUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * ViewModel de alcance de Activity para coordinar:
 * - Ejecución de invalidaciones FCM pendientes (tras cierre de sesión sin red o 401), incluso sin sesión activa.
 * - Sincronización inicial de perfil y registro de token FCM (`POST /devices`).
 * - Reintento automático de revocación pendiente o registro FCM al recuperar conectividad.
 * - Recepción y consumo de destinos deep-link al pulsar notificaciones push.
 */
@HiltViewModel
class FcmSesionViewModel @Inject constructor(
    private val registrarDispositivoFcmUseCase: RegistrarDispositivoFcmUseCase,
    private val desasociarDispositivoFcmUseCase: DesasociarDispositivoFcmUseCase,
    private val procesarInvalidacionFcmPendienteUseCase: ProcesarInvalidacionFcmPendienteUseCase,
    private val sincronizarPerfilUseCase: SincronizarPerfilUseCase,
    private val obtenerSesionActualUseCase: ObtenerSesionActualUseCase,
    private val cerrarSesionUseCase: CerrarSesionUseCase,
    private val notificadorSistema: NotificadorSistema,
    private val notificacionNavBus: NotificacionNavBus,
    private val observadorConectividad: ObservadorConectividad,
    observarEstadoFcmUseCase: ObservarEstadoFcmUseCase,
) : ViewModel() {

    val destinoPendiente: StateFlow<DestinoNotificacion?> = notificacionNavBus.destinoPendiente
    val estadoRegistroFcm: StateFlow<EstadoRegistroFcm> = observarEstadoFcmUseCase()

    init {
        viewModelScope.launch {
            observadorConectividad.reconexion.collect {
                // Primero revocamos cualquier token pendiente de una sesión cerrada offline (incluso como visitante).
                procesarInvalidacionFcmPendienteUseCase()
                if (obtenerSesionActualUseCase().autenticado) {
                    registrarDispositivoFcmUseCase()
                }
            }
        }
    }

    /** Sincroniza invalidaciones pendientes, perfil y token FCM al abrir la app. */
    fun sincronizarSesionInicial(onSesionExpirada: () -> Unit) {
        viewModelScope.launch {
            procesarInvalidacionFcmPendienteUseCase()
            if (!obtenerSesionActualUseCase().autenticado) return@launch
            sincronizarPerfilUseCase()
                .onSuccess {
                    registrarDispositivoFcmUseCase()
                }
                .onFailure { error ->
                    if (error is UnauthorizedException) {
                        desasociarDispositivoFcmUseCase.porSesionExpirada()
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

    /**
     * Publica un destino de navegación a partir de los extras de una notificación push.
     * Ignora notificaciones privadas de seguimiento o likes recibidas antes de cerrar sesión.
     */
    fun procesarExtrasNotificacion(recetaId: String?, tipo: String?): Boolean {
        val tipoPush = NotificacionPushParser.parsearTipo(tipo)
        if ((tipoPush == TipoNotificacionPush.NUEVA_RECETA || tipoPush == TipoNotificacionPush.LIKE) &&
            !obtenerSesionActualUseCase().autenticado
        ) {
            return false
        }
        return notificacionNavBus.publicarDesdeExtras(recetaId = recetaId, tipo = tipo)
    }

    /** Marca como consumido un destino de notificación ya navegado. */
    fun consumirDestino(destino: DestinoNotificacion) {
        notificacionNavBus.consumir(destino)
    }
}
