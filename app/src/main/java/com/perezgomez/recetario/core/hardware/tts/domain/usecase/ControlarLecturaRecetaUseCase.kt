package com.perezgomez.recetario.core.hardware.tts.domain.usecase

import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.features.recetas.domain.tts.RecetaTtsService
import javax.inject.Inject

/** Orquesta las acciones de lectura en voz alta paso a paso y la liberación de recursos TTS. */
class ControlarLecturaRecetaUseCase @Inject constructor(
    private val recetaTtsService: RecetaTtsService,
) {
    fun reproducir(receta: Receta) = recetaTtsService.reproducir(receta)

    fun continuar() = recetaTtsService.continuar()

    fun repetir() = recetaTtsService.repetir()

    fun detener() = recetaTtsService.detener()

    fun liberar() = recetaTtsService.liberar()
}
