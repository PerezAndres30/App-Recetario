package com.perezgomez.recetario.core.hardware.voz.domain

import kotlinx.coroutines.flow.StateFlow

/**
 * Abstracción de reconocimiento de voz para controlar la lectura de pasos
 * sin acoplar la capa de dominio/presentación a `android.speech.SpeechRecognizer`.
 */
interface ReconocedorVozEngine {
    val estado: StateFlow<EstadoVoz>

    fun esDisponible(): Boolean

    fun setOnComandoListener(listener: ((ComandoVoz) -> Unit)?)

    fun iniciarEscucha()

    fun detenerEscucha()

    fun registrarPermisoDenegado(permanente: Boolean)

    fun limpiarError()

    fun liberar()
}
