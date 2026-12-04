package com.perezgomez.recetario.core.hardware.vibracion.domain.usecase

import com.perezgomez.recetario.core.hardware.vibracion.domain.VibradorEngine
import javax.inject.Inject

/** Orquesta las alertas hápticas del temporizador de cocina y su cancelación al salir de la pantalla. */
class ControlarVibracionUseCase @Inject constructor(
    private val vibradorEngine: VibradorEngine,
) {
    fun tieneVibrador(): Boolean = vibradorEngine.tieneVibrador()

    fun vibrarAlertaTemporizador() = vibradorEngine.vibrarAlertaTemporizador()

    fun cancelar() = vibradorEngine.cancelar()
}
