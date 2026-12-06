package com.perezgomez.recetario.features.follow.domain.usecases

import com.perezgomez.recetario.core.domain.error.AppException
import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import com.perezgomez.recetario.features.follow.domain.entities.EstadoSeguimiento
import com.perezgomez.recetario.features.follow.domain.repositories.FollowRepository
import javax.inject.Inject

/**
 * Consulta `GET /cocineros/{autorId}/seguimiento` y actualiza la caché Room del usuario actual.
 */
class RefrescarEstadoSeguimientoUseCase @Inject constructor(
    private val followRepository: FollowRepository,
    private val authRepository: AuthRepository,
) {
    suspend operator fun invoke(cocineroId: String): Result<EstadoSeguimiento> {
        val usuarioActual = authRepository.usuarioActual()
        if (!authRepository.haySesion() || usuarioActual?.rol?.puedeSeguirCocineros != true) {
            return Result.failure(AppException("Inicia sesión para consultar el seguimiento de cocineros."))
        }
        val limpio = cocineroId.trim()
        if (limpio.isBlank()) {
            return Result.failure(AppException("No se encontró la información del autor de esta receta."))
        }
        if (usuarioActual.id == limpio) {
            return Result.success(EstadoSeguimiento(cocineroId = limpio, siguiendo = false, esSimulado = false))
        }
        return followRepository.refrescarEstadoSeguimiento(limpio)
    }
}
