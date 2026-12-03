package com.perezgomez.recetario.features.auth.domain.usecases

import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import javax.inject.Inject

/** Consulta `GET /users/me` para actualizar perfil y rol del usuario autenticado. */
class SincronizarPerfilUseCase @Inject constructor(
    private val authRepository: AuthRepository,
) {
    suspend operator fun invoke(): Result<Usuario> = authRepository.sincronizarPerfil()
}
