package com.perezgomez.recetario.core.notificaciones.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.perezgomez.recetario.core.notificaciones.domain.ProgramadorNotificacionesPeriodicas
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Programa las revisiones en segundo plano con WorkManager: sobreviven al cierre de la app y al reinicio
 * del teléfono. Los workers no hacen nada si no hay sesión iniciada.
 */
@Singleton
class ProgramadorNotificaciones @Inject constructor(
    @ApplicationContext private val context: Context,
) : ProgramadorNotificacionesPeriodicas {
    override fun programar() {
        val conRed = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val manager = WorkManager.getInstance(context)

        manager.enqueueUniquePeriodicWork(
            TRABAJO_LIKES,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<LikesWorker>(30, TimeUnit.MINUTES).setConstraints(conRed).build(),
        )
        manager.enqueueUniquePeriodicWork(
            TRABAJO_RECOMENDACION,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<RecomendacionWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(1, TimeUnit.HOURS)
                .setConstraints(conRed)
                .build(),
        )
    }

    companion object {
        const val TRABAJO_LIKES = "notificaciones-likes"
        const val TRABAJO_RECOMENDACION = "notificaciones-recomendacion"
    }
}
