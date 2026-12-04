package com.perezgomez.recetario.core.hardware.voz.domain.usecase

import com.perezgomez.recetario.core.hardware.voz.domain.ComandoVoz
import com.perezgomez.recetario.core.hardware.voz.domain.ReconocedorVozEngine
import javax.inject.Inject

/** Controla el ciclo de escucha, permisos y liberación de recursos del micrófono (SpeechRecognizer). */
class ControlarReconocimientoVozUseCase @Inject constructor(
    private val reconocedorVozEngine: ReconocedorVozEngine,
) {
    fun esDisponible(): Boolean = reconocedorVozEngine.esDisponible()

    fun registrarListener(listener: ((ComandoVoz) -> Unit)?) =
        reconocedorVozEngine.setOnComandoListener(listener)

    fun iniciarEscucha() = reconocedorVozEngine.iniciarEscucha()

    fun detenerEscucha() = reconocedorVozEngine.detenerEscucha()

    fun registrarPermisoDenegado(permanente: Boolean) =
        reconocedorVozEngine.registrarPermisoDenegado(permanente)

    fun limpiarError() = reconocedorVozEngine.limpiarError()

    fun liberar() {
        reconocedorVozEngine.setOnComandoListener(null)
        reconocedorVozEngine.liberar()
    }
}
