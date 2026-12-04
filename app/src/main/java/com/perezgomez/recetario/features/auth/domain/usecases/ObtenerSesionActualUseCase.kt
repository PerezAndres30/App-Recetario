package com.perezgomez.recetario.features.auth.domain.usecases

import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import javax.inject.Inject

/** Instantánea inmutable de la sesión local actual. */
data class SesionActual(
    val autenticado: Boolean,
    val usuario: Usuario?,
) {
    val claveActor: String
        get() = if (autenticado) "USER#${usuario?.id.orEmpty()}" else "ANON"

    val puedeGestionarRecetas: Boolean
        get() = autenticado && usuario?.rol?.puedeGestionarRecetas == true
}

/** Caso de uso de dominio para consultar la sesión actual sin acoplar ViewModels a [AuthRepository]. */
class ObtenerSesionActualUseCase @Inject constructor(
    private val authRepository: AuthRepository,
) {
    operator fun invoke(): SesionActual {
        val autenticado = authRepository.haySesion()
        return SesionActual(
            autenticado = autenticado,
            usuario = if (autenticado) authRepository.usuarioActual() else null,
        )
    }
}
