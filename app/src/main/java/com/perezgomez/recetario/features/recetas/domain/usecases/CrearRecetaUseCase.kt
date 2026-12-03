package com.perezgomez.recetario.features.recetas.domain.usecases

import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.features.recetas.domain.repositories.RecetaRepository
import javax.inject.Inject

/** Caso de uso de dominio para crear una nueva receta propia en el servidor y actualizar la caché Room. */
class CrearRecetaUseCase @Inject constructor(
    private val recetaRepository: RecetaRepository,
) {
    suspend operator fun invoke(receta: Receta): Result<Receta> = recetaRepository.crear(receta)
}
