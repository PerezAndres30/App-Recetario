package com.perezgomez.recetario.core.notificaciones.domain.fcm

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Canal reactivo de destino de navegación originado por una notificación push.
 * Desacopla la recepción de `Intent` en `MainActivity` de la navegación Compose en `AppNavHost`.
 */
@Singleton
class NotificacionNavBus @Inject constructor() {

    private val _destinoPendiente = MutableStateFlow<DestinoNotificacion?>(null)
    val destinoPendiente: StateFlow<DestinoNotificacion?> = _destinoPendiente.asStateFlow()

    fun publicar(destino: DestinoNotificacion) {
        _destinoPendiente.value = destino
    }

    fun publicarDesdeExtras(recetaId: String?, tipo: String? = null): Boolean {
        val destino = NotificacionPushParser.resolverDestino(recetaId = recetaId, tipo = tipo) ?: return false
        _destinoPendiente.value = destino
        return true
    }

    fun consumir(destino: DestinoNotificacion) {
        _destinoPendiente.update { actual -> if (actual == destino) null else actual }
    }
}
