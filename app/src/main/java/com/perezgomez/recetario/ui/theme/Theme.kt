package com.perezgomez.recetario.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * Paleta cromática editorial gastronómica aprobada en Figma.
 *
 * Mantiene de manera fija el tema claro editorial, independientemente
 * de la configuración clara u oscura del dispositivo, cumpliendo con los
 * criterios de contraste WCAG AA:
 * - Fondo general: #FFF8E9
 * - Encabezados y elementos activos: #92233F
 * - Texto principal y campos de entrada: #302328
 * - Texto secundario e iconos inactivos: #70555B
 * - Rosa decorativo: #F8B9CB
 * - Bordes: #E5CDBF
 * - Texto sobre botones rojo cereza: #FFFFFF
 */
private val EditorialColorScheme = lightColorScheme(
    primary = RojoCereza,
    onPrimary = Color.White,
    primaryContainer = RosaFresaSuave,
    onPrimaryContainer = RojoCereza,
    secondary = RojoCereza,
    onSecondary = Color.White,
    secondaryContainer = CremaCalida,
    onSecondaryContainer = TextoPrincipal,
    tertiary = Durazno,
    onTertiary = TextoPrincipal,
    tertiaryContainer = AmarilloSuave,
    onTertiaryContainer = TextoPrincipal,
    background = CremaVainilla,
    onBackground = TextoPrincipal,
    surface = CremaPapel,
    onSurface = TextoPrincipal,
    surfaceVariant = CremaCalida,
    onSurfaceVariant = TextoSecundario,
    outline = BordeEditorial,
    outlineVariant = RosaFresa,
    error = RojoError,
    onError = Color.White,
    errorContainer = RosaErrorFondo,
    onErrorContainer = RojoError,
)

@Composable
fun RecetarioTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, view)
                // Garantizar iconos oscuros legibles en la barra de estado y de navegación sobre fondo claro #FFF8E9
                insetsController.isAppearanceLightStatusBars = true
                insetsController.isAppearanceLightNavigationBars = true
            }
        }
    }

    MaterialTheme(
        colorScheme = EditorialColorScheme,
        typography = RecetarioTypography,
        shapes = RecetarioShapes,
        content = content,
    )
}
