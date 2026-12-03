package com.perezgomez.recetario.core.hardware.voz.domain

import java.text.Normalizer

/** Comandos de voz soportados durante la cocina guiada. */
enum class ComandoVoz {
    CONTINUAR,
    REPETIR,
}

/** Interpreta transcripciones de voz en comandos de cocina guiada. */
object ComandoVozParser {

    fun parsear(texto: String): ComandoVoz? {
        val normalizado = normalizar(texto)
        if (normalizado.isBlank()) return null

        val tokens = normalizado.split(Regex("\\s+"))
        return when {
            tokens.any { it in PALABRAS_CONTINUAR } -> ComandoVoz.CONTINUAR
            tokens.any { it in PALABRAS_REPETIR } -> ComandoVoz.REPETIR
            else -> null
        }
    }

    private fun normalizar(texto: String): String {
        val sinAcentos = Normalizer.normalize(texto.trim().lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return sinAcentos.replace(Regex("[^a-z0-9\\s]"), " ")
    }

    private val PALABRAS_CONTINUAR = setOf("continuar", "continua", "siguiente", "avanzar", "avanza", "adelante")
    private val PALABRAS_REPETIR = setOf("repetir", "repite", "otra", "nuevo")
}
