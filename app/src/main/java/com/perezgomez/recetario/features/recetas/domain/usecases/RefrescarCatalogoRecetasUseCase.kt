package com.perezgomez.recetario.features.recetas.domain.usecases

import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.features.recetas.domain.repositories.RecetaRepository
import javax.inject.Inject

/** Sincroniza el catálogo público desde la API y persiste el resultado en Room. */
class RefrescarCatalogoRecetasUseCase @Inject constructor(
    private val recetaRepository: RecetaRepository,
) {
    suspend operator fun invoke(): Result<List<Receta>> = recetaRepository.listar(soloMias = false)
}
