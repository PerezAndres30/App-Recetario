package com.perezgomez.recetario.features.recetas.domain.usecases

import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.features.recetas.domain.repositories.RecetaRepository
import javax.inject.Inject

/** Caso de uso de dominio para obtener una receta por identificador para visualización o edición. */
class ObtenerRecetaUseCase @Inject constructor(
    private val recetaRepository: RecetaRepository,
) {
    suspend operator fun invoke(id: String): Result<Receta> = recetaRepository.obtener(id)
}
