package com.perezgomez.recetario.core.domain.usecase

import com.perezgomez.recetario.core.network.ObservadorConectividad
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Expone el estado actual de red y los eventos de reconexión sin acoplar ViewModels a infraestructura. */
class ObservarConectividadUseCase @Inject constructor(
    private val observadorConectividad: ObservadorConectividad,
) {
    val estaConectado: StateFlow<Boolean>
        get() = observadorConectividad.estaConectado

    val reconexion: Flow<Unit>
        get() = observadorConectividad.reconexion
}
