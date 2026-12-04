package com.perezgomez.recetario

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.FirebaseApp
import com.perezgomez.recetario.core.notificaciones.data.AndroidNotificador
import com.perezgomez.recetario.core.notificaciones.data.fcm.FirebaseTokenProvider
import com.perezgomez.recetario.core.notificaciones.domain.NotificadorSistema
import com.perezgomez.recetario.core.notificaciones.domain.fcm.NotificacionPushParser
import com.perezgomez.recetario.core.notificaciones.domain.fcm.ProcesarNotificacionPushUseCase
import com.perezgomez.recetario.di.FakeAndroidAuthRepository
import com.perezgomez.recetario.di.FakeAndroidDispositivoFcmRepository
import com.perezgomez.recetario.di.FakeAndroidRecetaRepository
import com.perezgomez.recetario.features.auth.domain.entities.RolUsuario
import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verificación instrumentada de Firebase Cloud Messaging en Pixel_8_API35:
 * - Inicialización real de FirebaseApp a partir de app/google-services.json.
 * - Creación real de los canales de notificación (nuevas_recetas, likes, recomendaciones) y servicio FCM en Manifest.
 * - Navegación deep-link al detalle de la receta desde notificación (app cerrada y app abierta vía onNewIntent).
 * - Registro automático al abrir con sesión activa y desasociación antes de cerrar sesión.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class FcmInstrumentedTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createEmptyComposeRule()

    @Inject
    lateinit var authRepository: FakeAndroidAuthRepository

    @Inject
    lateinit var recetaRepository: FakeAndroidRecetaRepository

    @Inject
    lateinit var fcmRepository: FakeAndroidDispositivoFcmRepository

    @Inject
    lateinit var notificadorSistema: NotificadorSistema

    @Inject
    lateinit var procesarNotificacionPushUseCase: ProcesarNotificacionPushUseCase

    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() {
        hiltRule.inject()
        recetaRepository.reiniciarDatosDePrueba()
        fcmRepository.reiniciar()
    }

    @After
    fun tearDown() {
        scenario?.close()
        scenario = null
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
    fun test01_firebaseInicializadoDesdeGoogleServices_canalesYServicioManifestRegistrados() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 1) Verificación real de inicialización Firebase con app/google-services.json
        val apps = FirebaseApp.getApps(context)
        assertTrue("FirebaseApp debe inicializarse automáticamente con google-services.json", apps.isNotEmpty())
        val app = FirebaseApp.getInstance()
        assertTrue(app.options.applicationId.isNotBlank())
        assertTrue(app.options.projectId?.isNotBlank() == true)

        // 2) Verificación real de canales del sistema en Android 8+
        notificadorSistema.inicializarCanales()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            val canalNuevas = manager.getNotificationChannel(AndroidNotificador.CANAL_NUEVAS_RECETAS)
            val canalLikes = manager.getNotificationChannel(AndroidNotificador.CANAL_LIKES)
            val canalReco = manager.getNotificationChannel(AndroidNotificador.CANAL_RECOMENDACIONES)
            assertNotNull("Debe existir el canal dedicado nuevas_recetas", canalNuevas)
            assertEquals(NotificationManager.IMPORTANCE_HIGH, canalNuevas.importance)
            assertNotNull("Debe existir el canal likes", canalLikes)
            assertNotNull("Debe existir el canal recomendaciones", canalReco)
        }

        // 3) Verificación de registro del FirebaseMessagingService en AndroidManifest.xml
        val intentServicio = Intent("com.google.firebase.MESSAGING_EVENT").setPackage(context.packageName)
        @Suppress("DEPRECATION")
        val servicios = context.packageManager.queryIntentServices(intentServicio, 0)
        assertTrue(
            "RecetarioFirebaseMessagingService debe estar declarado en AndroidManifest.xml",
            servicios.any { it.serviceInfo.name.endsWith("RecetarioFirebaseMessagingService") },
        )
    }

    @Test
    fun test02_notificacionNuevaReceta_abreDetalleEnAppCerradaYEnAppAbiertaViaOnNewIntent() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        authRepository.establecerSesion(Usuario("user-1", "Chef Carlos", "carlos@test.com"))

        // 1) App cerrada (cold start): abrir MainActivity con el payload real del backend
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            putExtra(NotificacionPushParser.CLAVE_RECETA_ID, "receta-comunitaria-1")
            putExtra(NotificacionPushParser.CLAVE_TIPO, "NUEVA_RECETA")
        }
        scenario = ActivityScenario.launch(launchIntent)
        composeRule.waitForIdle()

        esperarTexto("Mole Poblano Comunitario")
        composeRule.onNodeWithText("Mole Poblano Comunitario").assertIsDisplayed()
        composeRule.onNodeWithText("Chef Sofía").assertIsDisplayed()
        guardarCaptura("u4_fcm_01_deeplink_detalle.png")

        // 2) App abierta (primer plano / singleTop -> onNewIntent): nueva notificación de otra receta
        scenario?.onActivity { activity ->
            val nuevoIntent = Intent(activity, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(NotificacionPushParser.CLAVE_RECETA_ID, "receta-propia-1")
                putExtra(NotificacionPushParser.CLAVE_TIPO, "LIKE")
            }
            activity.startActivity(nuevoIntent)
        }
        composeRule.waitForIdle()

        esperarTexto("Chilaquiles Rojos Caseros")
        composeRule.onNodeWithText("Chilaquiles Rojos Caseros").assertIsDisplayed()
    }

    @Test
    fun test03_sesionAutenticadaRegistraFcmYCerrarSesionDesasociaDispositivo() {
        authRepository.establecerSesion(Usuario("user-1", "Chef Carlos", "carlos@test.com"))
        scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()

        esperarTexto("Chilaquiles Rojos Caseros")
        composeRule.waitUntil(5000L) { fcmRepository.llamadasRegistrar >= 1 }
        assertTrue(fcmRepository.llamadasRegistrar >= 1)

        // Pulsar cerrar sesión en la barra superior -> debe invocar DELETE /devices antes de salir
        composeRule.onNodeWithContentDescription("Cerrar sesión").performClick()
        esperarTexto("Explorar como visitante")
        assertEquals(1, fcmRepository.llamadasDesasociar)
    }

    @Test
    fun test04_procesarPushNuevaReceta_publicaNotificacionRealEnCanalNuevasRecetasYSinDuplicar_yVerificaTokenFirebase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(
                context.packageName,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }

        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancelAll()

        val push = NotificacionPushParser.parsear(
            data = mapOf(
                "recetaId" to "receta-comunitaria-1",
                "tipo" to "NUEVA_RECETA",
            ),
            tituloRemoto = "Chef Sofía publicó una receta",
            cuerpoRemoto = "Mole Poblano Comunitario",
        )

        // 1) Visitante sin registro NO debe recibir notificaciones relacionadas con el seguimiento
        authRepository.establecerSesion(null)
        assertFalse(procesarNotificacionPushUseCase(push, ahoraMs = System.currentTimeMillis()))
        Thread.sleep(300)
        assertTrue(
            "Visitante sin registro no debe ver notificaciones de seguimiento",
            manager.activeNotifications.none {
                it.packageName == context.packageName &&
                    it.notification.channelId == AndroidNotificador.CANAL_NUEVAS_RECETAS
            },
        )

        // 2) Usuario autenticado (EXPLORADOR o COCINERO) SÍ recibe la notificación en canal nuevas_recetas
        authRepository.establecerSesion(
            Usuario("user-exp", "Explorador Luis", "luis@test.com", RolUsuario.EXPLORADOR),
        )
        val mostrada = procesarNotificacionPushUseCase(push, ahoraMs = System.currentTimeMillis())
        assertTrue(mostrada)
        // Una entrega inmediata idéntica debe deduplicarse
        assertFalse(procesarNotificacionPushUseCase(push, ahoraMs = System.currentTimeMillis()))

        // Verificar que Android realmente publicó la notificación en la barra del sistema en el canal nuevas_recetas
        Thread.sleep(500)
        val activas = manager.activeNotifications
        val encontrada = activas.firstOrNull {
            it.packageName == context.packageName &&
                it.notification.channelId == AndroidNotificador.CANAL_NUEVAS_RECETAS
        }
        assertNotNull("La notificación debe aparecer en NotificationManager en el canal nuevas_recetas", encontrada)
        assertNotNull("La notificación debe incluir PendingIntent hacia MainActivity", encontrada!!.notification.contentIntent)
        manager.cancelAll()

        // Verificación real de generación de token FCM en el emulador (sin imprimir ni exponer el token)
        val tokenResultado = runBlocking {
            FirebaseTokenProvider(context).obtenerTokenActual()
        }
        assertTrue(
            "El dispositivo/emulador con Google Play Services debe generar un token FCM real (>=10 chars), error=${tokenResultado.exceptionOrNull()?.javaClass?.simpleName}",
            tokenResultado.isSuccess && (tokenResultado.getOrNull()?.length ?: 0) >= 10,
        )
    }

    @Test
    fun test05_cierreDeSesionCancelaNotificacionesActivasEIgnoraDeepLinkPrivadoSinSesion() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(
                context.packageName,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancelAll()

        // 1) Con sesión activa se muestra una notificación real de nueva receta
        authRepository.establecerSesion(Usuario("user-1", "Chef Carlos", "carlos@test.com"))
        notificadorSistema.avisarNuevaReceta(
            recetaId = "receta-comunitaria-1",
            titulo = "Chef Sofía publicó una receta",
            cuerpo = "Mole Poblano Comunitario",
        )
        Thread.sleep(400)
        assertTrue(
            "Debe existir al menos una notificación activa antes de cerrar sesión",
            manager.activeNotifications.any { it.packageName == context.packageName },
        )

        // 2) Al pulsar cerrar sesión, se invoca desasociación FCM y se cancelan las notificaciones de la barra
        scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()
        esperarTexto("Chilaquiles Rojos Caseros")
        composeRule.onNodeWithContentDescription("Cerrar sesión").performClick()
        esperarTexto("Explorar como visitante")
        Thread.sleep(400)
        assertEquals(1, fcmRepository.llamadasDesasociar)
        assertTrue(
            "Al cerrar sesión deben cancelarse las notificaciones activas de la cuenta anterior",
            manager.activeNotifications.none { it.packageName == context.packageName },
        )
        scenario?.close()
        scenario = null

        // 3) Si el usuario (ya sin sesión) abre un Intent con extras privados NUEVA_RECETA, NO navega al detalle
        val intentObsoleto = Intent(context, MainActivity::class.java).apply {
            putExtra(NotificacionPushParser.CLAVE_RECETA_ID, "receta-comunitaria-1")
            putExtra(NotificacionPushParser.CLAVE_TIPO, "NUEVA_RECETA")
        }
        scenario = ActivityScenario.launch(intentObsoleto)
        composeRule.waitForIdle()
        esperarTexto("Explorar como visitante")
        composeRule.onNodeWithText("Explorar como visitante").assertIsDisplayed()
        assertTrue(fcmRepository.llamadasProcesarPendiente >= 1)
    }
}
