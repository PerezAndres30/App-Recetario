package com.perezgomez.recetario.core.hardware.storage.domain

/**
 * Representa un archivo temporal en el almacenamiento local de la app listo
 * para recibir una fotografía capturada por la cámara del dispositivo.
 */
data class CapturaFotoTemporal(
    val uri: String,
    val rutaArchivo: String,
)
