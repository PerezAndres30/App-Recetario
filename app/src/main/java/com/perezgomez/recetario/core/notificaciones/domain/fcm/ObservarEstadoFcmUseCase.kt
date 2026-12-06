package com.perezgomez.recetario.core.notificaciones.domain.fcm

import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

/** Expone de forma reactiva el estado de sincronización FCM sin acoplar ViewModels al repositorio. */
class ObservarEstadoFcmUseCase @Inject constructor(
    private val dispositivoFcmRepository: DispositivoFcmRepository,
) {
    operator fun invoke(): StateFlow<EstadoRegistroFcm> =
        dispositivoFcmRepository.estadoSincronizacion
}
