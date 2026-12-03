package com.perezgomez.recetario

import android.content.Intent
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
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.perezgomez.recetario.di.FakeAndroidAuthRepository
import com.perezgomez.recetario.di.FakeAndroidContactoRepository
import com.perezgomez.recetario.di.FakeAndroidRecetaRepository
import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.contacto.domain.entities.AccionIntentContacto
import com.perezgomez.recetario.features.contacto.presentation.intents.ContactoIntentBuilder
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/**
 * Pruebas instrumentadas E2E de Contáctame conectadas al repositorio remoto simulado en androidTest:
 * - Acceso desde Visitante y desde Cocinero.
 * - Validación de campos (nombre, correo, asunto, mensaje).
 * - Envío exitoso al contrato `POST /contact` y manejo de error del servidor.
 * - Verificación de canales directos y construcción real de Intents (correo, teléfono, WhatsApp).
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ContactoInstrumentedTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createEmptyComposeRule()

    @Inject
    lateinit var authRepository: FakeAndroidAuthRepository

    @Inject
    lateinit var recetaRepository: FakeAndroidRecetaRepository

    @Inject
    lateinit var contactoRepository: FakeAndroidContactoRepository

    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() {
        hiltRule.inject()
        recetaRepository.reiniciarDatosDePrueba()
        contactoRepository.reiniciar()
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
        composeRule.waitUntil(timeoutMillis = timeoutMs) {
            composeRule.onAllNodesWithText(texto, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun guardarCaptura(nombreArchivo: String) {
        composeRule.waitForIdle()
        Thread.sleep(400)
        val contexto = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = contexto.getExternalFilesDir(null) ?: contexto.filesDir
        val archivo = File(dir, nombreArchivo)
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        try {
            FileOutputStream(archivo).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    @Test
    fun test01_visitanteAccedeAContactame_validaYEnviaFormularioCorrectamente() {
        authRepository.establecerSesion(null)
        iniciarActividad()

        // 1) Visitante entra a Explorar y abre Contáctame
        esperarTexto("Explorar como visitante")
        composeRule.onNodeWithText("Explorar como visitante").performClick()
        esperarTexto("Explorar recetas")

        composeRule.onNodeWithContentDescription("Contáctame").performClick()
        esperarTexto("Contáctame")
        esperarTexto("ACCESO VISITANTE")

        // 2) Enviar vacío dispara validaciones de dominio
        composeRule.onNodeWithText("Enviar mensaje").performScrollTo().performClick()
        esperarTexto("El nombre es obligatorio")
        esperarTexto("El correo es obligatorio")
        esperarTexto("El asunto es obligatorio")
        esperarTexto("El mensaje es obligatorio")

        // 3) Completar datos válidos y confirmar envío contra contrato POST /contact
        composeRule.onNodeWithText("Nombre").performScrollTo().performTextInput("Ivanna visitante")
        composeRule.onNodeWithText("Correo electrónico").performScrollTo().performTextInput("ivanna@example.com")
        composeRule.onNodeWithText("Asunto").performScrollTo().performTextInput("Sugerencia editorial")
        composeRule.onNodeWithText("Mensaje").performScrollTo().performTextInput("Me gustaría conocer cuándo estarán activos los canales de soporte.")
        composeRule.onNodeWithText("Enviar mensaje").performScrollTo().performClick()

        esperarTexto("Tu mensaje fue enviado correctamente", substring = true)
        assertEquals(1, contactoRepository.solicitudesEnviadas.size)
        assertEquals("Sugerencia editorial", contactoRepository.solicitudesEnviadas[0].asunto)

        // 4) Canales directos muestran estado pendiente al no existir datos oficiales inventados
        composeRule.onNodeWithText("WhatsApp").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Teléfono").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Correo directo").performScrollTo().assertIsDisplayed()
        guardarCaptura("u4_contacto_05_envio_confirmado_post_contact.png")
    }

    @Test
    fun test02_cocineroAccedeAContactame_manejaErrorRemotoYConstruyeIntentsReales() {
        authRepository.establecerSesion(Usuario("user-1", "Chef Carlos", "carlos@example.com"))
        contactoRepository.simularError = true
        iniciarActividad()

        esperarTexto("Mis recetas")
        composeRule.onNodeWithContentDescription("Contáctame").performClick()
        esperarTexto("SESIÓN DE COCINERO")
        esperarTexto("Chef Carlos")
        esperarTexto("carlos@example.com")

        // Error del servidor no simula éxito
        composeRule.onNodeWithText("Asunto").performScrollTo().performTextInput("Consulta de perfil")
        composeRule.onNodeWithText("Mensaje").performScrollTo().performTextInput("Verificando manejo real de errores del servidor.")
        composeRule.onNodeWithText("Enviar mensaje").performScrollTo().performClick()
        esperarTexto("No se encontró el endpoint de contacto", substring = true)

        // Verificar construcción exacta de Android Intents (correo, teléfono, WhatsApp)
        val intentCorreo = ContactoIntentBuilder.construirIntent(
            AccionIntentContacto.Correo("soporte@ejemplo.org", "Consulta", "Hola"),
        )
        assertEquals(Intent.ACTION_SENDTO, intentCorreo.action)
        assertTrue(intentCorreo.dataString!!.startsWith("mailto:soporte@ejemplo.org"))

        val intentTelefono = ContactoIntentBuilder.construirIntent(
            AccionIntentContacto.Telefono("+529610000000"),
        )
        assertEquals(Intent.ACTION_DIAL, intentTelefono.action)
        assertEquals("tel:%2B529610000000", intentTelefono.dataString)

        val intentWhatsApp = ContactoIntentBuilder.construirIntent(
            AccionIntentContacto.WhatsApp("529610000000", "Hola desde Recetario"),
        )
        assertEquals(Intent.ACTION_VIEW, intentWhatsApp.action)
        assertTrue(intentWhatsApp.dataString!!.startsWith("https://wa.me/529610000000?text="))
    }
}
