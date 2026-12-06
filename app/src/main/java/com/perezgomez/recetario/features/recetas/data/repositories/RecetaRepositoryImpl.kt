package com.perezgomez.recetario.features.recetas.data.repositories

import com.perezgomez.recetario.core.network.ApiCaller
import com.perezgomez.recetario.features.auth.data.repositories.VisitorIdentityManager
import com.perezgomez.recetario.features.auth.domain.repositories.SessionStorage
import com.perezgomez.recetario.features.follow.data.datasources.local.SeguimientoDao
import com.perezgomez.recetario.features.follow.data.datasources.local.SeguimientoEntity
import com.perezgomez.recetario.features.recetas.data.datasources.local.RecetaDao
import com.perezgomez.recetario.features.recetas.data.datasources.local.toDomain
import com.perezgomez.recetario.features.recetas.data.datasources.local.toDomainList
import com.perezgomez.recetario.features.recetas.data.datasources.local.toEntity
import com.perezgomez.recetario.features.recetas.data.datasources.local.toEstadoUsuarioEntity
import com.perezgomez.recetario.features.recetas.data.datasources.remote.api.RecetaApiService
import com.perezgomez.recetario.features.recetas.data.datasources.remote.mapper.toDomain
import com.perezgomez.recetario.features.recetas.data.datasources.remote.mapper.toDomainList
import com.perezgomez.recetario.features.recetas.data.datasources.remote.mapper.toRequestDto
import com.perezgomez.recetario.features.recetas.domain.entities.CambioImagen
import com.perezgomez.recetario.features.recetas.domain.entities.EventoSocialReceta
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.features.recetas.domain.entities.ResultadoLike
import com.perezgomez.recetario.features.recetas.domain.repositories.RecetaRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Repositorio offline-first con Room como fuente única de verdad local (SSOT)
 * y sincronización remota contra la API REST.
 *
 * - La información privada (propiedad, favoritos, me gusta) se particiona en Room por [actorKey]
 *   ("USER#<userId>" para cocineros autenticados o "ANON" para visitante).
 * - Las mutaciones (crear, editar, eliminar, like, favorito) solo modifican Room
 *   después de recibir confirmación exitosa de la API (sin cola de escrituras offline).
 * - Cuando no hay sesión activa y el visitante da o quita like, asegura previamente
 *   la identidad anónima firmada mediante [VisitorIdentityManager].
 */
