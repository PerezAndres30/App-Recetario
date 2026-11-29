package com.perezgomez.recetario

import android.app.Application
import com.perezgomez.recetario.core.notificaciones.data.ProgramadorNotificaciones
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class RecetarioApp : Application() {

    @Inject
    lateinit var programadorNotificaciones: ProgramadorNotificaciones

    override fun onCreate() {
        super.onCreate()
        // Con KEEP no se duplican: si ya estaban programadas, no se reinician.
        programadorNotificaciones.programar()
    }
}
