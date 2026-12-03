package com.perezgomez.recetario.core.hardware.storage.domain

/**
 * Contrato de dominio para gestionar archivos temporales de fotografías
 * en el almacenamiento local de caché del dispositivo.
 */
interface AlmacenTemporalFotos {

    /** Crea un archivo temporal y su URI segura (FileProvider) para la cámara del sistema. */
    fun crearDestinoCapturaCamara(): Result<CapturaFotoTemporal>

    /** Elimina de forma segura un archivo temporal dentro de la carpeta de caché autorizada. */
    fun eliminarArchivo(rutaArchivo: String)

    /**
     * Purga archivos temporales huérfanos con antigüedad mayor o igual a [antiguedadMaximaMs].
     * @return Cantidad de archivos eliminados.
     */
    fun limpiarTemporalesObsoletos(antiguedadMaximaMs: Long = ANTIGUEDAD_MAXIMA_DEFAULT_MS): Int

    companion object {
        const val ANTIGUEDAD_MAXIMA_DEFAULT_MS = 60L * 60L * 1000L // 1 hora
    }
}
