package com.perezgomez.recetario

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.perezgomez.recetario.core.hardware.vibracion.domain.usecase.ControlarVibracionUseCase
import com.perezgomez.recetario.core.hardware.voz.domain.usecase.ControlarReconocimientoVozUseCase
import com.perezgomez.recetario.core.hardware.voz.domain.usecase.ObservarEstadoVozUseCase
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verificación instrumentada real en Pixel_8_API35 para los hardware de Micrófono (SpeechRecognizer)
 * y Vibración (VibratorManager/Vibrator) inyectados vía Hilt a través de sus Casos de Uso.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class HardwareVozVibracionInstrumentedTest {

    @get:Rule
    val hiltRule = HiltAndroidRule(this)

    @Inject
    lateinit var observarEstadoVozUseCase: ObservarEstadoVozUseCase

    @Inject
    lateinit var controlarReconocimientoVozUseCase: ControlarReconocimientoVozUseCase

    @Inject
    lateinit var controlarVibracionUseCase: ControlarVibracionUseCase

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @Test
    fun microfono_manejaRechazoSimplePermanenteYLiberacionDeRecursos() {
        // Verifica disponibilidad del servicio del sistema sin fallar
        controlarReconocimientoVozUseCase.esDisponible()

        // Rechazo simple -> informa error sin forzar Ajustes
        controlarReconocimientoVozUseCase.registrarPermisoDenegado(permanente = false)
        val rechazoSimple = observarEstadoVozUseCase().value
        assertTrue(rechazoSimple.permisoDenegado)
        assertFalse(rechazoSimple.requiereAjustes)
        assertNotNull(rechazoSimple.error)

        // Rechazo permanente -> habilita acceso a Ajustes
        controlarReconocimientoVozUseCase.registrarPermisoDenegado(permanente = true)
        val rechazoPermanente = observarEstadoVozUseCase().value
        assertTrue(rechazoPermanente.permisoDenegado)
        assertTrue(rechazoPermanente.requiereAjustes)
        assertTrue(rechazoPermanente.error!!.contains("Ajustes"))

        controlarReconocimientoVozUseCase.limpiarError()
        assertNull(observarEstadoVozUseCase().value.error)

        // Liberación limpia de SpeechRecognizer
        controlarReconocimientoVozUseCase.liberar()
        assertFalse(observarEstadoVozUseCase().value.escuchando)
    }

    @Test
    fun vibracion_inyectadaPorHiltEjecutaAlertaYCancelacionSinFallo() {
        val disponible = controlarVibracionUseCase.tieneVibrador()
        // En API 24-35 (incl. emulador API 35), invocar alerta y cancelar no debe lanzar excepciones
        controlarVibracionUseCase.vibrarAlertaTemporizador()
        controlarVibracionUseCase.cancelar()
        assertEquals(disponible, controlarVibracionUseCase.tieneVibrador())
    }
}
