package com.perezgomez.recetario.features.auth.domain.usecases

import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import javax.inject.Inject

/** Caso de uso de dominio para registrar una nueva cuenta de Cocinero. */
class RegistrarUsuarioUseCase @Inject constructor(
    private val authRepository: AuthRepository,
) {
    suspend operator fun invoke(nombre: String, correo: String, password: String): Result<Usuario> =
        authRepository.registrar(nombre, correo, password)
}
