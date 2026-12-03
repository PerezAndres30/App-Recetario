package com.perezgomez.recetario

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.perezgomez.recetario.core.hardware.storage.data.AndroidAlmacenTemporalFotos
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Pruebas instrumentadas reales del almacenamiento temporal de fotografías (FileProvider + cacheDir/fotos)
 * ejecutadas en el dispositivo/emulador Android.
 */
@RunWith(AndroidJUnit4::class)
class HardwareStorageInstrumentedTest {

    @Test
    fun crearDestinoCamara_generaUriFileProviderYEliminaDeFormaSegura() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val almacen = AndroidAlmacenTemporalFotos(context)

        val destino = almacen.crearDestinoCapturaCamara().getOrThrow()
        assertTrue(destino.uri.startsWith("content://${context.packageName}.fileprovider/"))
        assertEquals("content", Uri.parse(destino.uri).scheme)

        val archivo = File(destino.rutaArchivo)
        archivo.writeBytes(byteArrayOf(1, 2, 3, 4))
        assertTrue(archivo.exists())

        almacen.eliminarArchivo(destino.rutaArchivo)
        assertFalse(archivo.exists())
    }

    @Test
    fun eliminarArchivo_fueraDeCarpetaFotos_noBorraArchivosAjenos() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val almacen = AndroidAlmacenTemporalFotos(context)
        val archivoAjeno = File(context.cacheDir, "archivo-ajeno-test.txt").apply {
            writeText("protegido")
        }

        try {
            almacen.eliminarArchivo(archivoAjeno.absolutePath)
            assertTrue(archivoAjeno.exists())
        } finally {
            archivoAjeno.delete()
        }
    }

    @Test
    fun limpiarTemporalesObsoletos_eliminaSoloArchivosAntiguos() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val almacen = AndroidAlmacenTemporalFotos(context)
        val carpeta = File(context.cacheDir, AndroidAlmacenTemporalFotos.CARPETA_FOTOS).apply { mkdirs() }

        val antiguo = File(carpeta, "camara-obsoleta-test.jpg").apply {
            writeBytes(byteArrayOf(9, 8, 7))
            setLastModified(System.currentTimeMillis() - 7_200_000L) // hace 2 horas
        }
        val reciente = File(carpeta, "camara-reciente-test.jpg").apply {
            writeBytes(byteArrayOf(5, 6, 7))
            setLastModified(System.currentTimeMillis())
        }

        try {
            val eliminados = almacen.limpiarTemporalesObsoletos(antiguedadMaximaMs = 3_600_000L)
            assertTrue(eliminados >= 1)
            assertFalse(antiguo.exists())
            assertTrue(reciente.exists())
        } finally {
            antiguo.delete()
            reciente.delete()
        }
    }
}
