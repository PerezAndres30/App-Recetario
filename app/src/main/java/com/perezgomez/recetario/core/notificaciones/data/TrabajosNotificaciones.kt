package com.perezgomez.recetario.core.notificaciones.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import com.perezgomez.recetario.core.domain.error.UnauthorizedException
import dagger.hilt.android.EntryPointAccessors

private const val MAX_INTENTOS = 3

private fun resultado(r: Result<*>, intento: Int): ListenableWorker.Result = when {
    r.isSuccess -> ListenableWorker.Result.success()
    // Sesión vencida: no tiene caso reintentar; se revisará de nuevo en el siguiente ciclo.
    r.exceptionOrNull() is UnauthorizedException -> ListenableWorker.Result.success()
    intento < MAX_INTENTOS -> ListenableWorker.Result.retry()
    else -> ListenableWorker.Result.success()
}

/** Cada ~30 min: revisa si a alguna receta del usuario le dieron likes nuevos. */
class LikesWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): ListenableWorker.Result {
        val entrada = EntryPointAccessors.fromApplication(applicationContext, NotificacionesEntryPoint::class.java)
        return resultado(entrada.revisarLikes()(), runAttemptCount)
    }
}

/** Una vez al día: sugiere una receta de las categorías favoritas del usuario. */
class RecomendacionWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): ListenableWorker.Result {
        val entrada = EntryPointAccessors.fromApplication(applicationContext, NotificacionesEntryPoint::class.java)
        return resultado(entrada.recomendarReceta()(), runAttemptCount)
    }
}
