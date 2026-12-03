package com.perezgomez.recetario.features.recetas.domain.usecases

import com.perezgomez.recetario.features.recetas.domain.entities.ResultadoLike
import com.perezgomez.recetario.features.recetas.domain.repositories.RecetaRepository
import javax.inject.Inject

/**
 * Alterna el estado de "Me gusta" en una receta (permitido tanto para Visitante como para Cocinero).
 * Actualiza Room únicamente tras confirmación exitosa de la API.
 */
class AlternarLikeRecetaUseCase @Inject constructor(
    private val recetaRepository: RecetaRepository,
) {
    suspend operator fun invoke(recetaId: String, darLike: Boolean): Result<ResultadoLike> =
        if (darLike) recetaRepository.darLike(recetaId) else recetaRepository.quitarLike(recetaId)
}
