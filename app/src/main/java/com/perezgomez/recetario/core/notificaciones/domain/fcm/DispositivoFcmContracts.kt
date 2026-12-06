package com.perezgomez.recetario.core.notificaciones.domain.fcm

import kotlinx.coroutines.flow.StateFlow

/** Estado observable del registro de dispositivo FCM contra el backend. */
enum class EstadoRegistroFcm {
    INACTIVO,
    SINCRONIZANDO,
    REGISTRADO,
    ERROR,
    RESTRINGIDO_VISITANTE,
}

/** Abstracción de dominio para obtener o invalidar el token FCM sin acoplar Firebase al dominio. */
interface FcmTokenProvider {
    suspend fun obtenerTokenActual(): Result<String>

    /** Revoca el token vigente en los servidores de FCM (`FirebaseMessaging.deleteToken()`). */
    suspend fun eliminarTokenLocal(): Result<Unit>
}

/** Memoria local del último token FCM conocido, cuenta confirmada y marca no sensible de invalidación pendiente. */
interface FcmTokenStorage {
    fun tokenRegistrado(): String?
    fun usuarioAsociado(): String?
    fun ultimoTokenConocido(): String?
    fun invalidacionPendiente(): Boolean
    fun guardarUltimoTokenConocido(token: String)
    fun limpiarUltimoTokenConocido()
    fun marcarRegistrado(userId: String, token: String)
    fun marcarInvalidacionPendiente(pendiente: Boolean)
    fun limpiarRegistro()
}

/** Repositorio de dominio para sincronizar el token FCM con `POST /devices` y `DELETE /devices`. */
interface DispositivoFcmRepository {
    val estadoSincronizacion: StateFlow<EstadoRegistroFcm>

    /** Registra el token FCM vigente para la cuenta autenticada (evita duplicados para el mismo usuario y token). */
    suspend fun registrarDispositivoActual(forzar: Boolean = false): Result<Unit>

    /** Gestiona la rotación de token emitida por `onNewToken` sin duplicar registros en el servidor. */
    suspend fun actualizarTokenRenovado(nuevoToken: String): Result<Unit>

    /**
     * Desasocia el dispositivo mediante `DELETE /devices` mientras aún existe JWT activo.
     * Si `DELETE /devices` falla o no es posible conocer el token, invalida el token en FCM
     * (`deleteToken()`) o marca `invalidacionPendiente` (sin conservar JWT) para ejecutarla al reconectar.
     */
    suspend fun desasociarDispositivoActual(): Result<Unit>

    /**
     * Ejecuta cualquier invalidación de token FCM pendiente (p. ej. tras cierre de sesión sin red o 401),
     * incluso cuando no hay sesión autenticada activa.
     */
    suspend fun procesarInvalidacionPendiente(): Result<Unit>

    /**
     * Maneja expiración de sesión (`401`): nunca conserva el JWT expirado ni llama a `DELETE /devices`;
     * limpia el registro local e invalida el token FCM localmente (o marca invalidación pendiente si está offline).
     */
    suspend fun invalidarPorSesionExpirada(): Result<Unit>

    /** Marca de forma síncrona una invalidación pendiente (p. ej. ante timeout en cierre de sesión). */
    fun marcarInvalidacionPendiente()

    /** Limpia únicamente la asociación local y avanza la generación de sesión para abortar escrituras en vuelo. */
    fun limpiarEstadoLocal()
}
