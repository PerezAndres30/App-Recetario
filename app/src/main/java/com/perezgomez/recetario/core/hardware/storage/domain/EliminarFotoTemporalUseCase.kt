package com.perezgomez.recetario.core.hardware.storage.domain

import javax.inject.Inject

/** Caso de uso de dominio para eliminar un archivo temporal específico de captura de cámara. */
class EliminarFotoTemporalUseCase @Inject constructor(
    private val almacenTemporalFotos: AlmacenTemporalFotos,
) {
    operator fun invoke(rutaArchivo: String) {
        if (rutaArchivo.isNotBlank()) {
            almacenTemporalFotos.eliminarArchivo(rutaArchivo)
        }
    }
}
