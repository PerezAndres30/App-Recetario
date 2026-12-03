package com.perezgomez.recetario.features.recetas.domain.usecases

import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.features.recetas.domain.repositories.RecetaRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/** Observa el detalle completo (ingredientes, cantidades y pasos) de una receta en Room. */
class ObservarDetalleRecetaUseCase @Inject constructor(
    private val recetaRepository: RecetaRepository,
) {
    operator fun invoke(recetaId: String): Flow<Receta?> = recetaRepository.observarReceta(recetaId)
}
