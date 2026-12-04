package com.perezgomez.recetario.features.recetas.presentation.screens

import androidx.compose.runtime.Immutable
import com.perezgomez.recetario.core.hardware.voz.domain.ComandoVoz
import com.perezgomez.recetario.core.hardware.voz.domain.EstadoVoz
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.features.recetas.domain.tts.EstadoLectura

@Immutable
sealed interface DetalleContenido {
    data object Cargando : DetalleContenido
    data class Listo(val receta: Receta) : DetalleContenido
    data class Error(val mensaje: String) : DetalleContenido
}

@Immutable
data class FollowUiState(
    val cocineroId: String? = null,
    val nombreAutor: String? = null,
    val siguiendo: Boolean = false,
    val cargando: Boolean = false,
    val esSimulado: Boolean = false,
    val puedeSeguir: Boolean = false,
    val error: String? = null,
) {
    val mostrarSeccionAutor: Boolean
        get() = !nombreAutor.isNullOrBlank() || !cocineroId.isNullOrBlank()
}

@Immutable
data class TemporizadorUiState(
    val duracionTotalSegundos: Int = 0,
    val segundosRestantes: Int = 0,
    val corriendo: Boolean = false,
    val finalizado: Boolean = false,
    val vibradorDisponible: Boolean = false,
)

@Immutable
data class VozUiState(
    val disponible: Boolean = false,
    val escuchando: Boolean = false,
    val ultimoComando: ComandoVoz? = null,
    val ultimoTexto: String? = null,
    val error: String? = null,
    val permisoDenegado: Boolean = false,
    val requiereAjustes: Boolean = false,
)

fun EstadoVoz.toUiState(): VozUiState = VozUiState(
    disponible = disponible,
    escuchando = escuchando,
    ultimoComando = ultimoComando,
    ultimoTexto = ultimoTexto,
    error = error,
    permisoDenegado = permisoDenegado,
    requiereAjustes = requiereAjustes,
)

@Immutable
data class DetalleUiState(
    val contenido: DetalleContenido = DetalleContenido.Cargando,
    val estaAutenticado: Boolean = false,
    val esPropietarioVerificado: Boolean = false,
    val actualizando: Boolean = false,
    val sinConexion: Boolean = false,
    val procesandoLike: Boolean = false,
    val procesandoFavorito: Boolean = false,
    val followState: FollowUiState = FollowUiState(),
    val confirmandoEliminar: Boolean = false,
    val eliminando: Boolean = false,
    val eliminada: Boolean = false,
    val sesionExpirada: Boolean = false,
    val mensaje: String? = null,
    val ttsState: EstadoLectura = EstadoLectura(),
    val vozState: VozUiState = VozUiState(),
    val temporizadorState: TemporizadorUiState = TemporizadorUiState(),
)
