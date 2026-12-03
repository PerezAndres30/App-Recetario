package com.perezgomez.recetario.features.follow.domain.usecases

import com.perezgomez.recetario.core.domain.error.AppException
import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import com.perezgomez.recetario.features.follow.domain.entities.EstadoSeguimiento
import com.perezgomez.recetario.features.follow.domain.repositories.FollowRepository
import javax.inject.Inject

/**
 * Valida las reglas de negocio antes de dejar de seguir a un cocinero:
 * - Requiere sesión autenticada.
 * - Exige identificador válido y evita operar sobre el propio usuario.
 */
class DejarDeSeguirCocineroUseCase @Inject constructor(
    private val followRepository: FollowRepository,
    private val authRepository: AuthRepository,
) {
    suspend operator fun invoke(
        cocineroId: String,
        esRecetaPropia: Boolean = false,
    ): Result<EstadoSeguimiento> {
        val usuarioActual = authRepository.usuarioActual()
        if (!authRepository.haySesion() || usuarioActual?.rol?.puedeSeguirCocineros != true) {
            return Result.failure(AppException("Inicia sesión para gestionar a quién sigues."))
        }
        if (cocineroId.isBlank()) {
            return Result.failure(AppException("No se encontró la información del autor de esta receta."))
        }
        if (esRecetaPropia || usuarioActual.id == cocineroId) {
            return Result.failure(AppException("No puedes dejar de seguirte a ti mismo."))
        }
        return followRepository.dejarDeSeguir(cocineroId)
    }
}
