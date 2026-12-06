package com.perezgomez.recetario.features.follow.domain.usecases

import com.perezgomez.recetario.core.domain.error.AppException
import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import com.perezgomez.recetario.features.follow.domain.entities.CocineroSeguido
import com.perezgomez.recetario.features.follow.domain.repositories.FollowRepository
import javax.inject.Inject

/**
 * Sincroniza el listado completo de cocineros seguidos (`GET /seguidos`) en Room.
 */
class SincronizarSeguidosUseCase @Inject constructor(
    private val followRepository: FollowRepository,
    private val authRepository: AuthRepository,
) {
    suspend operator fun invoke(): Result<List<CocineroSeguido>> {
        if (!authRepository.haySesion() || authRepository.usuarioActual()?.rol?.puedeSeguirCocineros != true) {
            return Result.failure(AppException("Inicia sesión para consultar tus cocineros seguidos."))
        }
        return followRepository.sincronizarSeguidos()
    }
}
