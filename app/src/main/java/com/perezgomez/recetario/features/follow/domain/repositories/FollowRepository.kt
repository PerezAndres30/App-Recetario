package com.perezgomez.recetario.features.follow.domain.repositories

import com.perezgomez.recetario.features.follow.domain.entities.EstadoSeguimiento
import kotlinx.coroutines.flow.Flow

/**
 * Contrato de dominio para gestionar el seguimiento de cocineros (Follow / Unfollow).
 *
 * Desacopla la capa de dominio y presentación de la fuente de datos concreta:
 * actualmente se implementa con un repositorio simulado y se sustituirá sin romper
 * casos de uso ni ViewModels cuando el backend publique los endpoints oficiales.
 */
interface FollowRepository {

    /** Observa reactivamente el estado de seguimiento del usuario actual hacia [cocineroId]. */
    fun observarEstadoSeguimiento(cocineroId: String): Flow<EstadoSeguimiento>

    /** Registra el seguimiento del usuario actual hacia [cocineroId]. */
    suspend fun seguir(cocineroId: String): Result<EstadoSeguimiento>

    /** Elimina el seguimiento del usuario actual hacia [cocineroId]. */
    suspend fun dejarDeSeguir(cocineroId: String): Result<EstadoSeguimiento>
}
