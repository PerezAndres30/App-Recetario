package com.perezgomez.recetario.core.notificaciones.domain.fcm

import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

/** Gestiona los destinos deep-link emitidos al pulsar notificaciones push. */
class GestionarDestinoNotificacionUseCase @Inject constructor(
    private val notificacionNavBus: NotificacionNavBus,
) {
    val destinoPendiente: StateFlow<DestinoNotificacion?>
        get() = notificacionNavBus.destinoPendiente

    fun publicarDesdeExtras(recetaId: String?, tipo: String? = null): Boolean =
        notificacionNavBus.publicarDesdeExtras(recetaId = recetaId, tipo = tipo)

    fun consumir(destino: DestinoNotificacion) =
        notificacionNavBus.consumir(destino)
}
