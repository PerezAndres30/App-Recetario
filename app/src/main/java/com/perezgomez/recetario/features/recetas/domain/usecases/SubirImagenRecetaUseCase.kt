package com.perezgomez.recetario.features.recetas.domain.usecases

import com.perezgomez.recetario.features.recetas.domain.entities.ImagenSubida
import com.perezgomez.recetario.features.recetas.domain.repositories.ImagenRepository
import javax.inject.Inject

/** Caso de uso de dominio para subir la fotografía procesada de una receta al servicio de imágenes. */
class SubirImagenRecetaUseCase @Inject constructor(
    private val imagenRepository: ImagenRepository,
) {
    suspend operator fun invoke(recetaId: String, rutaArchivo: String): Result<ImagenSubida> =
        imagenRepository.subir(recetaId, rutaArchivo)
}
