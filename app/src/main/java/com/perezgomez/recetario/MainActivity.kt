package com.perezgomez.recetario

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.perezgomez.recetario.core.navigation.AppNavHost
import com.perezgomez.recetario.core.navigation.Rutas
import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import com.perezgomez.recetario.features.recetas.domain.tts.RecetaTtsService
import com.perezgomez.recetario.ui.theme.RecetarioTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    // Android 13+ exige permiso para notificar. Si el usuario lo niega, simplemente no se muestran avisos.
    private val permisoNotificaciones =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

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

        // Si hay sesión guardada se abre Home ("Mis recetas") directamente.
        // Si no hay sesión, se muestra la pantalla de bienvenida (Figma Frame 18).
        val inicio = if (authRepository.haySesion()) Rutas.HOME else Rutas.BIENVENIDA

        setContent {
            RecetarioTheme {
                AppNavHost(
                    startDestination = inicio,
                    authRepository = authRepository,
                )
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) {
            recetaTtsService.liberar()
        }
        super.onDestroy()
    }
}
