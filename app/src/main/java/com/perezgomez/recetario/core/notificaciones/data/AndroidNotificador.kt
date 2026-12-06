package com.perezgomez.recetario.core.notificaciones.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.perezgomez.recetario.MainActivity
import com.perezgomez.recetario.R
import com.perezgomez.recetario.core.notificaciones.domain.LikeNuevo
import com.perezgomez.recetario.core.notificaciones.domain.NotificadorSistema
import com.perezgomez.recetario.core.notificaciones.domain.fcm.NotificacionPushParser
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/** Notificaciones del sistema: salen en la barra del teléfono con la app abierta, en segundo plano o cerrada. */
@Singleton
class AndroidNotificador @Inject constructor(
    @ApplicationContext private val context: Context,
) : NotificadorSistema {

    override fun inicializarCanales() {
        crearCanales()
    }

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
                recetaId = like.recetaId,
                tipo = "LIKE",
                prioridad = NotificationCompat.PRIORITY_DEFAULT,
            )
        } else {
            val suma = nuevos.sumOf { it.nuevos }
            mostrar(
                id = ID_RESUMEN_LIKES,
                canal = CANAL_LIKES,
                titulo = "Tus recetas recibieron $suma likes nuevos",
                texto = nuevos.joinToString(", ") { "«${it.titulo}»" },
                recetaId = null,
                tipo = "LIKE",
                prioridad = NotificationCompat.PRIORITY_DEFAULT,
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
            recetaId = receta.id,
            tipo = "NUEVA_RECETA",
            prioridad = NotificationCompat.PRIORITY_DEFAULT,
        )
    }

    override fun avisarNuevaReceta(recetaId: String?, titulo: String, cuerpo: String) {
        if (!puedeNotificar()) return
        crearCanales()
        val idNotificacion = ID_BASE_NUEVA_RECETA + abs((recetaId ?: titulo).hashCode() % 10_000)
        mostrar(
            id = idNotificacion,
            canal = CANAL_NUEVAS_RECETAS,
            titulo = titulo,
            texto = cuerpo,
            recetaId = recetaId,
            tipo = "NUEVA_RECETA",
            prioridad = NotificationCompat.PRIORITY_HIGH,
        )
    }

    override fun avisarPushLike(recetaId: String?, titulo: String, cuerpo: String) {
        if (!puedeNotificar()) return
        crearCanales()
        val idNotificacion = ID_BASE_PUSH_LIKE + abs((recetaId ?: titulo).hashCode() % 10_000)
        mostrar(
            id = idNotificacion,
            canal = CANAL_LIKES,
            titulo = titulo,
            texto = cuerpo,
            recetaId = recetaId,
            tipo = "LIKE",
            prioridad = NotificationCompat.PRIORITY_HIGH,
        )
    }

    override fun cancelarTodas() {
        runCatching { NotificationManagerCompat.from(context).cancelAll() }
    }

    private fun mostrar(
        id: Int,
        canal: String,
        titulo: String,
        texto: String,
        recetaId: String?,
        tipo: String?,
        prioridad: Int,
    ) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!recetaId.isNullOrBlank()) {
                putExtra(NotificacionPushParser.CLAVE_RECETA_ID, recetaId)
            }
            if (!tipo.isNullOrBlank()) {
                putExtra(NotificacionPushParser.CLAVE_TIPO, tipo)
            }
        }
        val abrirApp = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notificacion = NotificationCompat.Builder(context, canal)
            .setSmallIcon(R.drawable.ic_notificacion)
            .setContentTitle(titulo)
            .setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setContentIntent(abrirApp)
            .setAutoCancel(true)
            .setPriority(prioridad)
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
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CANAL_NUEVAS_RECETAS,
                "Nuevas recetas",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Avisos cuando un cocinero que sigues publica una nueva receta."
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(CANAL_LIKES, "Likes en tus recetas", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Avisos cuando a alguien le gusta una receta tuya." },
        )
        manager.createNotificationChannel(
            NotificationChannel(CANAL_RECOMENDACIONES, "Recomendaciones", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Recetas sugeridas y novedades de cocineros que sigues." },
        )
    }

    companion object {
        const val CANAL_NUEVAS_RECETAS = "nuevas_recetas"
        const val CANAL_LIKES = "likes"
        const val CANAL_RECOMENDACIONES = "recomendaciones"
        private const val ID_RESUMEN_LIKES = 1000
        private const val ID_RECOMENDACION = 1001
        private const val ID_BASE_NUEVA_RECETA = 20_000
        private const val ID_BASE_PUSH_LIKE = 30_000
    }
}
