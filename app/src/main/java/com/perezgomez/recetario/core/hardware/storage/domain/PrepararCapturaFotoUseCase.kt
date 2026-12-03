package com.perezgomez.recetario.core.hardware.storage.domain

import javax.inject.Inject

/** Caso de uso de dominio para preparar el archivo local temporal antes de invocar la cámara. */
class PrepararCapturaFotoUseCase @Inject constructor(
    private val almacenTemporalFotos: AlmacenTemporalFotos,
) {
    operator fun invoke(): Result<CapturaFotoTemporal> =
        almacenTemporalFotos.crearDestinoCapturaCamara()
}
