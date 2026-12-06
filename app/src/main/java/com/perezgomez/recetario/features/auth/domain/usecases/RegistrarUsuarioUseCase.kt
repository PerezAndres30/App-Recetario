package com.perezgomez.recetario.features.auth.domain.usecases

import com.perezgomez.recetario.features.auth.domain.entities.RolUsuario
import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import javax.inject.Inject

/** Caso de uso de dominio para registrar una nueva cuenta con rol explícito (`EXPLORADOR` o `COCINERO`). */
class RegistrarUsuarioUseCase @Inject constructor(
    private val authRepository: AuthRepository,
) {
    suspend operator fun invoke(
        nombre: String,
        correo: String,
        password: String,
        rol: RolUsuario,
    ): Result<Usuario> = authRepository.registrar(nombre, correo, password, rol)
}
