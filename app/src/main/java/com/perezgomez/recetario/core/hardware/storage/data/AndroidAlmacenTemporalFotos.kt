package com.perezgomez.recetario.core.hardware.storage.data

import android.content.Context
import androidx.core.content.FileProvider
import com.perezgomez.recetario.core.domain.error.AppException
import com.perezgomez.recetario.core.hardware.storage.domain.AlmacenTemporalFotos
import com.perezgomez.recetario.core.hardware.storage.domain.CapturaFotoTemporal
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implementación Android de [AlmacenTemporalFotos] apoyada en `cacheDir/fotos` y `FileProvider`.
 * Restringe el borrado estrictamente al directorio temporal autorizado de la app.
 */
@Singleton
class AndroidAlmacenTemporalFotos @Inject constructor(
    @ApplicationContext private val context: Context,
) : AlmacenTemporalFotos {

    private fun carpetaFotos(): File = File(context.cacheDir, CARPETA_FOTOS).apply { mkdirs() }

    override fun crearDestinoCapturaCamara(): Result<CapturaFotoTemporal> = runCatching {
        val carpeta = carpetaFotos()
        val archivo = File(carpeta, "camara-${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            archivo,
        )
        CapturaFotoTemporal(
            uri = uri.toString(),
            rutaArchivo = archivo.absolutePath,
        )
    }.fold(
        onSuccess = { Result.success(it) },
        onFailure = {
            Result.failure(
                AppException("No se pudo preparar el archivo local para la cámara en este dispositivo."),
            )
        },
    )

    override fun eliminarArchivo(rutaArchivo: String) {
        if (rutaArchivo.isBlank()) return
        runCatching {
            val base = carpetaFotos().canonicalFile
            val objetivo = File(rutaArchivo).canonicalFile
            if (objetivo.path.startsWith(base.path) && objetivo.exists() && objetivo.isFile) {
                objetivo.delete()
            }
        }
    }

    override fun limpiarTemporalesObsoletos(antiguedadMaximaMs: Long): Int {
        return runCatching {
            val carpeta = File(context.cacheDir, CARPETA_FOTOS)
            if (!carpeta.exists() || !carpeta.isDirectory) return 0
            val limite = System.currentTimeMillis() - antiguedadMaximaMs.coerceAtLeast(0L)
            var eliminados = 0
            carpeta.listFiles()?.forEach { archivo ->
                if (archivo.isFile && archivo.lastModified() <= limite) {
                    if (archivo.delete()) eliminados++
                }
            }
            eliminados
        }.getOrDefault(0)
    }

    companion object {
        const val CARPETA_FOTOS = "fotos"
    }
}
