package com.perezgomez.recetario.core.notificaciones.domain

import javax.inject.Inject

/** Programa las revisiones periódicas en segundo plano (WorkManager) mediante su abstracción de dominio. */
class ProgramarNotificacionesUseCase @Inject constructor(
    private val programador: ProgramadorNotificacionesPeriodicas,
) {
    operator fun invoke() = programador.programar()
}
