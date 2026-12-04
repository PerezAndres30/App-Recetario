package com.perezgomez.recetario.core.notificaciones.domain

import javax.inject.Inject

/** Inicializa los canales de notificación del sistema (Android 8+). */
class InicializarCanalesNotificacionUseCase @Inject constructor(
    private val notificadorSistema: NotificadorSistema,
) {
    operator fun invoke() = notificadorSistema.inicializarCanales()
}
