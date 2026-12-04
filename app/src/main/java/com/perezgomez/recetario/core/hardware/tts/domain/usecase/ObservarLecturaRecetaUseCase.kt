package com.perezgomez.recetario.core.hardware.tts.domain.usecase

import com.perezgomez.recetario.features.recetas.domain.tts.EstadoLectura
import com.perezgomez.recetario.features.recetas.domain.tts.RecetaTtsService
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

/** Expone de forma reactiva el estado de lectura por voz (TTS) para la capa de presentación. */
class ObservarLecturaRecetaUseCase @Inject constructor(
    private val recetaTtsService: RecetaTtsService,
) {
    operator fun invoke(): StateFlow<EstadoLectura> = recetaTtsService.estado
}
