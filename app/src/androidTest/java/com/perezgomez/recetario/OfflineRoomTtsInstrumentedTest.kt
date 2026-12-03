package com.perezgomez.recetario

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.perezgomez.recetario.di.FakeAndroidAuthRepository
import com.perezgomez.recetario.di.FakeAndroidObservadorConectividad
import com.perezgomez.recetario.di.FakeAndroidRecetaRepository
import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.recetas.domain.entities.Ingrediente
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verificación instrumentada en emulador Pixel_8_API35 del flujo offline-first:
 * 1) Recetas previamente cacheadas siguen disponibles sin conexión en Explorar y Detalle.
 * 2) Ingredientes con cantidades/unidades, pasos y lectura por voz (TTS nativo) funcionan offline.
 * 3) Al recuperar conexión se dispara la actualización automática de la caché.
 * 4) Con caché vacía y sin conexión se muestra estado de error con reintento funcional.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class OfflineRoomTtsInstrumentedTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createEmptyComposeRule()

    @Inject
    lateinit var authRepository: FakeAndroidAuthRepository

    @Inject
    lateinit var recetaRepository: FakeAndroidRecetaRepository

    @Inject
    lateinit var conectividad: FakeAndroidObservadorConectividad

    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() {
        hiltRule.inject()
        recetaRepository.reiniciarDatosDePrueba()
        conectividad.establecerConectividad(true)
    }

    @After
    fun tearDown() {
        scenario?.close()
        scenario = null
    }

    private fun iniciarActividad() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()
    }

    private fun esperarTexto(texto: String, timeoutMs: Long = 8000L) {
        composeRule.waitUntil(timeoutMs) {
            composeRule.onAllNodesWithText(texto, substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
    }

    private fun guardarCaptura(nombreArchivo: String) {
        composeRule.waitForIdle()
        Thread.sleep(500)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        FileOutputStream(File(dir, nombreArchivo)).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    @Test
    fun test01_offlineConCache_explorarDetalleYTtsNativo_yReconexionAutomatica() {
        authRepository.establecerSesion(Usuario("user-1", "Chef Carlos", "carlos@test.com"))
        iniciarActividad()

        // 1) Con conexión: entra a Mis recetas y luego a Explorar para llenar caché
        esperarTexto("Chilaquiles Rojos Caseros")
        composeRule.onNodeWithText("Explorar").performClick()
        esperarTexto("Mole Poblano Comunitario")

        // 2) Simular pérdida de internet (modo offline)
        recetaRepository.simularOffline = true
        conectividad.establecerConectividad(false)
        composeRule.onNodeWithContentDescription("Actualizar").performClick()
        composeRule.waitForIdle()

        // Las recetas cacheadas siguen visibles en Explorar
        esperarTexto("Chilaquiles Rojos Caseros")
        esperarTexto("Mole Poblano Comunitario")
        guardarCaptura("u4_offline_01_explorar_cache.png")

        // 3) Abrir detalle completamente offline: ingredientes, cantidades, pasos y TTS nativo
        composeRule.onNodeWithText("Chilaquiles Rojos Caseros").performClick()
        esperarTexto("250 g de Totopos de maíz")
        esperarTexto("4 piezas de Jitomates maduros")
        guardarCaptura("u4_offline_02_detalle_ingredientes_pasos.png")

        // Activar TextToSpeech real sin conexión (desplazar ingredientes en pantalla para despejar Snackbar)
        composeRule.onNodeWithText("4 piezas de Jitomates maduros").performScrollTo()
        composeRule.onNodeWithText("Reproducir").performScrollTo().performClick()
        esperarTexto("Leyendo introducción")
        composeRule.onNodeWithText("4 piezas de Jitomates maduros").performScrollTo()
        composeRule.onNodeWithText("Continuar").performScrollTo().performClick()
        esperarTexto("Paso 1 de 3")
        composeRule.onNodeWithText("EN LECTURA").performScrollTo().assertIsDisplayed()
        guardarCaptura("u4_offline_03_detalle_tts_offline.png")

        // 4) Volver a Explorar y simular reconexión automática con una nueva receta en el servidor
        composeRule.onNodeWithContentDescription("Volver").performClick()
        esperarTexto("Mole Poblano Comunitario")

        recetaRepository.recetas.add(
            Receta(
                id = "receta-reconectada-1",
                titulo = "Tacos al Pastor Reconectados",
                descripcion = "Sincronizados automáticamente al recuperar internet.",
                categoria = "cena",
                tiempoMinutos = 35,
                porciones = 4,
                ingredientes = listOf(Ingrediente("Carne de cerdo", "500", "g")),
                pasos = listOf("Asar al trompo y servir con piña."),
                esPropia = false,
            ),
        )
        recetaRepository.simularOffline = false
        conectividad.establecerConectividad(true)

        // Sin tocar Actualizar, el observador de conectividad refresca automáticamente la caché
        esperarTexto("Tacos al Pastor Reconectados")
        guardarCaptura("u4_offline_04_reconexion_actualizada.png")
    }

    @Test
    fun test02_offlineSinCache_muestraErrorYReintentoRecuperaContenido() {
        authRepository.establecerSesion(null)
        recetaRepository.recetas.clear()
        recetaRepository.simularOffline = true
        conectividad.establecerConectividad(false)

        // Limpiar la caché publicada antes de lanzar la actividad
        recetaRepository.reiniciarDatosDePrueba()
        val guardadas = recetaRepository.recetas.toList()
        recetaRepository.recetas.clear()
        // Forzar estado vacío en caché simulando primer arranque offline
        kotlinx.coroutines.runBlocking {
            recetaRepository.simularOffline = false
            recetaRepository.listar(false)
        }
        recetaRepository.recetas.addAll(guardadas)
        recetaRepository.simularOffline = true

        iniciarActividad()
        esperarTexto("Explorar como visitante")
        composeRule.onNodeWithText("Explorar como visitante").performClick()

        // Sin caché y sin red -> pantalla de error con botón Reintentar
        esperarTexto("Reintentar")
        guardarCaptura("u4_offline_05_cache_vacia_error.png")

        // Habilitar respuesta del servidor y pulsar Reintentar manualmente (antes del evento de reconexión)
        recetaRepository.simularOffline = false
        composeRule.onNodeWithText("Reintentar").performClick()

        esperarTexto("Mole Poblano Comunitario")
        conectividad.establecerConectividad(true)
    }
}
