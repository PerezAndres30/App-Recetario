package com.perezgomez.recetario

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.perezgomez.recetario.di.FakeAndroidAuthRepository
import com.perezgomez.recetario.di.FakeAndroidFollowRepository
import com.perezgomez.recetario.di.FakeAndroidRecetaRepository
import com.perezgomez.recetario.features.auth.domain.entities.RolUsuario
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/**
 * Verificación instrumentada E2E de roles y permisos en Pixel_8_API35:
 * - Selector explícito obligatorio en RegisterScreen (Explorador vs Cocinero).
 * - Navegación inicial y visibilidad diferenciada para Visitante, Explorador y Cocinero.
 * - Ocultación de Mis recetas / Nueva receta / Editar / Eliminar para Explorador.
 * - Etiqueta de sesión correcta en Contáctame para los tres perfiles.
 * - Capturas visuales de registro y de cada tipo de usuario.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class RolesPermisosInstrumentedTest {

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
        authRepository.ultimoRolRegistrado = null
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

    private fun esperarTexto(texto: String, substring: Boolean = false, timeoutMs: Long = 8000L) {
        composeRule.waitUntil(timeoutMs) {
            composeRule.onAllNodesWithText(texto, substring = substring)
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
        try {
            FileOutputStream(File(dir, nombreArchivo)).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    @Test
    fun test01_registroExigeRol_yExploradorNavegaAExplorarSinControlesDeCocinero() {
        authRepository.establecerSesion(null)
        iniciarActividad()

        // 1) Abrir registro desde Bienvenida
        esperarTexto("Crear cuenta")
        composeRule.onNodeWithText("Crear cuenta").performClick()
        esperarTexto("TIPO DE CUENTA")

        // Llenar campos sin elegir rol -> exige selección explícita
        composeRule.onNodeWithText("Nombre").performScrollTo().performTextInput("Luis Explorador")
        composeRule.onNodeWithText("Correo").performScrollTo().performTextInput("luis@example.com")
        composeRule.onNodeWithText("Contraseña").performScrollTo().performTextInput("ClaveSegura123")
        composeRule.onNodeWithText("Confirmar contraseña").performScrollTo().performTextInput("ClaveSegura123")
        Espresso.closeSoftKeyboard()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Crear cuenta").performScrollTo().performClick()
        esperarTexto("Selecciona tu tipo de cuenta para continuar")
        guardarCaptura("u4_roles_01_registro_selector.png")

        // 2) Elegir rol Explorador y registrar
        composeRule.onNodeWithText("Explorador").performScrollTo().performClick()
        composeRule.onNodeWithText("Crear cuenta").performScrollTo().performClick()

        // Debe abrir Explorar recetas directamente sin Mis recetas ni Nueva receta
        esperarTexto("Explorar recetas")
        assertEquals(RolUsuario.EXPLORADOR, authRepository.ultimoRolRegistrado)
        composeRule.onNodeWithText("Explorar").assertIsDisplayed()
        composeRule.onNodeWithText("Favoritos").assertIsDisplayed()
        composeRule.onNodeWithText("Mis recetas").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Nueva receta").assertDoesNotExist()
        guardarCaptura("u4_roles_02_explorador_home.png")

        // 3) Favoritos de Explorador tampoco muestra Mis recetas
        composeRule.onNodeWithText("Favoritos").performClick()
        esperarTexto("Favoritos")
        composeRule.onNodeWithText("Mis recetas").assertDoesNotExist()

        // 4) Contáctame muestra etiqueta exacta SESIÓN DE EXPLORADOR
        composeRule.onNodeWithContentDescription("Contáctame").performClick()
        esperarTexto("SESIÓN DE EXPLORADOR")
        composeRule.onNodeWithContentDescription("Volver").performClick()

        // 5) En detalle de receta, Explorador puede seguir cocineros pero NO ve Editar ni Eliminar
        composeRule.onNodeWithText("Explorar").performClick()
        esperarTexto("Mole Poblano Comunitario")
        composeRule.onNodeWithText("Mole Poblano Comunitario").performClick()
        esperarTexto("Seguir")
        composeRule.onNodeWithContentDescription("Editar").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Eliminar").assertDoesNotExist()
    }

    @Test
    fun test02_registroCocineroMuestraGestionCompleta_yVisitanteConservaAccesoPublico() {
        authRepository.establecerSesion(null)
        iniciarActividad()

        // 1) Registrar como Cocinero
        esperarTexto("Crear cuenta")
        composeRule.onNodeWithText("Crear cuenta").performClick()
        esperarTexto("TIPO DE CUENTA")

        composeRule.onNodeWithText("Nombre").performScrollTo().performTextInput("Chef Sofía")
        composeRule.onNodeWithText("Correo").performScrollTo().performTextInput("sofia@example.com")
        composeRule.onNodeWithText("Contraseña").performScrollTo().performTextInput("ClaveSegura123")
        composeRule.onNodeWithText("Confirmar contraseña").performScrollTo().performTextInput("ClaveSegura123")
        Espresso.closeSoftKeyboard()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Cocinero").performScrollTo().performClick()
        composeRule.onNodeWithText("Crear cuenta").performScrollTo().performClick()

        // Cocinero aterriza en Mis recetas con todas las pestañas y FAB Nueva receta
        esperarTexto("Mis recetas")
        assertEquals(RolUsuario.COCINERO, authRepository.ultimoRolRegistrado)
        composeRule.onNodeWithText("Explorar").assertIsDisplayed()
        composeRule.onNodeWithText("Favoritos").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Nueva receta").assertIsDisplayed()
        guardarCaptura("u4_roles_03_cocinero_mis_recetas.png")

        // Contáctame muestra SESIÓN DE COCINERO
        composeRule.onNodeWithContentDescription("Contáctame").performClick()
        esperarTexto("SESIÓN DE COCINERO")
        composeRule.onNodeWithContentDescription("Volver").performClick()

        // 2) Cerrar sesión y entrar como Visitante: conserva Explorar, Detalle, Likes, TTS y Contáctame sin Seguir
        composeRule.onNodeWithContentDescription("Cerrar sesión").performClick()
        esperarTexto("Explorar como visitante")
        composeRule.onNodeWithText("Explorar como visitante").performClick()

        esperarTexto("Explorar recetas")
        composeRule.onNodeWithText("Iniciar sesión").assertIsDisplayed()
        composeRule.onNodeWithText("Mis recetas").assertDoesNotExist()
        composeRule.onNodeWithText("Favoritos").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Nueva receta").assertDoesNotExist()
        guardarCaptura("u4_roles_04_visitante_explorar.png")

        // En detalle como Visitante: sin botón Seguir, con Likes y lectura por voz
        composeRule.onNodeWithText("Mole Poblano Comunitario").performClick()
        esperarTexto("01 LECTURA POR VOZ ASISTIDA")
        composeRule.onNodeWithText("Seguir").assertDoesNotExist()
        composeRule.onNodeWithText("Siguiendo").assertDoesNotExist()
        composeRule.onNodeWithText("0 me gusta").assertIsDisplayed()
    }
}