@Singleton
class RecetaRepositoryImpl @Inject constructor(
    private val api: RecetaApiService,
    private val recetaDao: RecetaDao,
    private val seguimientoDao: SeguimientoDao,
    private val sessionStorage: SessionStorage,
    private val visitorIdentityManager: VisitorIdentityManager,
    private val apiCaller: ApiCaller,
) : RecetaRepository {

    private val _eventosSociales = MutableSharedFlow<EventoSocialReceta>(extraBufferCapacity = 64)
    override val eventosSociales: Flow<EventoSocialReceta> = _eventosSociales.asSharedFlow()

    override fun observarCatalogo(): Flow<List<Receta>> {
        val actorKey = resolverActorKey()
        return recetaDao.observarCatalogo(actorKey).map { it.toDomainList() }
    }

    override fun observarMisRecetas(): Flow<List<Receta>> {
        val userKey = resolverUserActorKeyOrNull() ?: return flowOf(emptyList())
        return recetaDao.observarMisRecetas(userKey).map { it.toDomainList() }
    }

    override fun observarFavoritos(): Flow<List<Receta>> {
        val userKey = resolverUserActorKeyOrNull() ?: return flowOf(emptyList())
        return recetaDao.observarFavoritos(userKey).map { it.toDomainList() }
    }

    override fun observarReceta(id: String): Flow<Receta?> {
        val actorKey = resolverActorKey()
        return recetaDao.observarPorId(id, actorKey).map { it?.toDomain() }
    }

    override suspend fun listar(soloMias: Boolean): Result<List<Receta>> {
        val actorInicial = resolverActorKey()
        return apiCaller.call { api.listar(if (soloMias) true else null) }
            .map { respuesta -> respuesta.recetas.toDomainList() }
            .onSuccess { recetas ->
                val ahora = System.currentTimeMillis()
                val actorKey = resolverActorKey()
                if (actorKey != actorInicial) return@onSuccess
                if (soloMias) {
                    val userKey = resolverUserActorKeyOrNull() ?: return@onSuccess
                    val propias = recetas.filter { it.esPropia }
                    recetaDao.reemplazarMisRecetas(
                        actorKey = userKey,
                        recetas = propias.map { it.toEntity(enCatalogoPublico = false, actualizadoLocalEn = ahora) },
                        estados = propias.map {
                            it.toEstadoUsuarioEntity(
                                actorKey = userKey,
                                enMisRecetas = true,
                                enFavoritos = it.esFavorito,
                            )
                        },
                    )
                } else {
                    recetaDao.reemplazarCatalogo(
                        actorKey = actorKey,
                        recetas = recetas.map { it.toEntity(enCatalogoPublico = true, actualizadoLocalEn = ahora) },
                        estados = recetas.map {
                            val esVisitante = actorKey == ACTOR_ANON
                            it.toEstadoUsuarioEntity(
                                actorKey = actorKey,
                                enMisRecetas = !esVisitante && it.esPropia,
                                enFavoritos = !esVisitante && it.esFavorito,
                            ).let { estado ->
                                if (esVisitante) {
                                    estado.copy(
                                        esPropia = false,
                                        esFavorito = false,
                                        favorita = false,
                                        siguiendoAutor = false,
                                    )
                                } else {
                                    estado
                                }
                            }
                        },
                    )
                    if (actorKey != ACTOR_ANON) {
                        sincronizarSeguimientosDesdeRecetas(actorKey, recetas, ahora)
                    }
                }
            }
    }

    override suspend fun obtener(id: String): Result<Receta> {
        val actorInicial = resolverActorKey()
        return apiCaller.call { api.obtener(id) }
            .map { it.toDomain() }
            .onSuccess { receta ->
                val actorKey = resolverActorKey()
                if (actorKey != actorInicial) return@onSuccess
                val esVisitante = actorKey == ACTOR_ANON
                val estadoBase = receta.toEstadoUsuarioEntity(
                    actorKey = actorKey,
                    enMisRecetas = !esVisitante && receta.esPropia,
                    enFavoritos = !esVisitante && receta.esFavorito,
                ).let { estado ->
                    if (esVisitante) {
                        estado.copy(
                            esPropia = false,
                            esFavorito = false,
                            favorita = false,
                            siguiendoAutor = false,
                        )
                    } else {
                        estado
                    }
                }
                recetaDao.guardarRecetaIndividual(
                    receta = receta.toEntity(enCatalogoPublico = false),
                    estado = estadoBase,
                )
                if (!esVisitante) {
                    sincronizarSeguimientosDesdeRecetas(actorKey, listOf(receta), System.currentTimeMillis())
                }
            }
    }

    override suspend fun crear(receta: Receta): Result<Receta> =
        apiCaller.call { api.crear(receta.toRequestDto(incluirFavorita = false)) }
            .map { it.toDomain() }
            .onSuccess { creada ->
                val actorKey = resolverActorKey()
                recetaDao.guardarRecetaIndividual(
                    receta = creada.toEntity(enCatalogoPublico = true),
                    estado = creada.toEstadoUsuarioEntity(
                        actorKey = actorKey,
                        enMisRecetas = creada.esPropia,
                        enFavoritos = creada.esFavorito,
                    ),
                )
            }

    override suspend fun actualizar(receta: Receta, imagen: CambioImagen): Result<Receta> =
        apiCaller.call {
            api.actualizar(receta.id, receta.toRequestDto(imagen = imagen, incluirFavorita = false))
        }
            .map { it.toDomain() }
            .onSuccess { actualizada ->
                val actorKey = resolverActorKey()
                recetaDao.guardarRecetaIndividual(
                    receta = actualizada.toEntity(enCatalogoPublico = true),
                    estado = actualizada.toEstadoUsuarioEntity(
                        actorKey = actorKey,
                        enMisRecetas = actualizada.esPropia,
                        enFavoritos = actualizada.esFavorito,
                    ),
                )
            }

    override suspend fun eliminar(id: String): Result<Unit> =
        apiCaller.call { api.eliminar(id) }.onSuccess {
            recetaDao.eliminarReceta(id)
            _eventosSociales.tryEmit(EventoSocialReceta.RecetaEliminada(id))
        }

    override suspend fun listarFavoritos(): Result<List<Receta>> =
        apiCaller.call { api.listarFavoritos() }
            .map { respuesta -> respuesta.recetas.toDomainList() }
            .onSuccess { recetas ->
                val userKey = resolverUserActorKeyOrNull() ?: return@onSuccess
                val ahora = System.currentTimeMillis()
                recetaDao.reemplazarFavoritos(
                    actorKey = userKey,
                    recetas = recetas.map { it.toEntity(enCatalogoPublico = false, actualizadoLocalEn = ahora) },
                    estados = recetas.map {
                        it.toEstadoUsuarioEntity(
                            actorKey = userKey,
                            enMisRecetas = it.esPropia,
                            enFavoritos = true,
                        ).copy(esFavorito = true)
                    },
                )
                sincronizarSeguimientosDesdeRecetas(userKey, recetas, ahora)
            }

    override suspend fun darLike(recetaId: String): Result<ResultadoLike> =
        ejecutarAccionLike(recetaId) { api.darLike(recetaId).toDomain() }

    override suspend fun quitarLike(recetaId: String): Result<ResultadoLike> =
        ejecutarAccionLike(recetaId) { api.quitarLike(recetaId).toDomain() }

    override suspend fun guardarFavorito(recetaId: String): Result<Boolean> =
        apiCaller.call { api.guardarFavorito(recetaId).esFavorito }
            .onSuccess { esFav ->
                resolverUserActorKeyOrNull()?.let { userKey ->
                    recetaDao.actualizarFavorito(recetaId, userKey, esFav)
                }
                _eventosSociales.tryEmit(EventoSocialReceta.FavoritoActualizado(recetaId, esFav))
            }

    override suspend fun quitarFavorito(recetaId: String): Result<Boolean> =
        apiCaller.call { api.quitarFavorito(recetaId).esFavorito }
            .onSuccess { esFav ->
                resolverUserActorKeyOrNull()?.let { userKey ->
                    recetaDao.actualizarFavorito(recetaId, userKey, esFav)
                }
                _eventosSociales.tryEmit(EventoSocialReceta.FavoritoActualizado(recetaId, esFav))
            }

    private suspend fun ejecutarAccionLike(
        recetaId: String,
        llamada: suspend () -> ResultadoLike,
    ): Result<ResultadoLike> {
        if (sessionStorage.token().isNullOrBlank()) {
            visitorIdentityManager.asegurarTokenVisitante().getOrElse { error ->
                return Result.failure(error)
            }
        }
        return apiCaller.call { llamada() }.onSuccess { resultado ->
            val actorKey = resolverActorKey()
            recetaDao.actualizarLike(
                recetaId = resultado.recetaId,
                actorKey = actorKey,
                likesCount = resultado.likesCount,
                leDiLike = resultado.leDiLike,
            )
            _eventosSociales.tryEmit(
                EventoSocialReceta.LikeActualizado(
                    recetaId = resultado.recetaId,
                    likesCount = resultado.likesCount,
                    leDiLike = resultado.leDiLike,
                ),
            )
        }
    }

    private suspend fun sincronizarSeguimientosDesdeRecetas(
        actorKey: String,
        recetas: List<Receta>,
        ahora: Long,
    ) {
        val porAutor = recetas
            .filter { !it.esPropia && !it.autorId.isNullOrBlank() }
            .groupBy { it.autorId!! }

        porAutor.forEach { (autorId, recetasAutor) ->
            val siguiendo = recetasAutor.any { it.siguiendoAutor }
            val nombreAutor = recetasAutor.firstNotNullOfOrNull { it.autorNombre?.takeIf(String::isNotBlank) }
            if (siguiendo) {
                val previo = seguimientoDao.obtenerSeguimiento(actorKey, autorId)
                seguimientoDao.upsert(
                    SeguimientoEntity(
                        actorKey = actorKey,
                        autorId = autorId,
                        autorNombre = nombreAutor ?: previo?.autorNombre,
                        siguiendoDesde = previo?.siguiendoDesde.orEmpty(),
                        seguidores = previo?.seguidores,
                        actualizadoLocalEn = ahora,
                    ),
                )
            } else {
                seguimientoDao.eliminar(actorKey, autorId)
            }
            recetaDao.actualizarSiguiendoPorAutor(actorKey, autorId, siguiendo)
        }
    }

    private fun resolverUserActorKeyOrNull(): String? {
        if (sessionStorage.token().isNullOrBlank()) return null
        val userId = sessionStorage.usuario()?.id?.takeIf { it.isNotBlank() } ?: return null
        return "USER#$userId"
    }

    private fun resolverActorKey(): String = resolverUserActorKeyOrNull() ?: ACTOR_ANON

    companion object {
        const val ACTOR_ANON = "ANON"
    }
}
