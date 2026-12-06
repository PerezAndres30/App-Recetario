package com.perezgomez.recetario

import android.app.Application
import com.perezgomez.recetario.core.hardware.storage.domain.LimpiarTemporalesFotosUseCase
import com.perezgomez.recetario.core.notificaciones.domain.InicializarCanalesNotificacionUseCase
import com.perezgomez.recetario.core.notificaciones.domain.ProgramarNotificacionesUseCase
import dagger.hilt.android.HiltAndroidApp
import java.util.concurrent.Executors
import javax.inject.Inject

@HiltAndroidApp
class RecetarioApp : Application() {

    @Inject
    lateinit var programarNotificacionesUseCase: ProgramarNotificacionesUseCase

    @Inject
    lateinit var inicializarCanalesNotificacionUseCase: InicializarCanalesNotificacionUseCase

    @Inject
    lateinit var limpiarTemporalesFotosUseCase: LimpiarTemporalesFotosUseCase

    override fun onCreate() {
        super.onCreate()
        // Crea de inmediato los canales del sistema (nuevas_recetas, likes y recomendaciones) para FCM en segundo plano.
        inicializarCanalesNotificacionUseCase()
        // Con KEEP no se duplican: si ya estaban programadas, no se reinician.
        programarNotificacionesUseCase()
        // Depura en segundo plano archivos temporales huérfanos de sesiones anteriores.
        Executors.newSingleThreadExecutor().execute {
            limpiarTemporalesFotosUseCase()
        }
    }
}
