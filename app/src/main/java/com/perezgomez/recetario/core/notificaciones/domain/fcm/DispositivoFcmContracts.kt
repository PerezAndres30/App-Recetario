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

/** Abstracción de dominio para obtener el token FCM del dispositivo sin acoplar Firebase al dominio. */
interface FcmTokenProvider {
    suspend fun obtenerTokenActual(): Result<String>
}

/** Memoria local del último token FCM conocido y de la cuenta con la que fue confirmado en el servidor. */
interface FcmTokenStorage {
    fun tokenRegistrado(): String?
    fun usuarioAsociado(): String?
    fun ultimoTokenConocido(): String?
    fun guardarUltimoTokenConocido(token: String)
    fun marcarRegistrado(userId: String, token: String)
    fun limpiarRegistro()
}

/** Repositorio de dominio para sincronizar el token FCM con `POST /devices` y `DELETE /devices`. */
interface DispositivoFcmRepository {
    val estadoSincronizacion: StateFlow<EstadoRegistroFcm>

    /** Registra el token FCM vigente para la cuenta autenticada (evita duplicados para el mismo usuario y token). */
    suspend fun registrarDispositivoActual(forzar: Boolean = false): Result<Unit>

    /** Gestiona la rotación de token emitida por `onNewToken` sin duplicar registros en el servidor. */
    suspend fun actualizarTokenRenovado(nuevoToken: String): Result<Unit>

    /** Desasocia el dispositivo actual mediante `DELETE /devices` mientras aún existe JWT activo. */
    suspend fun desasociarDispositivoActual(): Result<Unit>

    /** Limpia únicamente la asociación local (p. ej. ante sesión expirada 401). */
    fun limpiarEstadoLocal()
}
