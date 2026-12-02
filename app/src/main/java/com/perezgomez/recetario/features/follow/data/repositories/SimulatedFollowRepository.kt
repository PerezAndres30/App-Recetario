package com.perezgomez.recetario.features.follow.data.repositories

import com.perezgomez.recetario.BuildConfig
import com.perezgomez.recetario.core.domain.error.AppException
import com.perezgomez.recetario.features.auth.domain.repositories.SessionStorage
import com.perezgomez.recetario.features.follow.domain.entities.EstadoSeguimiento
import com.perezgomez.recetario.features.follow.domain.repositories.FollowRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Implementación temporal SIMULADA en memoria de [FollowRepository] para desarrollo,
 * pruebas y escenarios de demostración mientras se definen los endpoints oficiales del backend.
 *
 * Restricciones de seguridad y arquitectura:
 * - No realiza llamadas HTTP ficticias ni inventa contratos del servidor.
 * - Marca explícitamente cada respuesta con [EstadoSeguimiento.esSimulado] = true para
 *   no presentar seguimientos locales como operaciones confirmadas por el servidor.
 * - Aísla el estado por usuario autenticado (`userId` de [SessionStorage]).
 * - En compilaciones de producción (`BuildConfig.DEBUG == false`), rechaza operaciones
 *   simuladas para evitar acciones ficticias en producción.
 * - Aislada de la futura implementación remota (`RemoteFollowRepository`), que podrá
 *   conectarse sustituyendo únicamente el binding en [com.perezgomez.recetario.features.follow.di.FollowModule].
 */
@Singleton
class SimulatedFollowRepository internal constructor(
    private val sessionStorage: SessionStorage,
    private val habilitadoParaDemo: Boolean,
) : FollowRepository {

    @Inject
    constructor(sessionStorage: SessionStorage) : this(
        sessionStorage = sessionStorage,
        habilitadoParaDemo = BuildConfig.DEBUG,
    )

    private val _seguidosPorUsuario = MutableStateFlow<Map<String, Set<String>>>(emptyMap())

    override fun observarEstadoSeguimiento(cocineroId: String): Flow<EstadoSeguimiento> {
        val userId = resolverUsuarioAutenticadoId()
        if (!habilitadoParaDemo || userId == null || cocineroId.isBlank() || userId == cocineroId) {
            return flowOf(
                EstadoSeguimiento(
                    cocineroId = cocineroId,
                    siguiendo = false,
                    esSimulado = false,
                ),
            )
        }
        return _seguidosPorUsuario.map { mapa ->
            val siguiendo = mapa[userId]?.contains(cocineroId) == true
            EstadoSeguimiento(
                cocineroId = cocineroId,
                siguiendo = siguiendo,
                esSimulado = true,
            )
        }
    }

    override suspend fun seguir(cocineroId: String): Result<EstadoSeguimiento> =
        actualizarSeguimiento(cocineroId = cocineroId, seguir = true)

    override suspend fun dejarDeSeguir(cocineroId: String): Result<EstadoSeguimiento> =
        actualizarSeguimiento(cocineroId = cocineroId, seguir = false)

    private fun actualizarSeguimiento(cocineroId: String, seguir: Boolean): Result<EstadoSeguimiento> {
        if (!habilitadoParaDemo) {
            return Result.failure(
                AppException("El seguimiento de cocineros aún no está disponible en el servidor."),
            )
        }
        val userId = resolverUsuarioAutenticadoId()
            ?: return Result.failure(AppException("Inicia sesión para seguir a otros cocineros."))
        if (cocineroId.isBlank()) {
            return Result.failure(AppException("No se encontró la información del autor de esta receta."))
        }
        if (userId == cocineroId) {
            return Result.failure(AppException("No puedes seguirte a ti mismo."))
        }

        _seguidosPorUsuario.update { mapa ->
            val actuales = mapa[userId].orEmpty()
            val actualizados = if (seguir) actuales + cocineroId else actuales - cocineroId
            mapa + (userId to actualizados)
        }

        return Result.success(
            EstadoSeguimiento(
                cocineroId = cocineroId,
                siguiendo = seguir,
                esSimulado = true,
            ),
        )
    }

    private fun resolverUsuarioAutenticadoId(): String? {
        if (sessionStorage.token().isNullOrBlank()) return null
        return sessionStorage.usuario()?.id?.takeIf { it.isNotBlank() }
    }
}
