package com.perezgomez.recetario.core.notificaciones.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.perezgomez.recetario.R
import com.perezgomez.recetario.core.notificaciones.domain.LikeNuevo
import com.perezgomez.recetario.core.notificaciones.domain.NotificadorSistema
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Notificaciones del sistema: salen en la barra del teléfono aunque la app esté cerrada. */
@Singleton
class AndroidNotificador @Inject constructor(
    @ApplicationContext private val context: Context,
) : NotificadorSistema {

    override fun avisarLikes(nuevos: List<LikeNuevo>) {
        if (!puedeNotificar() || nuevos.isEmpty()) return
        crearCanales()

        if (nuevos.size == 1) {
            val like = nuevos.first()
            val titulo = if (like.nuevos == 1) "A alguien le gustó tu receta" else "A ${like.nuevos} personas les gustó tu receta"
            mostrar(
                id = like.recetaId.hashCode(),
                canal = CANAL_LIKES,
                titulo = titulo,
                texto = "«${like.titulo}» ya tiene ${like.total} ${if (like.total == 1) "like" else "likes"}.",
            )
        } else {
            val suma = nuevos.sumOf { it.nuevos }
            mostrar(
                id = ID_RESUMEN_LIKES,
                canal = CANAL_LIKES,
                titulo = "Tus recetas recibieron $suma likes nuevos",
                texto = nuevos.joinToString(", ") { "«${it.titulo}»" },
            )
        }
    }

    override fun avisarRecomendacion(receta: Receta) {
        if (!puedeNotificar()) return
        crearCanales()
        mostrar(
            id = ID_RECOMENDACION,
            canal = CANAL_RECOMENDACIONES,
            titulo = "Te puede gustar: ${receta.titulo}",
            texto = "Porque te gustan las recetas de ${receta.categoria}.",
        )
    }

    private fun mostrar(id: Int, canal: String, titulo: String, texto: String) {
        val abrirApp = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.let { PendingIntent.getActivity(context, id, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }

        val notificacion = NotificationCompat.Builder(context, canal)
            .setSmallIcon(R.drawable.ic_notificacion)
            .setContentTitle(titulo)
            .setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setContentIntent(abrirApp)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(id, notificacion)
        } catch (_: SecurityException) {
            // El usuario quitó el permiso justo ahora: no hay nada que mostrar.
        }
    }

    private fun puedeNotificar(): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun crearCanales() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CANAL_LIKES, "Likes en tus recetas", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Avisos cuando a alguien le gusta una receta tuya." },
        )
        manager.createNotificationChannel(
            NotificationChannel(CANAL_RECOMENDACIONES, "Recomendaciones", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Recetas sugeridas según las categorías que te gustan." },
        )
    }

    private companion object {
        const val CANAL_LIKES = "likes"
        const val CANAL_RECOMENDACIONES = "recomendaciones"
        const val ID_RESUMEN_LIKES = 1000
        const val ID_RECOMENDACION = 1001
    }
}
