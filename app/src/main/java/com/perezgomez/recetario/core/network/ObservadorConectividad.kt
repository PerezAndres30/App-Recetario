package com.perezgomez.recetario.core.network

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Abstracción de dominio/red para observar el estado de conectividad del dispositivo
 * y disparar la actualización automática de la caché Room al recuperar internet.
 */
interface ObservadorConectividad {
    /** Indica si actualmente existe una red con capacidad de internet. */
    val estaConectado: StateFlow<Boolean>

    /** Emite cada vez que el dispositivo pasa de sin conexión a conectado. */
    val reconexion: Flow<Unit>
}
