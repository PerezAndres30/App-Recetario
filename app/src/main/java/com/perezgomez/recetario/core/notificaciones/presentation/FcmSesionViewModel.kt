package com.perezgomez.recetario.core.notificaciones.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.perezgomez.recetario.core.domain.error.UnauthorizedException
import com.perezgomez.recetario.core.domain.usecase.ObservarConectividadUseCase
import com.perezgomez.recetario.core.hardware.tts.domain.usecase.ControlarLecturaRecetaUseCase
import com.perezgomez.recetario.core.navigation.Rutas
import com.perezgomez.recetario.core.notificaciones.domain.InicializarCanalesNotificacionUseCase
import com.perezgomez.recetario.core.notificaciones.domain.fcm.DesasociarDispositivoFcmUseCase
import com.perezgomez.recetario.core.notificaciones.domain.fcm.DestinoNotificacion
import com.perezgomez.recetario.core.notificaciones.domain.fcm.EstadoRegistroFcm
import com.perezgomez.recetario.core.notificaciones.domain.fcm.GestionarDestinoNotificacionUseCase
import com.perezgomez.recetario.core.notificaciones.domain.fcm.NotificacionPushParser
import com.perezgomez.recetario.core.notificaciones.domain.fcm.ObservarEstadoFcmUseCase
import com.perezgomez.recetario.core.notificaciones.domain.fcm.ProcesarInvalidacionFcmPendienteUseCase
import com.perezgomez.recetario.core.notificaciones.domain.fcm.RegistrarDispositivoFcmUseCase
import com.perezgomez.recetario.core.notificaciones.domain.fcm.TipoNotificacionPush
import com.perezgomez.recetario.features.auth.domain.usecases.CerrarSesionUseCase
import com.perezgomez.recetario.features.auth.domain.usecases.ObtenerSesionActualUseCase
import com.perezgomez.recetario.features.auth.domain.usecases.SesionActual
import com.perezgomez.recetario.features.auth.domain.usecases.SincronizarPerfilUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * ViewModel de alcance de Activity que consume exclusivamente casos de uso para coordinar:
 * - Estado de sesión y resolución de navegación inicial/por rol (sin exponer `AuthRepository` a UI).
 * - Ejecución de invalidaciones FCM pendientes (tras cierre de sesión sin red o 401), incluso sin sesión activa.
 * - Sincronización inicial de perfil y registro de token FCM (`POST /devices`).
 * - Reintento automático de revocación pendiente o registro FCM al recuperar conectividad.
 * - Recepción y consumo de destinos deep-link al pulsar notificaciones push.
 * - Liberación limpia de recursos TTS al cerrar definitivamente la Activity.
 */
@HiltViewModel
class FcmSesionViewModel @Inject constructor(
    private val registrarDispositivoFcmUseCase: RegistrarDispositivoFcmUseCase,
    private val desasociarDispositivoFcmUseCase: DesasociarDispositivoFcmUseCase,
    private val procesarInvalidacionFcmPendienteUseCase: ProcesarInvalidacionFcmPendienteUseCase,
    private val sincronizarPerfilUseCase: SincronizarPerfilUseCase,
    private val obtenerSesionActualUseCase: ObtenerSesionActualUseCase,
    private val cerrarSesionUseCase: CerrarSesionUseCase,
    private val inicializarCanalesNotificacionUseCase: InicializarCanalesNotificacionUseCase,
    private val gestionarDestinoNotificacionUseCase: GestionarDestinoNotificacionUseCase,
    private val observarConectividadUseCase: ObservarConectividadUseCase,
    private val controlarLecturaRecetaUseCase: ControlarLecturaRecetaUseCase,
    observarEstadoFcmUseCase: ObservarEstadoFcmUseCase,
) : ViewModel() {

    val destinoPendiente: StateFlow<DestinoNotificacion?> = gestionarDestinoNotificacionUseCase.destinoPendiente
    val estadoRegistroFcm: StateFlow<EstadoRegistroFcm> = observarEstadoFcmUseCase()

    init {
        viewModelScope.launch {
            observarConectividadUseCase.reconexion.collect {
                // Primero revocamos cualquier token pendiente de una sesión cerrada offline (incluso como visitante).
                procesarInvalidacionFcmPendienteUseCase()
                if (obtenerSesionActualUseCase().autenticado) {
                    registrarDispositivoFcmUseCase()
                }
            }
        }
    }

    /** Devuelve la instantánea actual de sesión mediante el caso de uso de dominio. */
    fun obtenerSesionActual(): SesionActual = obtenerSesionActualUseCase()

    /** Resuelve la ruta inicial directa según sesión y rol sin redirecciones innecesarias. */
    fun resolverDestinoInicial(): String {
        val sesion = obtenerSesionActualUseCase()
        return when {
            !sesion.autenticado -> Rutas.BIENVENIDA
            sesion.puedeGestionarRecetas -> Rutas.HOME
            else -> Rutas.EXPLORAR
        }
    }

    /** Resuelve la ruta posterior al login o registro según el rol devuelto por el servidor. */
    fun resolverDestinoTrasAutenticacion(): String {
        val sesion = obtenerSesionActualUseCase()
        return if (sesion.puedeGestionarRecetas) Rutas.HOME else Rutas.EXPLORAR
    }

    /** Libera el sintetizador TTS cuando la Activity finaliza definitivamente. */
    fun liberarRecursosTts() {
        controlarLecturaRecetaUseCase.liberar()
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
        inicializarCanalesNotificacionUseCase()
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
        return gestionarDestinoNotificacionUseCase.publicarDesdeExtras(recetaId = recetaId, tipo = tipo)
    }

    /** Marca como consumido un destino de notificación ya navegado. */
    fun consumirDestino(destino: DestinoNotificacion) {
        gestionarDestinoNotificacionUseCase.consumir(destino)
    }
}
