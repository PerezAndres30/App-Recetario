package com.perezgomez.recetario.core.hardware.voz.data

import com.perezgomez.recetario.core.hardware.voz.domain.ComandoVoz
import com.perezgomez.recetario.core.hardware.voz.domain.EstadoVoz
import com.perezgomez.recetario.core.hardware.voz.domain.ReconocedorVozEngine
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.StateFlow

/**
 * Repositorio de reconocimiento de voz que coordina el DataSource [AndroidSpeechRecognizerEngine]
 * y expone el contrato de dominio [ReconocedorVozEngine].
 */
@Singleton
class ReconocedorVozRepositoryImpl @Inject constructor(
    private val dataSource: AndroidSpeechRecognizerEngine,
) : ReconocedorVozEngine {

    override val estado: StateFlow<EstadoVoz> = dataSource.estado

    override fun esDisponible(): Boolean = dataSource.esDisponible()

    override fun setOnComandoListener(listener: ((ComandoVoz) -> Unit)?) =
        dataSource.setOnComandoListener(listener)

    override fun iniciarEscucha() = dataSource.iniciarEscucha()

    override fun detenerEscucha() = dataSource.detenerEscucha()

    override fun registrarPermisoDenegado(permanente: Boolean) =
        dataSource.registrarPermisoDenegado(permanente)

    override fun limpiarError() = dataSource.limpiarError()

    override fun liberar() = dataSource.liberar()
}
