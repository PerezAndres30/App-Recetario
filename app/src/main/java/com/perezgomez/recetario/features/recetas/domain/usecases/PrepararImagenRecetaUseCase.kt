package com.perezgomez.recetario.features.recetas.domain.usecases

import com.perezgomez.recetario.core.domain.error.AppException
import com.perezgomez.recetario.features.recetas.domain.imagen.ImagenLista
import com.perezgomez.recetario.features.recetas.domain.imagen.ProcesadorImagen
import javax.inject.Inject

/** Caso de uso de dominio para validar y comprimir una fotografía de receta desde cámara o galería. */
class PrepararImagenRecetaUseCase @Inject constructor(
    private val procesadorImagen: ProcesadorImagen,
) {
    suspend operator fun invoke(origen: String): Result<ImagenLista> {
        if (origen.isBlank()) {
            return Result.failure(AppException("No se seleccionó ninguna imagen válida."))
        }
        return procesadorImagen.preparar(origen)
    }
}
