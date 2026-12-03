package com.perezgomez.recetario.features.recetas.domain.usecases

import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.features.recetas.domain.repositories.RecetaRepository
import javax.inject.Inject

/** Refresca el detalle de una receta desde la API y actualiza su registro local en Room. */
class RefrescarDetalleRecetaUseCase @Inject constructor(
    private val recetaRepository: RecetaRepository,
) {
    suspend operator fun invoke(recetaId: String): Result<Receta> = recetaRepository.obtener(recetaId)
}
