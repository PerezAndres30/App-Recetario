package com.perezgomez.recetario.features.follow.data.repositories

import com.perezgomez.recetario.core.domain.error.AppException
import com.perezgomez.recetario.core.network.ApiCaller
import com.perezgomez.recetario.features.auth.domain.repositories.SessionStorage
import com.perezgomez.recetario.features.follow.data.datasources.local.SeguimientoDao
import com.perezgomez.recetario.features.follow.data.datasources.local.SeguimientoEntity
import com.perezgomez.recetario.features.follow.data.datasources.remote.FollowApiService
import com.perezgomez.recetario.features.follow.domain.entities.CocineroSeguido
import com.perezgomez.recetario.features.follow.domain.entities.EstadoSeguimiento
import com.perezgomez.recetario.features.follow.domain.repositories.FollowRepository
import com.perezgomez.recetario.features.recetas.data.datasources.local.RecetaDao
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Implementación real de [FollowRepository] conectada a los endpoints oficiales de
 * `Api_Recetario/main` y respaldada por Room ([SeguimientoDao] + [RecetaDao]) como caché local.
 *
 * Reglas de consistencia:
 * - Room es la fuente única de lectura reactiva (consistente entre recetas del mismo autor y tras reinicios).
 * - Las mutaciones (`seguir` / `dejarDeSeguir`) únicamente actualizan Room tras confirmación 2xx del servidor.
 * - El backend oficial exige `Authorization: Bearer <jwt>` (`getUserId`) en los cuatro endpoints;
 *   los visitantes anónimos reciben estado `siguiendo = false` sin inventar operaciones.
 */
