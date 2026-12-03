package com.perezgomez.recetario.core.notificaciones.domain.fcm

import com.perezgomez.recetario.core.notificaciones.domain.NotificacionesPrefs
import com.perezgomez.recetario.core.notificaciones.domain.NotificadorSistema
import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import javax.inject.Inject

/**
 * Procesa una notificación push recibida por `FirebaseMessagingService.onMessageReceived`:
 * - Deduplica entregas repetidas en una ventana corta.
 * - Coordina con `NotificacionesPrefs` para evitar que WorkManager vuelva a notificar el mismo evento.
 * - Despacha la notificación del sistema por el canal correspondiente con deep-link al detalle.
 */
class ProcesarNotificacionPushUseCase @Inject constructor(
    private val notificador: NotificadorSistema,
    private val prefs: NotificacionesPrefs,
    private val authRepository: AuthRepository,
) {
    operator fun invoke(
        push: NotificacionPush,
        ahoraMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val usuario = authRepository.usuarioActual()
        val puedeRecibirPushSeguimiento =
            authRepository.haySesion() && usuario?.rol?.puedeRecibirNotificacionesSeguimiento == true

        // Los visitantes sin registro no reciben notificaciones relacionadas con seguimiento ni likes privados.
        if (!puedeRecibirPushSeguimiento) {
            return false
        }

        val claveDeduplicacion = "${push.tipo.name}:${push.recetaId ?: push.titulo}"
        if (prefs.yaNotificadoPushReciente(claveDeduplicacion, VENTANA_DEDUPLICACION_MS, ahoraMs)) {
            return false
        }
        prefs.registrarPushReciente(claveDeduplicacion, ahoraMs)

        val userId = usuario?.id
        when (push.tipo) {
            TipoNotificacionPush.NUEVA_RECETA -> {
                // Evita que RecomendacionWorker (WorkManager) recomiende duplicadamente la misma receta.
                if (userId != null && !push.recetaId.isNullOrBlank()) {
                    val actuales = prefs.recomendadas(userId)
                    if (push.recetaId !in actuales) {
                        prefs.guardarRecomendadas(userId, actuales + push.recetaId)
                    }
                }
                notificador.avisarNuevaReceta(
                    recetaId = push.recetaId,
                    titulo = push.titulo,
                    cuerpo = push.cuerpo,
                )
            }
            TipoNotificacionPush.LIKE -> {
                // Ajusta la línea base local para que LikesWorker no repita el aviso de este mismo like.
                if (userId != null && !push.recetaId.isNullOrBlank()) {
                    val conocidos = prefs.likesConocidos(userId)
                    if (conocidos != null) {
                        val actualizado = conocidos.toMutableMap()
                        actualizado[push.recetaId] = (actualizado[push.recetaId] ?: 0) + 1
                        prefs.guardarLikesConocidos(userId, actualizado)
                    }
                }
                notificador.avisarPushLike(
                    recetaId = push.recetaId,
                    titulo = push.titulo,
                    cuerpo = push.cuerpo,
                )
            }
            TipoNotificacionPush.DESCONOCIDO -> {
                notificador.avisarNuevaReceta(
                    recetaId = push.recetaId,
                    titulo = push.titulo,
                    cuerpo = push.cuerpo,
                )
            }
        }
        return true
    }

    companion object {
        const val VENTANA_DEDUPLICACION_MS = 30_000L
    }
}
