package com.perezgomez.recetario.features.follow.domain.usecases

import com.perezgomez.recetario.core.domain.error.AppException
import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import com.perezgomez.recetario.features.follow.domain.entities.EstadoSeguimiento
import com.perezgomez.recetario.features.follow.domain.repositories.FollowRepository
import javax.inject.Inject

/**
 * Valida las reglas de negocio antes de seguir a un cocinero:
 * - Requiere sesión autenticada con rol `EXPLORADOR` o `COCINERO` (visitantes excluidos).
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
        val usuarioActual = authRepository.usuarioActual()
        if (!authRepository.haySesion() || usuarioActual?.rol?.puedeSeguirCocineros != true) {
            return Result.failure(AppException("Inicia sesión para seguir a otros cocineros."))
        }
        if (cocineroId.isBlank()) {
            return Result.failure(AppException("No se encontró la información del autor de esta receta."))
        }
        if (esRecetaPropia || usuarioActual.id == cocineroId) {
            return Result.failure(AppException("No puedes seguirte a ti mismo."))
        }
        return followRepository.seguir(cocineroId)
    }
}
