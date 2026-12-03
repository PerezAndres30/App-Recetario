package com.perezgomez.recetario.core.hardware.storage.domain

import javax.inject.Inject

/** Caso de uso de dominio para depurar archivos temporales de fotografías huérfanos. */
class LimpiarTemporalesFotosUseCase @Inject constructor(
    private val almacenTemporalFotos: AlmacenTemporalFotos,
) {
    operator fun invoke(
        antiguedadMaximaMs: Long = AlmacenTemporalFotos.ANTIGUEDAD_MAXIMA_DEFAULT_MS,
    ): Int = almacenTemporalFotos.limpiarTemporalesObsoletos(antiguedadMaximaMs)
}
