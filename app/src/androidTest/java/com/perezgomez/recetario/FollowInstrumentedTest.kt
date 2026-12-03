package com.perezgomez.recetario

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.perezgomez.recetario.di.FakeAndroidAuthRepository
import com.perezgomez.recetario.di.FakeAndroidFollowRepository
import com.perezgomez.recetario.di.FakeAndroidRecetaRepository
import com.perezgomez.recetario.features.auth.domain.entities.RolUsuario
import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verificación instrumentada en emulador Pixel_8_API35 de la Fase 3 (Follow):
 * - Seguir y dejar de seguir con actualización reactiva del botón («Seguir» <-> «Siguiendo»).
 * - Prevención de autoseguimiento en recetas propias.
 * - Restricción para usuarios no autenticados (Visitante).
 * - Manejo de errores manteniendo estado consistente.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class FollowInstrumentedTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createEmptyComposeRule()

    @Inject
    lateinit var authRepository: FakeAndroidAuthRepository

    @Inject
    lateinit var recetaRepository: FakeAndroidRecetaRepository

    @Inject
    lateinit var followRepository: FakeAndroidFollowRepository

    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() {
        hiltRule.inject()
        recetaRepository.reiniciarDatosDePrueba()
        followRepository.reiniciar()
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
    fun test01_cocineroSigueYDejaDeSeguirOtroAutor_yPrevencionAutoseguimiento() {
        authRepository.establecerSesion(Usuario("user-1", "Chef Carlos", "carlos@test.com"))
        iniciarActividad()

        esperarTexto("Chilaquiles Rojos Caseros")
        composeRule.onNodeWithText("Explorar").performClick()
        esperarTexto("Mole Poblano Comunitario")

        // 1) Receta de otro cocinero (Chef Sofía): botón "Seguir" visible
        composeRule.onNodeWithText("Mole Poblano Comunitario").performClick()
        esperarTexto("Chef Sofía")
        composeRule.onNodeWithText("Seguir").assertIsDisplayed()
        guardarCaptura("u4_follow_01_detalle_seguir.png")

        // 2) Pulsar "Seguir" -> cambia reactivamente a "Siguiendo" con confirmación real (sin sufijo simulado)
        composeRule.onNodeWithText("Seguir").performClick()
        esperarTexto("Siguiendo")
        composeRule.onNodeWithText("Siguiendo").assertIsDisplayed()
        composeRule.onNodeWithText("Siguiendo a Chef Sofía").assertIsDisplayed()
        guardarCaptura("u4_follow_real_01_siguiendo.png")

        // 3) Pulsar "Siguiendo" -> vuelve a "Seguir"
        composeRule.onNodeWithText("Siguiendo").performClick()
        esperarTexto("Seguir")
        composeRule.onNodeWithText("Seguir").assertIsDisplayed()

        // 4) Volver y abrir receta propia: NO debe permitir autoseguimiento
        composeRule.onNodeWithContentDescription("Volver").performClick()
        esperarTexto("Chilaquiles Rojos Caseros")
        composeRule.onNodeWithText("Chilaquiles Rojos Caseros").performClick()
        esperarTexto("Chef Carlos")
        composeRule.onNodeWithText("Seguir").assertDoesNotExist()
        composeRule.onNodeWithText("Siguiendo").assertDoesNotExist()
        guardarCaptura("u4_follow_03_autoseguimiento_bloqueado.png")
    }

    @Test
    fun test02_visitanteSinBotonNiPeticiones_exploradorSigueYErrorEnCocinero() {
        // 1) Visitante sin registro: botón Seguir oculto, 0 peticiones de seguimiento y mantiene Likes/TTS
        authRepository.establecerSesion(null)
        iniciarActividad()

        esperarTexto("Explorar como visitante")
        composeRule.onNodeWithText("Explorar como visitante").performClick()
        esperarTexto("Mole Poblano Comunitario")
        composeRule.onNodeWithText("Mole Poblano Comunitario").performClick()

        esperarTexto("Chef Sofía")
        composeRule.onNodeWithText("Seguir").assertDoesNotExist()
        composeRule.onNodeWithText("Siguiendo").assertDoesNotExist()
        composeRule.onNodeWithText("0 me gusta").assertIsDisplayed()
        assertEquals(0, followRepository.llamadasRefrescar)
        assertEquals(0, followRepository.llamadasSeguir)
        assertEquals(0, followRepository.llamadasDejarDeSeguir)
        guardarCaptura("u4_follow_04_visitante_restringido.png")

        // 2) Explorador autenticado: SÍ puede seguir y dejar de seguir cocineros
        scenario?.close()
        scenario = null
        authRepository.establecerSesion(
            Usuario("user-exp", "Explorador Luis", "luis@test.com", RolUsuario.EXPLORADOR),
        )
        iniciarActividad()

        esperarTexto("Mole Poblano Comunitario")
        composeRule.onNodeWithText("Mole Poblano Comunitario").performClick()
        esperarTexto("Seguir")
        composeRule.onNodeWithText("Seguir").performClick()
        esperarTexto("Siguiendo")
        composeRule.onNodeWithText("Siguiendo").assertIsDisplayed()

        // 3) Cocinero autenticado con error al seguir: muestra error y mantiene estado "Seguir"
        scenario?.close()
        scenario = null
        followRepository.reiniciar()
        followRepository.simularError = true
        authRepository.establecerSesion(Usuario("user-1", "Chef Carlos", "carlos@test.com"))
        iniciarActividad()

        esperarTexto("Chilaquiles Rojos Caseros")
        composeRule.onNodeWithText("Explorar").performClick()
        esperarTexto("Mole Poblano Comunitario")
        composeRule.onNodeWithText("Mole Poblano Comunitario").performClick()

        esperarTexto("Seguir")
        composeRule.onNodeWithText("Seguir").performClick()
        esperarTexto("No se pudo actualizar el seguimiento en este momento.")
        composeRule.onNodeWithText("Seguir").assertIsDisplayed()
        guardarCaptura("u4_follow_05_error_seguimiento.png")
    }
}
