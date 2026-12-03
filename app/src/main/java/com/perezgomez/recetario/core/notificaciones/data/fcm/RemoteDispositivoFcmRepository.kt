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
 * Reglas de seguridad y consistencia:
 * - Solo registra dispositivos para sesiones autenticadas con JWT (`COCINERO` o `EXPLORADOR`);
 *   los visitantes anónimos no son admitidos por `Api_Recetario/main` (`401`).
 * - Deduplica llamadas idénticas para el mismo par `(userId, token)` y evita condiciones de carrera con [Mutex].
 * - Nunca expone ni registra tokens FCM en logs ni mensajes de error.
 * - Reintenta errores transitorios de red de forma acotada sin reintentar `401`/`403`.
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
    private val _estadoSincronizacion = MutableStateFlow(EstadoRegistroFcm.INACTIVO)
    override val estadoSincronizacion: StateFlow<EstadoRegistroFcm> = _estadoSincronizacion.asStateFlow()

    override suspend fun registrarDispositivoActual(forzar: Boolean): Result<Unit> = mutex.withLock {
        val userId = usuarioAutenticadoId()
        if (userId == null) {
            _estadoSincronizacion.value = EstadoRegistroFcm.RESTRINGIDO_VISITANTE
            return@withLock Result.success(Unit)
        }

        val token = tokenProvider.obtenerTokenActual()
            .onSuccess { storage.guardarUltimoTokenConocido(it) }
            .getOrElse { error ->
                val respaldo = storage.ultimoTokenConocido()
                if (respaldo.isNullOrBlank()) {
                    _estadoSincronizacion.value = EstadoRegistroFcm.ERROR
                    return@withLock Result.failure(error)
                }
                respaldo
            }

        registrarConDeduplicacion(userId = userId, token = token, forzar = forzar)
    }

    override suspend fun actualizarTokenRenovado(nuevoToken: String): Result<Unit> = mutex.withLock {
        val tokenLimpio = nuevoToken.trim()
        if (tokenLimpio.length < 10) {
            return@withLock Result.failure(AppException("Token FCM inválido."))
        }
        storage.guardarUltimoTokenConocido(tokenLimpio)

        val userId = usuarioAutenticadoId()
        if (userId == null) {
            _estadoSincronizacion.value = EstadoRegistroFcm.RESTRINGIDO_VISITANTE
            return@withLock Result.success(Unit)
        }

        val tokenAnterior = storage.tokenRegistrado()
            ?.takeIf { storage.usuarioAsociado() == userId && it != tokenLimpio }

        val resultado = registrarConDeduplicacion(userId = userId, token = tokenLimpio, forzar = true)
        if (resultado.isSuccess && tokenAnterior != null) {
            // Limpieza best-effort del token reemplazado para no acumular registros obsoletos en DynamoDB.
            runCatching { apiCaller.call { api.desasociarDispositivo(token = tokenAnterior) } }
        }
        resultado
    }

    override suspend fun desasociarDispositivoActual(): Result<Unit> = mutex.withLock {
        val hayJwt = !sessionStorage.token().isNullOrBlank()
        val tokenADesasociar = storage.tokenRegistrado()
            ?: storage.ultimoTokenConocido()
            ?: tokenProvider.obtenerTokenActual().getOrNull()

        if (!hayJwt) {
            storage.limpiarRegistro()
            _estadoSincronizacion.value = EstadoRegistroFcm.INACTIVO
            return@withLock Result.success(Unit)
        }

        _estadoSincronizacion.value = EstadoRegistroFcm.SINCRONIZANDO
        val resultado = apiCaller.call {
            api.desasociarDispositivo(token = tokenADesasociar)
        }.map { Unit }

        // Siempre limpiamos la asociación local antes del cierre de sesión para evitar fugas entre cuentas.
        storage.limpiarRegistro()
        _estadoSincronizacion.value = EstadoRegistroFcm.INACTIVO
        resultado
    }

    override fun limpiarEstadoLocal() {
        storage.limpiarRegistro()
        _estadoSincronizacion.value = EstadoRegistroFcm.INACTIVO
    }

    private suspend fun registrarConDeduplicacion(
        userId: String,
        token: String,
        forzar: Boolean,
    ): Result<Unit> {
        if (!forzar && storage.usuarioAsociado() == userId && storage.tokenRegistrado() == token) {
            _estadoSincronizacion.value = EstadoRegistroFcm.REGISTRADO
            return Result.success(Unit)
        }

        _estadoSincronizacion.value = EstadoRegistroFcm.SINCRONIZANDO
        val resultado = ejecutarConReintento {
            apiCaller.call {
                api.registrarDispositivo(
                    RegistrarDispositivoRequestDto(
                        token = token,
                        plataforma = PLATAFORMA_ANDROID,
                    ),
                )
            }.map { Unit }
        }

        resultado
            .onSuccess {
                storage.marcarRegistrado(userId = userId, token = token)
                _estadoSincronizacion.value = EstadoRegistroFcm.REGISTRADO
            }
            .onFailure { error ->
                if (error is UnauthorizedException) {
                    storage.limpiarRegistro()
                }
                _estadoSincronizacion.value = EstadoRegistroFcm.ERROR
            }
        return resultado
    }

    private suspend fun <T> ejecutarConReintento(bloque: suspend () -> Result<T>): Result<T> {
        var ultimoResultado: Result<T>? = null
        val intentosTotales = maxReintentos.coerceAtLeast(0) + 1
        for (intento in 1..intentosTotales) {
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
