package com.perezgomez.recetario.core.hardware.vibracion.data

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.perezgomez.recetario.core.hardware.vibracion.domain.VibradorEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implementación Android de [VibradorEngine] compatible con API 24+
 * mediante [VibratorManager] (API 31+) y [Vibrator] (API 24-30).
 */
@Singleton
class AndroidVibradorEngine @Inject constructor(
    @ApplicationContext context: Context,
) : VibradorEngine {

    private val vibrator: Vibrator? = obtenerVibrator(context.applicationContext)

    override fun tieneVibrador(): Boolean = vibrator?.hasVibrator() == true

    @Suppress("DEPRECATION")
    override fun vibrarAlertaTemporizador() {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return

        val patron = longArrayOf(0L, 400L, 200L, 400L, 200L, 600L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            v.vibrate(VibrationEffect.createWaveform(patron, -1))
        } else {
            v.vibrate(patron, -1)
        }
    }

    override fun cancelar() {
        vibrator?.cancel()
    }

    @Suppress("DEPRECATION")
    private fun obtenerVibrator(appContext: Context): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
}
