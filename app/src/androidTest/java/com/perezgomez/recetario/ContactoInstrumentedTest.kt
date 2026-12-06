package com.perezgomez.recetario

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.perezgomez.recetario.di.FakeAndroidAuthRepository
import com.perezgomez.recetario.di.FakeAndroidContactoRepository
import com.perezgomez.recetario.di.FakeAndroidRecetaRepository
import com.perezgomez.recetario.features.auth.domain.entities.RolUsuario
import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.contacto.data.repositories.RemoteContactoRepository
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            instrumentation.uiAutomation.grantRuntimePermission(
                instrumentation.targetContext.packageName,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }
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

        // 4) Canales directos oficiales visibles y habilitados para Visitante
        composeRule.onNodeWithText("alexperez071130@gmail.com").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("+529625996018").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("+529681176457").performScrollTo().assertIsDisplayed()
        assertEquals(3, composeRule.onAllNodesWithText("Abrir").fetchSemanticsNodes().size)
        guardarCaptura("u4_contacto_06_canales_oficiales.png")
    }

    @Test
    fun test02_cocineroYExploradorAccedenAContactame_intentsOficialesYManejoSinAppCompatible() {
        // 1) Explorador autenticado ve los 3 canales oficiales
        authRepository.establecerSesion(
            Usuario("user-exp", "Explorador Luis", "luis@example.com", RolUsuario.EXPLORADOR),
        )
        iniciarActividad()
        esperarTexto("Explorar recetas")
        composeRule.onNodeWithContentDescription("Contáctame").performClick()
        esperarTexto("SESIÓN DE EXPLORADOR")
        composeRule.onNodeWithText("alexperez071130@gmail.com").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("+529625996018").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("+529681176457").performScrollTo().assertIsDisplayed()
        scenario?.close()
        scenario = null

        // 2) Cocinero autenticado prueba error de POST /contact (sin simular éxito) y canales
        authRepository.establecerSesion(Usuario("user-1", "Chef Carlos", "carlos@example.com"))
        contactoRepository.simularError = true
        iniciarActividad()

        esperarTexto("Mis recetas")
        composeRule.onNodeWithContentDescription("Contáctame").performClick()
        esperarTexto("SESIÓN DE COCINERO")
        esperarTexto("Chef Carlos")
        esperarTexto("carlos@example.com")

        composeRule.onNodeWithText("Asunto").performScrollTo().performTextInput("Consulta de perfil")
        composeRule.onNodeWithText("Mensaje").performScrollTo().performTextInput("Verificando manejo real de errores del servidor.")
        Espresso.closeSoftKeyboard()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Enviar mensaje").performScrollTo().performClick()
        esperarTexto("No se encontró el endpoint de contacto", substring = true)

        composeRule.onNodeWithText("alexperez071130@gmail.com").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("+529625996018").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("+529681176457").performScrollTo().assertIsDisplayed()

        // 3) Verificar construcción exacta de Android Intents con los datos oficiales
        val intentCorreo = ContactoIntentBuilder.construirIntent(
            AccionIntentContacto.Correo(RemoteContactoRepository.CORREO_SOPORTE, "Consulta", "Hola"),
        )
        assertEquals(Intent.ACTION_SENDTO, intentCorreo.action)
        assertTrue(intentCorreo.dataString!!.startsWith("mailto:alexperez071130@gmail.com"))

        val intentTelefono = ContactoIntentBuilder.construirIntent(
            AccionIntentContacto.Telefono(RemoteContactoRepository.TELEFONO_SOPORTE),
        )
        assertEquals(Intent.ACTION_DIAL, intentTelefono.action)
        assertEquals("tel", intentTelefono.data?.scheme)
        assertEquals("+529625996018", intentTelefono.data?.schemeSpecificPart)

        val intentWhatsApp = ContactoIntentBuilder.construirIntent(
            AccionIntentContacto.WhatsApp("529681176457", "Hola desde Recetario"),
        )
        assertEquals(Intent.ACTION_VIEW, intentWhatsApp.action)
        assertTrue(intentWhatsApp.dataString!!.startsWith("https://wa.me/529681176457?text="))

        val intentWhatsAppSinTexto = ContactoIntentBuilder.construirIntent(
            AccionIntentContacto.WhatsApp("529681176457", ""),
        )
        assertEquals(Intent.ACTION_VIEW, intentWhatsAppSinTexto.action)
        assertEquals("https://wa.me/529681176457", intentWhatsAppSinTexto.dataString)

        // 4) Verificar manejo elegante cuando no existe aplicación compatible (ActivityNotFoundException)
        val contextoSinApps = object : ContextWrapper(ApplicationProvider.getApplicationContext()) {
            override fun startActivity(intent: Intent?) {
                throw ActivityNotFoundException("Sin app compatible")
            }
        }
        val errCorreo = ContactoIntentBuilder.lanzar(
            contextoSinApps,
            AccionIntentContacto.Correo(RemoteContactoRepository.CORREO_SOPORTE, "Ayuda", ""),
        )
        assertTrue(errCorreo.isFailure)
        assertTrue(errCorreo.exceptionOrNull()?.message?.contains("correo electrónico") == true)

        val errTel = ContactoIntentBuilder.lanzar(
            contextoSinApps,
            AccionIntentContacto.Telefono(RemoteContactoRepository.TELEFONO_SOPORTE),
        )
        assertTrue(errTel.isFailure)
        assertTrue(errTel.exceptionOrNull()?.message?.contains("marcador telefónico") == true)

        val errWa = ContactoIntentBuilder.lanzar(
            contextoSinApps,
            AccionIntentContacto.WhatsApp("529681176457", "Hola"),
        )
        assertTrue(errWa.isFailure)
        assertTrue(errWa.exceptionOrNull()?.message?.contains("WhatsApp") == true)
    }
}
