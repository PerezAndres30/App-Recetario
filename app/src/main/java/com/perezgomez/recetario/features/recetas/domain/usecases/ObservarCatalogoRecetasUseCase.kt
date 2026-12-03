package com.perezgomez.recetario.features.recetas.domain.usecases

import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.features.recetas.domain.repositories.RecetaRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/** Observa de forma reactiva el catálogo público almacenado en la caché local Room. */
class ObservarCatalogoRecetasUseCase @Inject constructor(
    private val recetaRepository: RecetaRepository,
) {
    operator fun invoke(): Flow<List<Receta>> = recetaRepository.observarCatalogo()
}
