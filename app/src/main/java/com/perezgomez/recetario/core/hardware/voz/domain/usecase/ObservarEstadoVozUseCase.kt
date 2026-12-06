package com.perezgomez.recetario.core.hardware.voz.domain.usecase

import com.perezgomez.recetario.core.hardware.voz.domain.EstadoVoz
import com.perezgomez.recetario.core.hardware.voz.domain.ReconocedorVozEngine
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

/** Expone el estado reactivo del reconocimiento de voz para la capa de presentación. */
class ObservarEstadoVozUseCase @Inject constructor(
    private val reconocedorVozEngine: ReconocedorVozEngine,
) {
    operator fun invoke(): StateFlow<EstadoVoz> = reconocedorVozEngine.estado
}
