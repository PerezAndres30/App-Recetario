package com.perezgomez.recetario.features.follow.domain.usecases

import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import com.perezgomez.recetario.features.follow.domain.entities.CocineroSeguido
import com.perezgomez.recetario.features.follow.domain.repositories.FollowRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Observa reactivamente desde Room los cocineros seguidos por el usuario autenticado. */
class ObservarSeguidosUseCase @Inject constructor(
    private val followRepository: FollowRepository,
    private val authRepository: AuthRepository,
) {
    operator fun invoke(): Flow<List<CocineroSeguido>> {
        if (!authRepository.haySesion() || authRepository.usuarioActual()?.rol?.puedeSeguirCocineros != true) {
            return flowOf(emptyList())
        }
        return followRepository.observarSeguidos()
    }
}
