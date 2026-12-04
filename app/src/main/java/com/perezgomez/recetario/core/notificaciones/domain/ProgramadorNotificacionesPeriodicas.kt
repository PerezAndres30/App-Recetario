package com.perezgomez.recetario.core.notificaciones.domain

/** Contrato de dominio para programar revisiones periódicas de notificaciones en segundo plano. */
interface ProgramadorNotificacionesPeriodicas {
    fun programar()
}
