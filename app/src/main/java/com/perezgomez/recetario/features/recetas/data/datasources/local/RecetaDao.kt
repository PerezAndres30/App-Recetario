package com.perezgomez.recetario.features.recetas.data.datasources.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface RecetaDao {

    @Query(
        """
        SELECT r.*, s.esPropia, s.esFavorito, s.leDiLike, s.favorita, s.siguiendoAutor
        FROM recetas r
        LEFT JOIN receta_estado_usuario s
            ON r.id = s.recetaId AND s.actorKey = :actorKey
        WHERE r.enCatalogoPublico = 1
        ORDER BY r.actualizadaEn DESC, r.creadaEn DESC, r.titulo ASC
        """,
    )
    fun observarCatalogo(actorKey: String): Flow<List<RecetaConEstadoRow>>

    @Query(
        """
        SELECT r.*, s.esPropia, s.esFavorito, s.leDiLike, s.favorita, s.siguiendoAutor
        FROM recetas r
        INNER JOIN receta_estado_usuario s
            ON r.id = s.recetaId
        WHERE s.actorKey = :actorKey AND s.esPropia = 1 AND s.enMisRecetas = 1
        ORDER BY r.actualizadaEn DESC, r.creadaEn DESC, r.titulo ASC
        """,
    )
    fun observarMisRecetas(actorKey: String): Flow<List<RecetaConEstadoRow>>

    @Query(
        """
        SELECT r.*, s.esPropia, s.esFavorito, s.leDiLike, s.favorita, s.siguiendoAutor
        FROM recetas r
        INNER JOIN receta_estado_usuario s
            ON r.id = s.recetaId
        WHERE s.actorKey = :actorKey AND s.esFavorito = 1 AND s.enFavoritos = 1
        ORDER BY r.actualizadaEn DESC, r.creadaEn DESC, r.titulo ASC
        """,
    )
    fun observarFavoritos(actorKey: String): Flow<List<RecetaConEstadoRow>>

    @Query(
        """
        SELECT r.*, s.esPropia, s.esFavorito, s.leDiLike, s.favorita, s.siguiendoAutor
        FROM recetas r
        LEFT JOIN receta_estado_usuario s
            ON r.id = s.recetaId AND s.actorKey = :actorKey
        WHERE r.id = :id
        LIMIT 1
        """,
    )
    fun observarPorId(id: String, actorKey: String): Flow<RecetaConEstadoRow?>

    @Query(
        """
        SELECT r.*, s.esPropia, s.esFavorito, s.leDiLike, s.favorita, s.siguiendoAutor
        FROM recetas r
        LEFT JOIN receta_estado_usuario s
            ON r.id = s.recetaId AND s.actorKey = :actorKey
        WHERE r.id = :id
        LIMIT 1
        """,
    )
    suspend fun obtenerPorId(id: String, actorKey: String): RecetaConEstadoRow?

    @Query("SELECT enCatalogoPublico FROM recetas WHERE id = :id LIMIT 1")
    suspend fun estaEnCatalogoPublico(id: String): Boolean?

    @Query("SELECT * FROM receta_estado_usuario WHERE actorKey = :actorKey AND recetaId = :recetaId LIMIT 1")
    suspend fun obtenerEstadoUsuario(actorKey: String, recetaId: String): RecetaEstadoUsuarioEntity?

    @Upsert
    suspend fun upsertRecetas(recetas: List<RecetaEntity>)

    @Upsert
    suspend fun upsertReceta(receta: RecetaEntity)

    @Upsert
    suspend fun upsertEstados(estados: List<RecetaEstadoUsuarioEntity>)

    @Upsert
    suspend fun upsertEstado(estado: RecetaEstadoUsuarioEntity)

    @Query("UPDATE recetas SET enCatalogoPublico = 0")
    suspend fun desmarcarCatalogoPublico()

    @Query("UPDATE receta_estado_usuario SET esPropia = 0, enMisRecetas = 0 WHERE actorKey = :actorKey")
    suspend fun desmarcarMisRecetas(actorKey: String)

    @Query("UPDATE receta_estado_usuario SET esFavorito = 0, enFavoritos = 0 WHERE actorKey = :actorKey")
    suspend fun desmarcarFavoritos(actorKey: String)

    @Query("UPDATE recetas SET likesCount = :likesCount WHERE id = :recetaId")
    suspend fun actualizarLikesCount(recetaId: String, likesCount: Int)

    @Query(
        """
        UPDATE receta_estado_usuario
        SET siguiendoAutor = :siguiendo
        WHERE actorKey = :actorKey
          AND recetaId IN (SELECT id FROM recetas WHERE autorId = :autorId)
        """,
    )
    suspend fun actualizarSiguiendoPorAutor(actorKey: String, autorId: String, siguiendo: Boolean)

    @Query("UPDATE receta_estado_usuario SET siguiendoAutor = 0 WHERE actorKey = :actorKey")
    suspend fun desmarcarSiguiendoDeActor(actorKey: String)

    @Transaction
    suspend fun reemplazarSiguiendoPorAutores(actorKey: String, autorIdsSeguidos: List<String>) {
        desmarcarSiguiendoDeActor(actorKey)
        autorIdsSeguidos.forEach { autorId ->
            actualizarSiguiendoPorAutor(actorKey, autorId, true)
        }
    }

    @Query("DELETE FROM recetas WHERE id = :id")
    suspend fun eliminarReceta(id: String)

    @Query("DELETE FROM receta_estado_usuario WHERE actorKey = :actorKey")
    suspend fun limpiarEstadoDeActor(actorKey: String)

    @Query(
        """
        DELETE FROM recetas
        WHERE enCatalogoPublico = 0
          AND id NOT IN (
              SELECT recetaId FROM receta_estado_usuario
              WHERE enMisRecetas = 1 OR enFavoritos = 1
          )
        """,
    )
    suspend fun eliminarRecetasHuerfanas()

    @Transaction
    suspend fun reemplazarCatalogo(
        actorKey: String,
        recetas: List<RecetaEntity>,
        estados: List<RecetaEstadoUsuarioEntity>,
    ) {
        desmarcarCatalogoPublico()
        if (recetas.isNotEmpty()) {
            upsertRecetas(recetas)
        }
        if (estados.isNotEmpty()) {
            upsertEstados(estados)
        }
        eliminarRecetasHuerfanas()
    }

    @Transaction
    suspend fun reemplazarMisRecetas(
        actorKey: String,
        recetas: List<RecetaEntity>,
        estados: List<RecetaEstadoUsuarioEntity>,
    ) {
        desmarcarMisRecetas(actorKey)
        if (recetas.isNotEmpty()) {
            val preservandoCatalogo = recetas.map { entidad ->
                val yaEnCatalogo = estaEnCatalogoPublico(entidad.id) == true
                if (yaEnCatalogo && !entidad.enCatalogoPublico) {
                    entidad.copy(enCatalogoPublico = true)
                } else {
                    entidad
                }
            }
            upsertRecetas(preservandoCatalogo)
        }
        if (estados.isNotEmpty()) {
            upsertEstados(estados)
        }
        eliminarRecetasHuerfanas()
    }

    @Transaction
    suspend fun reemplazarFavoritos(
        actorKey: String,
        recetas: List<RecetaEntity>,
        estados: List<RecetaEstadoUsuarioEntity>,
    ) {
        desmarcarFavoritos(actorKey)
        if (recetas.isNotEmpty()) {
            val preservandoCatalogo = recetas.map { entidad ->
                val yaEnCatalogo = estaEnCatalogoPublico(entidad.id) == true
                if (yaEnCatalogo && !entidad.enCatalogoPublico) {
                    entidad.copy(enCatalogoPublico = true)
                } else {
                    entidad
                }
            }
            upsertRecetas(preservandoCatalogo)
        }
        if (estados.isNotEmpty()) {
            upsertEstados(estados)
        }
        eliminarRecetasHuerfanas()
    }

    @Transaction
    suspend fun guardarRecetaIndividual(
        receta: RecetaEntity,
        estado: RecetaEstadoUsuarioEntity,
    ) {
        val yaEnCatalogo = estaEnCatalogoPublico(receta.id) == true
        val recetaFinal = if (yaEnCatalogo && !receta.enCatalogoPublico) {
            receta.copy(enCatalogoPublico = true)
        } else {
            receta
        }
        upsertReceta(recetaFinal)
        upsertEstado(estado)
    }

    @Transaction
    suspend fun actualizarLike(
        recetaId: String,
        actorKey: String,
        likesCount: Int,
        leDiLike: Boolean,
    ) {
        val existe = estaEnCatalogoPublico(recetaId) != null
        if (!existe) return
        actualizarLikesCount(recetaId, likesCount.coerceAtLeast(0))
        val previo = obtenerEstadoUsuario(actorKey, recetaId)
        val actualizado = previo?.copy(leDiLike = leDiLike)
            ?: RecetaEstadoUsuarioEntity(
                actorKey = actorKey,
                recetaId = recetaId,
                esPropia = false,
                esFavorito = false,
                leDiLike = leDiLike,
                favorita = false,
                enMisRecetas = false,
                enFavoritos = false,
            )
        upsertEstado(actualizado)
    }

    @Transaction
    suspend fun actualizarFavorito(
        recetaId: String,
        actorKey: String,
        esFavorito: Boolean,
    ) {
        val existe = estaEnCatalogoPublico(recetaId) != null
        if (!existe) return
        val previo = obtenerEstadoUsuario(actorKey, recetaId)
        val actualizado = previo?.copy(esFavorito = esFavorito, enFavoritos = esFavorito)
            ?: RecetaEstadoUsuarioEntity(
                actorKey = actorKey,
                recetaId = recetaId,
                esPropia = false,
                esFavorito = esFavorito,
                leDiLike = false,
                favorita = false,
                enMisRecetas = false,
                enFavoritos = esFavorito,
            )
        upsertEstado(actualizado)
    }
}
