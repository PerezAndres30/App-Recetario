package com.perezgomez.recetario.core.hardware.storage.domain

import com.perezgomez.recetario.features.recetas.domain.usecases.DescartarImagenTemporalUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.PrepararImagenRecetaUseCase
import com.perezgomez.recetario.util.FakeAlmacenTemporalFotos
import com.perezgomez.recetario.util.FakeProcesadorImagen
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HardwareStorageUseCasesTest {

    @Test
    fun prepararCapturaFoto_delegaAlAlmacenYDevuelveDestino() {
        val almacen = FakeAlmacenTemporalFotos()
        val useCase = PrepararCapturaFotoUseCase(almacen)

        val resultado = useCase()

        assertTrue(resultado.isSuccess)
        assertEquals("/cache/fotos/camara-1.jpg", resultado.getOrThrow().rutaArchivo)
    }

    @Test
    fun limpiarTemporalesFotos_devuelveConteoDeArchivosEliminados() {
        val almacen = FakeAlmacenTemporalFotos().apply { eliminadosPorLimpieza = 3 }
        val useCase = LimpiarTemporalesFotosUseCase(almacen)

        assertEquals(3, useCase())
    }

    @Test
    fun prepararImagenReceta_conOrigenVacio_fallaSinInvocarProcesador() = runTest {
        val procesador = FakeProcesadorImagen()
        val useCase = PrepararImagenRecetaUseCase(procesador)

        val resultado = useCase("   ")

        assertTrue(resultado.isFailure)
        assertTrue(resultado.exceptionOrNull()?.message?.contains("imagen válida") == true)
    }

    @Test
    fun descartarImagenTemporal_ignoraRutasVaciasYBorraRutasValidas() {
        val procesador = FakeProcesadorImagen()
        val useCase = DescartarImagenTemporalUseCase(procesador)

        useCase("   ")
        useCase("/cache/fotos/subir-1.jpg")

        assertEquals(listOf("/cache/fotos/subir-1.jpg"), procesador.descartadas)
    }
}
