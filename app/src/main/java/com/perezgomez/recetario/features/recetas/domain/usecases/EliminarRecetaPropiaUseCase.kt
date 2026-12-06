package com.perezgomez.recetario.features.recetas.domain.usecases

import com.perezgomez.recetario.core.domain.error.AppException
import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import com.perezgomez.recetario.features.recetas.domain.repositories.RecetaRepository
import javax.inject.Inject

/**
 * Verifica que exista una sesión activa y que la receta pertenezca al usuario autenticado
 * según el indicador [Receta.esPropia] emitido por el backend antes de delegar la eliminación.
 */
class EliminarRecetaPropiaUseCase @Inject constructor(
    private val recetaRepository: RecetaRepository,
    private val authRepository: AuthRepository,
) {
    suspend operator fun invoke(recetaId: String, esPropia: Boolean): Result<Unit> {
        if (!authRepository.haySesion()) {
            return Result.failure(AppException("Debes iniciar sesión para eliminar recetas."))
        }
        if (authRepository.usuarioActual()?.rol?.puedeGestionarRecetas != true) {
            return Result.failure(AppException("Tu rol actual no permite eliminar recetas."))
        }
        if (!esPropia) {
            return Result.failure(AppException("Solo puedes eliminar recetas creadas por ti."))
        }
        return recetaRepository.eliminar(recetaId)
    }
}
