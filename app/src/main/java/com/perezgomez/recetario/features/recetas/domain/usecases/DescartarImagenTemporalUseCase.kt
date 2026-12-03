package com.perezgomez.recetario.features.recetas.domain.usecases

import com.perezgomez.recetario.features.recetas.domain.imagen.ProcesadorImagen
import javax.inject.Inject

/** Caso de uso de dominio para descartar un archivo temporal de fotografía procesada. */
class DescartarImagenTemporalUseCase @Inject constructor(
    private val procesadorImagen: ProcesadorImagen,
) {
    operator fun invoke(ruta: String) {
        if (ruta.isNotBlank()) {
            procesadorImagen.descartar(ruta)
        }
    }
}
