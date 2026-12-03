package com.perezgomez.recetario.features.auth.data.datasources.local

import android.content.Context
import com.perezgomez.recetario.features.auth.domain.entities.RolUsuario
import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.auth.domain.repositories.SessionStorage
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class SharedPrefsSessionStorage @Inject constructor(
    @ApplicationContext context: Context,
) : SessionStorage {

    private val prefs = context.applicationContext
        .getSharedPreferences(NOMBRE_ARCHIVO, Context.MODE_PRIVATE)

    override fun guardarSesion(token: String, usuario: Usuario) {
        prefs.edit()
            .putString(KEY_TOKEN, token)
            .putString(KEY_ID, usuario.id)
            .putString(KEY_NOMBRE, usuario.nombre)
            .putString(KEY_CORREO, usuario.correo)
            .putString(KEY_ROL, usuario.rol.name)
            .apply()
    }

    override fun token(): String? = prefs.getString(KEY_TOKEN, null)

    override fun usuario(): Usuario? {
        val id = prefs.getString(KEY_ID, null) ?: return null
        return Usuario(
            id = id,
            nombre = prefs.getString(KEY_NOMBRE, "").orEmpty(),
            correo = prefs.getString(KEY_CORREO, "").orEmpty(),
            rol = RolUsuario.fromRaw(prefs.getString(KEY_ROL, null)),
        )
    }

    override fun limpiar() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val NOMBRE_ARCHIVO = "sesion"
        const val KEY_TOKEN = "token"
        const val KEY_ID = "usuario_id"
        const val KEY_NOMBRE = "usuario_nombre"
        const val KEY_CORREO = "usuario_correo"
        const val KEY_ROL = "usuario_rol"
    }
}
