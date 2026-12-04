package com.perezgomez.recetario.core.notificaciones.data.fcm

import android.content.Context
import com.perezgomez.recetario.core.notificaciones.domain.fcm.FcmTokenStorage
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Almacén privado en `SharedPreferences` para deduplicar registros de token FCM
 * y garantizar el aislamiento correcto entre cuentas en el mismo dispositivo.
 */
@Singleton
class SharedPrefsFcmTokenStorage @Inject constructor(
    @ApplicationContext context: Context,
) : FcmTokenStorage {

    private val prefs = context.getSharedPreferences(NOMBRE_PREFS, Context.MODE_PRIVATE)

    override fun tokenRegistrado(): String? =
        prefs.getString(CLAVE_TOKEN_REGISTRADO, null)?.takeIf { it.isNotBlank() }

    override fun usuarioAsociado(): String? =
        prefs.getString(CLAVE_USUARIO_ASOCIADO, null)?.takeIf { it.isNotBlank() }

    override fun ultimoTokenConocido(): String? =
        prefs.getString(CLAVE_ULTIMO_TOKEN, null)?.takeIf { it.isNotBlank() }

    override fun invalidacionPendiente(): Boolean =
        prefs.getBoolean(CLAVE_INVALIDACION_PENDIENTE, false)

    override fun guardarUltimoTokenConocido(token: String) {
        prefs.edit().putString(CLAVE_ULTIMO_TOKEN, token.trim()).apply()
    }

    override fun limpiarUltimoTokenConocido() {
        prefs.edit().remove(CLAVE_ULTIMO_TOKEN).apply()
    }

    override fun marcarRegistrado(userId: String, token: String) {
        prefs.edit()
            .putString(CLAVE_USUARIO_ASOCIADO, userId)
            .putString(CLAVE_TOKEN_REGISTRADO, token.trim())
            .putString(CLAVE_ULTIMO_TOKEN, token.trim())
            .putBoolean(CLAVE_INVALIDACION_PENDIENTE, false)
            .apply()
    }

    override fun marcarInvalidacionPendiente(pendiente: Boolean) {
        prefs.edit().putBoolean(CLAVE_INVALIDACION_PENDIENTE, pendiente).apply()
    }

    override fun limpiarRegistro() {
        prefs.edit()
            .remove(CLAVE_USUARIO_ASOCIADO)
            .remove(CLAVE_TOKEN_REGISTRADO)
            .apply()
    }

    private companion object {
        const val NOMBRE_PREFS = "recetario_fcm_prefs"
        const val CLAVE_TOKEN_REGISTRADO = "token_registrado"
        const val CLAVE_USUARIO_ASOCIADO = "usuario_asociado"
        const val CLAVE_ULTIMO_TOKEN = "ultimo_token"
        const val CLAVE_INVALIDACION_PENDIENTE = "invalidacion_pendiente"
    }
}
