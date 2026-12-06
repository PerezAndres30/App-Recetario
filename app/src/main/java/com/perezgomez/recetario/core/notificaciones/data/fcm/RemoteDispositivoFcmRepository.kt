package com.perezgomez.recetario.core.notificaciones.data.fcm

import com.perezgomez.recetario.core.domain.error.AppException
import com.perezgomez.recetario.core.domain.error.ForbiddenException
import com.perezgomez.recetario.core.domain.error.UnauthorizedException
import com.perezgomez.recetario.core.network.ApiCaller
import com.perezgomez.recetario.core.notificaciones.domain.fcm.DispositivoFcmRepository
import com.perezgomez.recetario.core.notificaciones.domain.fcm.EstadoRegistroFcm
import com.perezgomez.recetario.core.notificaciones.domain.fcm.FcmTokenProvider
import com.perezgomez.recetario.core.notificaciones.domain.fcm.FcmTokenStorage
import com.perezgomez.recetario.features.auth.domain.repositories.SessionStorage
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Implementación remota de [DispositivoFcmRepository] contra `POST /devices` y `DELETE /devices`.
 *
 * Garantías de seguridad y consistencia:
 * - Solo registra dispositivos para sesiones autenticadas con JWT (`COCINERO` o `EXPLORADOR`);
 *   los visitantes anónimos nunca registran dispositivo.
 * - Serializa registro, renovación y desasociación con [Mutex] y un contador monotónico
 *   [generacionSesion] para impedir que una llamada en vuelo sobrescriba un cierre de sesión.
 * - Si `DELETE /devices` falla (sin red, 5xx, 404, 401/JWT expirado o timeout) o al cambiar de
 *   cuenta sin desasociación previa, invalida el token en FCM mediante `deleteToken()` y, si no
 *   hay red, persiste una marca local no sensible (`invalidacionPendiente`, nunca el JWT) para
 *   completar la revocación al reconectar, reiniciar la app o antes del próximo registro.
 * - Nunca envía `DELETE /devices` sin `?token=` para no borrar otros dispositivos de la misma cuenta.
 * - Nunca expone ni registra tokens FCM en logs ni mensajes de error.
 */
