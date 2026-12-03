package com.perezgomez.recetario.core.hardware.voz.domain

import androidx.compose.runtime.Immutable

/** Estado observable del reconocimiento de voz para cocina guiada. */
@Immutable
data class EstadoVoz(
    val disponible: Boolean = false,
    val escuchando: Boolean = false,
    val ultimoComando: ComandoVoz? = null,
    val ultimoTexto: String? = null,
    val error: String? = null,
    val permisoDenegado: Boolean = false,
    val requiereAjustes: Boolean = false,
)
