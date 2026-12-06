package com.perezgomez.recetario.core.hardware.tts.data

import com.perezgomez.recetario.core.hardware.tts.domain.TtsEngine
import com.perezgomez.recetario.core.hardware.tts.domain.TtsEventListener
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repositorio de infraestructura TTS que delega en [AndroidTtsEngine] como DataSource nativo
 * de Android y expone el contrato de dominio [TtsEngine].
 */
@Singleton
class TtsRepositoryImpl @Inject constructor(
    private val dataSource: AndroidTtsEngine,
) : TtsEngine {

    override fun setListener(listener: TtsEventListener?) = dataSource.setListener(listener)

    override fun hablar(texto: String, utteranceId: String) = dataSource.hablar(texto, utteranceId)

    override fun detener() = dataSource.detener()

    override fun liberar() = dataSource.liberar()
}
