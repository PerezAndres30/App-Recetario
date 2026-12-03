package com.perezgomez.recetario.features.auth.domain.usecases

import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import javax.inject.Inject

/** Caso de uso de dominio para cerrar la sesión local actual. */
class CerrarSesionUseCase @Inject constructor(
    private val authRepository: AuthRepository,
) {
    operator fun invoke() = authRepository.cerrarSesion()
}
