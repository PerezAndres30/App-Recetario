package com.perezgomez.recetario.core.notificaciones.data

import android.content.Context
import com.perezgomez.recetario.core.notificaciones.domain.NotificacionesPrefs
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import org.json.JSONObject

@Singleton
class SharedPrefsNotificacionesPrefs @Inject constructor(
    @ApplicationContext context: Context,
) : NotificacionesPrefs {

    private val prefs = context.getSharedPreferences("notificaciones", Context.MODE_PRIVATE)

    override fun likesConocidos(userId: String): Map<String, Int>? {
        val texto = prefs.getString("likes_$userId", null) ?: return null
        return runCatching {
            val json = JSONObject(texto)
            json.keys().asSequence().associateWith { json.getInt(it) }
        }.getOrNull()
    }

    override fun guardarLikesConocidos(userId: String, likes: Map<String, Int>) {
        prefs.edit().putString("likes_$userId", JSONObject(likes).toString()).apply()
    }

    override fun recomendadas(userId: String): Set<String> =
        prefs.getStringSet("reco_$userId", emptySet()).orEmpty().toSet()

    override fun guardarRecomendadas(userId: String, ids: Set<String>) {
        prefs.edit().putStringSet("reco_$userId", ids.toSet()).apply()
    }

    override fun yaNotificadoPushReciente(clave: String, ventanaMs: Long, ahoraMs: Long): Boolean {
        val ultimo = prefs.getLong("push_ts_$clave", -1L)
        if (ultimo <= 0L) return false
        return (ahoraMs - ultimo) in 0L..ventanaMs
    }

    override fun registrarPushReciente(clave: String, ahoraMs: Long) {
        prefs.edit().putLong("push_ts_$clave", ahoraMs).apply()
    }
}
