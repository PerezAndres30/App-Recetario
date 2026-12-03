package com.perezgomez.recetario

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import com.perezgomez.recetario.core.navigation.AppNavHost
import com.perezgomez.recetario.core.navigation.Rutas
import com.perezgomez.recetario.core.notificaciones.domain.fcm.NotificacionPushParser
import com.perezgomez.recetario.core.notificaciones.presentation.FcmSesionViewModel
import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import com.perezgomez.recetario.features.recetas.domain.tts.RecetaTtsService
import com.perezgomez.recetario.ui.theme.RecetarioTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val fcmSesionViewModel: FcmSesionViewModel by viewModels()

    // Android 13+ exige permiso para notificar. Si el usuario lo concede, aseguramos canales y sincronizamos FCM.
    private val permisoNotificaciones =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
            if (concedido) {
                fcmSesionViewModel.onPermisoNotificacionesConcedido()
            }
        }

    private fun pedirPermisoNotificaciones(savedInstanceState: Bundle?) {
        if (savedInstanceState != null || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val concedido = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!concedido) permisoNotificaciones.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Inject
    lateinit var authRepository: AuthRepository

    @Inject
    lateinit var recetaTtsService: RecetaTtsService

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
        )
        pedirPermisoNotificaciones(savedInstanceState)
        if (savedInstanceState == null) {
            procesarIntentNotificacion(intent)
        }

        // Navegación inicial directa según el rol autenticado (sin redirecciones innecesarias):
        // - Sin sesión -> Bienvenida
        // - Cocinero -> Mis recetas (HOME)
        // - Explorador -> Explorar recetas (EXPLORAR)
        val inicio = when {
            !authRepository.haySesion() -> Rutas.BIENVENIDA
            authRepository.usuarioActual()?.rol?.puedeGestionarRecetas == true -> Rutas.HOME
            else -> Rutas.EXPLORAR
        }

        setContent {
            RecetarioTheme {
                AppNavHost(
                    startDestination = inicio,
                    authRepository = authRepository,
                    fcmSesionViewModel = fcmSesionViewModel,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        procesarIntentNotificacion(intent)
    }

    private fun procesarIntentNotificacion(intent: Intent?) {
        val extras = intent?.extras ?: return
        val recetaId = extras.getString(NotificacionPushParser.CLAVE_RECETA_ID)
        val tipo = extras.getString(NotificacionPushParser.CLAVE_TIPO)
        if (fcmSesionViewModel.procesarExtrasNotificacion(recetaId = recetaId, tipo = tipo)) {
            intent.removeExtra(NotificacionPushParser.CLAVE_RECETA_ID)
            intent.removeExtra(NotificacionPushParser.CLAVE_TIPO)
        }
    }

    override fun onDestroy() {
        if (isFinishing) {
            recetaTtsService.liberar()
        }
        super.onDestroy()
    }
}