@Singleton
class RemoteFollowRepository @Inject constructor(
    private val api: FollowApiService,
    private val seguimientoDao: SeguimientoDao,
    private val recetaDao: RecetaDao,
    private val sessionStorage: SessionStorage,
    private val apiCaller: ApiCaller,
) : FollowRepository {

    override fun observarEstadoSeguimiento(cocineroId: String): Flow<EstadoSeguimiento> {
        val userId = resolverUsuarioAutenticadoId()
        if (userId == null || cocineroId.isBlank() || userId == cocineroId) {
            return flowOf(EstadoSeguimiento(cocineroId = cocineroId, siguiendo = false, esSimulado = false))
        }
        val actorKey = actorKeyDe(userId)
        return seguimientoDao.observarSeguimiento(actorKey, cocineroId).map { entidad ->
            EstadoSeguimiento(
                cocineroId = cocineroId,
                siguiendo = entidad != null,
                seguidores = entidad?.seguidores,
                esSimulado = false,
            )
        }
    }

    override fun observarSeguidos(): Flow<List<CocineroSeguido>> {
        val userId = resolverUsuarioAutenticadoId() ?: return flowOf(emptyList())
        return seguimientoDao.observarSeguidos(actorKeyDe(userId)).map { lista ->
            lista.map {
                CocineroSeguido(
                    autorId = it.autorId,
                    autorNombre = it.autorNombre,
                    siguiendoDesde = it.siguiendoDesde,
                )
            }
        }
    }

    override suspend fun refrescarEstadoSeguimiento(cocineroId: String): Result<EstadoSeguimiento> {
        val userId = resolverUsuarioAutenticadoId()
            ?: return Result.failure(AppException("Inicia sesión para consultar el seguimiento de cocineros."))
        if (cocineroId.isBlank()) {
            return Result.failure(AppException("No se encontró la información del autor de esta receta."))
        }
        val actorKey = actorKeyDe(userId)
        return apiCaller.call { api.consultarSeguimiento(cocineroId) }
            .map { dto ->
                if (resolverUsuarioAutenticadoId() == userId) {
                    persistirEstadoConfirmado(
                        actorKey = actorKey,
                        autorId = dto.autorId,
                        siguiendo = dto.siguiendo,
                        seguidores = dto.seguidores,
                    )
                }
                EstadoSeguimiento(
                    cocineroId = dto.autorId,
                    siguiendo = dto.siguiendo,
                    seguidores = dto.seguidores,
                    esSimulado = false,
                )
            }
    }

    override suspend fun sincronizarSeguidos(): Result<List<CocineroSeguido>> {
        val userId = resolverUsuarioAutenticadoId()
            ?: return Result.failure(AppException("Inicia sesión para sincronizar tus cocineros seguidos."))
        val actorKey = actorKeyDe(userId)
        return apiCaller.call { api.listarSeguidos() }
            .map { respuesta ->
                val ahora = System.currentTimeMillis()
                val entidades = respuesta.seguidos.map { dto ->
                    SeguimientoEntity(
                        actorKey = actorKey,
                        autorId = dto.autorId,
                        autorNombre = dto.autorNombre,
                        siguiendoDesde = dto.siguiendoDesde,
                        actualizadoLocalEn = ahora,
                    )
                }
                if (resolverUsuarioAutenticadoId() == userId) {
                    seguimientoDao.reemplazarSeguidos(actorKey, entidades)
                    // Limpia estados obsoletos en receta_estado_usuario y remarca solo los autores vigentes.
                    recetaDao.reemplazarSiguiendoPorAutores(actorKey, entidades.map { it.autorId })
                }
                respuesta.seguidos.map {
                    CocineroSeguido(
                        autorId = it.autorId,
                        autorNombre = it.autorNombre,
                        siguiendoDesde = it.siguiendoDesde,
                    )
                }
            }
    }

    override suspend fun seguir(cocineroId: String): Result<EstadoSeguimiento> {
        val userId = resolverUsuarioAutenticadoId()
            ?: return Result.failure(AppException("Inicia sesión para seguir a otros cocineros."))
        if (cocineroId.isBlank()) {
            return Result.failure(AppException("No se encontró la información del autor de esta receta."))
        }
        if (userId == cocineroId) {
            return Result.failure(AppException("No puedes seguirte a ti mismo."))
        }
        val actorKey = actorKeyDe(userId)
        return apiCaller.call { api.seguir(cocineroId) }
            .map { dto ->
                if (resolverUsuarioAutenticadoId() == userId) {
                    persistirEstadoConfirmado(
                        actorKey = actorKey,
                        autorId = dto.autorId,
                        siguiendo = dto.siguiendo,
                        seguidores = dto.seguidores,
                    )
                }
                EstadoSeguimiento(
                    cocineroId = dto.autorId,
                    siguiendo = dto.siguiendo,
                    seguidores = dto.seguidores,
                    esSimulado = false,
                )
            }
    }

    override suspend fun dejarDeSeguir(cocineroId: String): Result<EstadoSeguimiento> {
        val userId = resolverUsuarioAutenticadoId()
            ?: return Result.failure(AppException("Inicia sesión para gestionar los cocineros que sigues."))
        if (cocineroId.isBlank()) {
            return Result.failure(AppException("No se encontró la información del autor de esta receta."))
        }
        val actorKey = actorKeyDe(userId)
        return apiCaller.call { api.dejarDeSeguir(cocineroId) }
            .map { dto ->
                if (resolverUsuarioAutenticadoId() == userId) {
                    persistirEstadoConfirmado(
                        actorKey = actorKey,
                        autorId = dto.autorId,
                        siguiendo = dto.siguiendo,
                        seguidores = dto.seguidores,
                    )
                }
                EstadoSeguimiento(
                    cocineroId = dto.autorId,
                    siguiendo = dto.siguiendo,
                    seguidores = dto.seguidores,
                    esSimulado = false,
                )
            }
    }

    private suspend fun persistirEstadoConfirmado(
        actorKey: String,
        autorId: String,
        siguiendo: Boolean,
        seguidores: Int?,
    ) {
        if (siguiendo) {
            val previo = seguimientoDao.obtenerSeguimiento(actorKey, autorId)
            seguimientoDao.upsert(
                SeguimientoEntity(
                    actorKey = actorKey,
                    autorId = autorId,
                    autorNombre = previo?.autorNombre,
                    siguiendoDesde = previo?.siguiendoDesde.orEmpty(),
                    seguidores = seguidores ?: previo?.seguidores,
                    actualizadoLocalEn = System.currentTimeMillis(),
                ),
            )
        } else {
            seguimientoDao.eliminar(actorKey, autorId)
        }
        recetaDao.actualizarSiguiendoPorAutor(actorKey, autorId, siguiendo)
    }

    private fun resolverUsuarioAutenticadoId(): String? {
        if (sessionStorage.token().isNullOrBlank()) return null
        val usuario = sessionStorage.usuario() ?: return null
        if (!usuario.rol.puedeSeguirCocineros) return null
        return usuario.id.takeIf { it.isNotBlank() }
    }

    private fun actorKeyDe(userId: String): String = "USER#$userId"
}
