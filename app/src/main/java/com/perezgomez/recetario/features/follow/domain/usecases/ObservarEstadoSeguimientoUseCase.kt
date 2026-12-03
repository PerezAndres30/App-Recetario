package com.perezgomez.recetario.features.follow.domain.usecases

import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import com.perezgomez.recetario.features.follow.domain.entities.EstadoSeguimiento
import com.perezgomez.recetario.features.follow.domain.repositories.FollowRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Observa reactivamente si el cocinero autenticado sigue al autor [cocineroId].
 * Si no existe sesión activa o el autor es el mismo usuario, emite [EstadoSeguimiento] con siguiendo = false.
 */
class ObservarEstadoSeguimientoUseCase @Inject constructor(
    private val followRepository: FollowRepository,
    private val authRepository: AuthRepository,
) {
    operator fun invoke(cocineroId: String): Flow<EstadoSeguimiento> {
        val usuarioActual = authRepository.usuarioActual()
        if (
            !authRepository.haySesion() ||
            usuarioActual?.rol?.puedeSeguirCocineros != true ||
            cocineroId.isBlank() ||
            usuarioActual.id == cocineroId
        ) {
            return flowOf(EstadoSeguimiento(cocineroId = cocineroId, siguiendo = false))
        }
        return followRepository.observarEstadoSeguimiento(cocineroId)
    }
}
