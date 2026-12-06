package com.perezgomez.recetario.core.hardware.vibracion.data

import com.perezgomez.recetario.core.hardware.vibracion.domain.VibradorEngine
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repositorio de vibración que delega en el DataSource nativo [AndroidVibradorEngine]
 * y expone el contrato de dominio [VibradorEngine].
 */
@Singleton
class VibradorRepositoryImpl @Inject constructor(
    private val dataSource: AndroidVibradorEngine,
) : VibradorEngine {

    override fun tieneVibrador(): Boolean = dataSource.tieneVibrador()

    override fun vibrarAlertaTemporizador() = dataSource.vibrarAlertaTemporizador()

    override fun cancelar() = dataSource.cancelar()
}
