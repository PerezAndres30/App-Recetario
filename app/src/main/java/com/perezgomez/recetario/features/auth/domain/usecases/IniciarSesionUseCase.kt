package com.perezgomez.recetario.features.auth.domain.usecases

import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import javax.inject.Inject

/** Caso de uso de dominio para iniciar sesión sin alterar el mecanismo de autenticación existente. */
class IniciarSesionUseCase @Inject constructor(
    private val authRepository: AuthRepository,
) {
    suspend operator fun invoke(correo: String, password: String): Result<Usuario> =
        authRepository.iniciarSesion(correo, password)
}
