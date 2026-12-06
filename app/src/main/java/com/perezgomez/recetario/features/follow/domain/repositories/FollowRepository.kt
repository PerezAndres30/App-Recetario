package com.perezgomez.recetario.features.follow.domain.repositories

import com.perezgomez.recetario.features.follow.domain.entities.CocineroSeguido
import com.perezgomez.recetario.features.follow.domain.entities.EstadoSeguimiento
import kotlinx.coroutines.flow.Flow

/**
 * Contrato de dominio para gestionar el seguimiento de cocineros (Follow / Unfollow)
 * respaldado por caché local reactiva en Room y sincronización con los endpoints oficiales.
 */
interface FollowRepository {

    /** Observa reactivamente desde Room el estado de seguimiento hacia [cocineroId]. */
    fun observarEstadoSeguimiento(cocineroId: String): Flow<EstadoSeguimiento>

    /** Observa reactivamente desde Room el listado de cocineros seguidos por el usuario actual. */
    fun observarSeguidos(): Flow<List<CocineroSeguido>>

    /** Consulta en el servidor `GET /cocineros/{autorId}/seguimiento` y actualiza Room al confirmar. */
    suspend fun refrescarEstadoSeguimiento(cocineroId: String): Result<EstadoSeguimiento>

    /** Sincroniza `GET /seguidos` contra el servidor y actualiza la caché local en Room. */
    suspend fun sincronizarSeguidos(): Result<List<CocineroSeguido>>

    /** Registra en el servidor (`POST /cocineros/{autorId}/seguir`) y actualiza Room solo si confirma. */
    suspend fun seguir(cocineroId: String): Result<EstadoSeguimiento>

    /** Elimina en el servidor (`DELETE /cocineros/{autorId}/seguir`) y actualiza Room solo si confirma. */
    suspend fun dejarDeSeguir(cocineroId: String): Result<EstadoSeguimiento>
}
