package com.perezgomez.recetario.core.hardware.vibracion.domain

/**
 * Abstracción de vibración para alertas de temporizador de cocina.
 * Permite comprobar disponibilidad en el dispositivo y aislar pruebas unitarias.
 */
interface VibradorEngine {
    fun tieneVibrador(): Boolean

    fun vibrarAlertaTemporizador()

    fun cancelar()
}