@Singleton
class RemoteDispositivoFcmRepository internal constructor(
    private val api: DispositivoFcmApiService,
    private val tokenProvider: FcmTokenProvider,
    private val storage: FcmTokenStorage,
    private val sessionStorage: SessionStorage,
    private val apiCaller: ApiCaller,
    private val maxReintentos: Int,
    private val esperaReintentoMs: Long,
) : DispositivoFcmRepository {

    @Inject
    constructor(
        api: DispositivoFcmApiService,
        tokenProvider: FcmTokenProvider,
        storage: FcmTokenStorage,
        sessionStorage: SessionStorage,
        apiCaller: ApiCaller,
    ) : this(
        api = api,
        tokenProvider = tokenProvider,
        storage = storage,
        sessionStorage = sessionStorage,
        apiCaller = apiCaller,
        maxReintentos = MAX_REINTENTOS_POR_DEFECTO,
        esperaReintentoMs = ESPERA_BASE_MS,
    )

    private val mutex = Mutex()
    private val generacionSesion = AtomicLong(0L)
    private val _estadoSincronizacion = MutableStateFlow(EstadoRegistroFcm.INACTIVO)
    override val estadoSincronizacion: StateFlow<EstadoRegistroFcm> = _estadoSincronizacion.asStateFlow()

    override suspend fun registrarDispositivoActual(forzar: Boolean): Result<Unit> = mutex.withLock {
        val generacionInicial = generacionSesion.get()

        if (storage.invalidacionPendiente()) {
            ejecutarInvalidacionPendienteLocked().onFailure { error ->
                _estadoSincronizacion.value = EstadoRegistroFcm.ERROR
                return@withLock Result.failure(error)
            }
        }

        val userId = usuarioAutenticadoId()
        if (userId == null) {
            _estadoSincronizacion.value = EstadoRegistroFcm.RESTRINGIDO_VISITANTE
            return@withLock Result.success(Unit)
        }

        // Si el dispositivo estaba asociado a otra cuenta y no se revocó previamente, rotamos el
        // token en FCM antes de registrar la nueva cuenta porque DispositivosTable usa PK(userId, fcmToken).
        val usuarioPrevio = storage.usuarioAsociado()
        if (usuarioPrevio != null && usuarioPrevio != userId) {
            storage.limpiarRegistro()
            invalidarTokenLocalConRespaldo().onFailure { error ->
                _estadoSincronizacion.value = EstadoRegistroFcm.ERROR
                return@withLock Result.failure(error)
            }
        }

        if (!sesionVigente(userId, generacionInicial)) {
            _estadoSincronizacion.value = EstadoRegistroFcm.INACTIVO
            return@withLock Result.failure(AppException("La sesión cambió durante la sincronización del dispositivo."))
        }

        val token = tokenProvider.obtenerTokenActual()
            .onSuccess { nuevo ->
                if (sesionVigente(userId, generacionInicial)) {
                    storage.guardarUltimoTokenConocido(nuevo)
                }
            }
            .getOrElse { error ->
                val respaldo = storage.ultimoTokenConocido().takeUnless { storage.invalidacionPendiente() }
                if (respaldo.isNullOrBlank()) {
                    _estadoSincronizacion.value = EstadoRegistroFcm.ERROR
                    return@withLock Result.failure(error)
                }
                respaldo
            }

        registrarConDeduplicacion(
            userId = userId,
            token = token,
            forzar = forzar,
            generacionInicial = generacionInicial,
        )
    }

    override suspend fun actualizarTokenRenovado(nuevoToken: String): Result<Unit> = mutex.withLock {
        val tokenLimpio = nuevoToken.trim()
        if (tokenLimpio.length < 10) {
            return@withLock Result.failure(AppException("Token FCM inválido."))
        }

        val generacionInicial = generacionSesion.get()
        if (storage.invalidacionPendiente()) {
            ejecutarInvalidacionPendienteLocked().onFailure { error ->
                _estadoSincronizacion.value = EstadoRegistroFcm.ERROR
                return@withLock Result.failure(error)
            }
            val userIdTrasRevocacion = usuarioAutenticadoId()
            if (userIdTrasRevocacion == null) {
                _estadoSincronizacion.value = EstadoRegistroFcm.RESTRINGIDO_VISITANTE
                return@withLock Result.success(Unit)
            }
            val tokenFresco = tokenProvider.obtenerTokenActual()
                .onSuccess { storage.guardarUltimoTokenConocido(it) }
                .getOrElse { error ->
                    _estadoSincronizacion.value = EstadoRegistroFcm.ERROR
                    return@withLock Result.failure(error)
                }
            return@withLock registrarConDeduplicacion(
                userId = userIdTrasRevocacion,
                token = tokenFresco,
                forzar = true,
                generacionInicial = generacionInicial,
            )
        }

        storage.guardarUltimoTokenConocido(tokenLimpio)

        val userId = usuarioAutenticadoId()
        if (userId == null) {
            _estadoSincronizacion.value = EstadoRegistroFcm.RESTRINGIDO_VISITANTE
            return@withLock Result.success(Unit)
        }

        val usuarioPrevio = storage.usuarioAsociado()
        if (usuarioPrevio != null && usuarioPrevio != userId) {
            storage.limpiarRegistro()
        }

        val tokenAnterior = storage.tokenRegistrado()
            ?.takeIf { storage.usuarioAsociado() == userId && it != tokenLimpio }

        val resultado = registrarConDeduplicacion(
            userId = userId,
            token = tokenLimpio,
            forzar = true,
            generacionInicial = generacionInicial,
        )
        if (resultado.isSuccess && tokenAnterior != null && sesionVigente(userId, generacionInicial)) {
            // Limpieza best-effort del token reemplazado para no acumular registros obsoletos en DynamoDB.
            runCatching { apiCaller.call { api.desasociarDispositivo(token = tokenAnterior) } }
        }
        resultado
    }

    override suspend fun desasociarDispositivoActual(): Result<Unit> {
        generacionSesion.incrementAndGet()
        return mutex.withLock {
            val hayJwt = !sessionStorage.token().isNullOrBlank()
            val habiaAsociacionPrevia = storage.tokenRegistrado() != null || storage.usuarioAsociado() != null
            val tokenADesasociar = storage.tokenRegistrado()
                ?: storage.ultimoTokenConocido()
                ?: tokenProvider.obtenerTokenActual().getOrNull()

            if (!hayJwt) {
                storage.limpiarRegistro()
                val resultado = if (habiaAsociacionPrevia || storage.invalidacionPendiente()) {
                    invalidarTokenLocalConRespaldo()
                } else {
                    Result.success(Unit)
                }
                _estadoSincronizacion.value = EstadoRegistroFcm.INACTIVO
                return@withLock resultado
            }

            // Si no se conoce el token del dispositivo actual, nunca llamamos DELETE /devices sin query
            // porque el backend eliminaría los tokens de todos los demás dispositivos del usuario.
            if (tokenADesasociar.isNullOrBlank()) {
                storage.limpiarRegistro()
                val resultado = invalidarTokenLocalConRespaldo()
                _estadoSincronizacion.value = EstadoRegistroFcm.INACTIVO
                return@withLock resultado
            }

            _estadoSincronizacion.value = EstadoRegistroFcm.SINCRONIZANDO
            val resultadoApi = apiCaller.call {
                api.desasociarDispositivo(token = tokenADesasociar)
            }.map { Unit }

            // Siempre limpiamos la asociación local antes de terminar para evitar fugas entre cuentas.
            storage.limpiarRegistro()

            if (resultadoApi.isSuccess) {
                storage.marcarInvalidacionPendiente(false)
            } else {
                // Respaldo seguro: si DELETE /devices falló (sin red, 5xx, 404 o 401/JWT expirado),
                // revocamos el token en FCM o marcamos invalidación pendiente sin conservar el JWT.
                invalidarTokenLocalConRespaldo()
            }

            _estadoSincronizacion.value = EstadoRegistroFcm.INACTIVO
            resultadoApi
        }
    }

    override suspend fun procesarInvalidacionPendiente(): Result<Unit> = mutex.withLock {
        if (!storage.invalidacionPendiente()) {
            return@withLock Result.success(Unit)
        }
        ejecutarInvalidacionPendienteLocked()
    }

    override suspend fun invalidarPorSesionExpirada(): Result<Unit> {
        generacionSesion.incrementAndGet()
        return mutex.withLock {
            val requiereRevocacion = storage.tokenRegistrado() != null ||
                storage.usuarioAsociado() != null ||
                storage.invalidacionPendiente()
            storage.limpiarRegistro()
            val resultado = if (requiereRevocacion) {
                invalidarTokenLocalConRespaldo()
            } else {
                Result.success(Unit)
            }
            _estadoSincronizacion.value = EstadoRegistroFcm.INACTIVO
            resultado
        }
    }

    override fun marcarInvalidacionPendiente() {
        generacionSesion.incrementAndGet()
        storage.limpiarRegistro()
        storage.limpiarUltimoTokenConocido()
        storage.marcarInvalidacionPendiente(true)
        _estadoSincronizacion.value = EstadoRegistroFcm.INACTIVO
    }

    override fun limpiarEstadoLocal() {
        generacionSesion.incrementAndGet()
        storage.limpiarRegistro()
        _estadoSincronizacion.value = EstadoRegistroFcm.INACTIVO
    }

    private suspend fun registrarConDeduplicacion(
        userId: String,
        token: String,
        forzar: Boolean,
        generacionInicial: Long,
    ): Result<Unit> {
        if (!sesionVigente(userId, generacionInicial)) {
            _estadoSincronizacion.value = EstadoRegistroFcm.INACTIVO
            return Result.failure(AppException("La sesión cerró antes de registrar el dispositivo."))
        }

        if (!forzar && storage.usuarioAsociado() == userId && storage.tokenRegistrado() == token) {
            _estadoSincronizacion.value = EstadoRegistroFcm.REGISTRADO
            return Result.success(Unit)
        }

        _estadoSincronizacion.value = EstadoRegistroFcm.SINCRONIZANDO
        val resultado = ejecutarConReintento(userId = userId, generacionInicial = generacionInicial) {
            apiCaller.call {
                api.registrarDispositivo(
                    RegistrarDispositivoRequestDto(
                        token = token,
                        plataforma = PLATAFORMA_ANDROID,
                    ),
                )
            }.map { Unit }
        }

        if (!sesionVigente(userId, generacionInicial)) {
            if (resultado.isSuccess) {
                // La sesión se cerró o cambió mientras POST /devices estaba en vuelo: revocar de inmediato.
                invalidarTokenLocalConRespaldo()
            }
            _estadoSincronizacion.value = EstadoRegistroFcm.INACTIVO
            return Result.failure(AppException("La sesión cerró durante el registro del dispositivo."))
        }

        resultado
            .onSuccess {
                storage.marcarRegistrado(userId = userId, token = token)
                _estadoSincronizacion.value = EstadoRegistroFcm.REGISTRADO
            }
            .onFailure { error ->
                if (error is UnauthorizedException) {
                    storage.limpiarRegistro()
                    invalidarTokenLocalConRespaldo()
                }
                _estadoSincronizacion.value = EstadoRegistroFcm.ERROR
            }
        return resultado
    }

    private suspend fun invalidarTokenLocalConRespaldo(): Result<Unit> {
        // Persistimos la marca antes de la llamada de red para sobrevivir cancelaciones, timeouts o cierres.
        storage.limpiarUltimoTokenConocido()
        storage.marcarInvalidacionPendiente(true)
        return ejecutarInvalidacionPendienteLocked()
    }

    private suspend fun ejecutarInvalidacionPendienteLocked(): Result<Unit> {
        return tokenProvider.eliminarTokenLocal()
            .onSuccess {
                storage.limpiarUltimoTokenConocido()
                storage.marcarInvalidacionPendiente(false)
            }
    }

    private suspend fun <T> ejecutarConReintento(
        userId: String,
        generacionInicial: Long,
        bloque: suspend () -> Result<T>,
    ): Result<T> {
        var ultimoResultado: Result<T>? = null
        val intentosTotales = maxReintentos.coerceAtLeast(0) + 1
        for (intento in 1..intentosTotales) {
            if (!sesionVigente(userId, generacionInicial)) {
                return Result.failure(AppException("Operación cancelada por cierre o cambio de sesión."))
            }
            val res = bloque()
            ultimoResultado = res
            if (res.isSuccess) return res
            val error = res.exceptionOrNull()
            if (error is UnauthorizedException || error is ForbiddenException) {
                return res
            }
            if (intento < intentosTotales && esperaReintentoMs > 0L) {
                delay(esperaReintentoMs * intento)
            }
        }
        return ultimoResultado ?: Result.failure(AppException("No se pudo sincronizar el dispositivo."))
    }

    private fun sesionVigente(userId: String, generacionInicial: Long): Boolean =
        generacionSesion.get() == generacionInicial && usuarioAutenticadoId() == userId

    private fun usuarioAutenticadoId(): String? {
        if (sessionStorage.token().isNullOrBlank()) return null
        val usuario = sessionStorage.usuario() ?: return null
        if (!usuario.rol.puedeRecibirNotificacionesSeguimiento) return null
        return usuario.id.takeIf { it.isNotBlank() }
    }

    companion object {
        const val PLATAFORMA_ANDROID = "ANDROID"
        const val MAX_REINTENTOS_POR_DEFECTO = 2
        const val ESPERA_BASE_MS = 1_000L
    }
}
