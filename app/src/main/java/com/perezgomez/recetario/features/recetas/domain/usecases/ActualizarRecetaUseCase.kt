package com.perezgomez.recetario.features.recetas.domain.usecases

import com.perezgomez.recetario.features.recetas.domain.entities.CambioImagen
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.features.recetas.domain.repositories.RecetaRepository
import javax.inject.Inject

/** Caso de uso de dominio para actualizar una receta existente y su fotografía asociada. */
class ActualizarRecetaUseCase @Inject constructor(
    private val recetaRepository: RecetaRepository,
) {
    suspend operator fun invoke(receta: Receta, imagen: CambioImagen): Result<Receta> =
        recetaRepository.actualizar(receta, imagen)
}
