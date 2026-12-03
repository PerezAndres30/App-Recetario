package com.perezgomez.recetario.features.follow.domain.usecases

import com.perezgomez.recetario.core.domain.error.AppException
import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import com.perezgomez.recetario.features.follow.domain.entities.EstadoSeguimiento
import com.perezgomez.recetario.features.follow.domain.repositories.FollowRepository
import javax.inject.Inject

/**
 * Valida las reglas de negocio antes de seguir a un cocinero:
 * - Requiere sesión autenticada (rol Cocinero).
 * - Exige un identificador válido de autor.
 * - Impide que un usuario pueda seguirse a sí mismo.
 */
class SeguirCocineroUseCase @Inject constructor(
    private val followRepository: FollowRepository,
    private val authRepository: AuthRepository,
) {
    suspend operator fun invoke(
        cocineroId: String,
        esRecetaPropia: Boolean = false,
    ): Result<EstadoSeguimiento> {
        if (!authRepository.haySesion()) {
            return Result.failure(AppException("Inicia sesión para seguir a otros cocineros."))
        }
        if (cocineroId.isBlank()) {
            return Result.failure(AppException("No se encontró la información del autor de esta receta."))
        }
        val usuarioActualId = authRepository.usuarioActual()?.id
        if (esRecetaPropia || usuarioActualId == cocineroId) {
            return Result.failure(AppException("No puedes seguirte a ti mismo."))
        }
        return followRepository.seguir(cocineroId)
    }
}
