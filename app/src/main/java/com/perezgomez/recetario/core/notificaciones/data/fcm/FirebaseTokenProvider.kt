package com.perezgomez.recetario.core.notificaciones.data.fcm

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.perezgomez.recetario.core.domain.error.AppException
import com.perezgomez.recetario.core.notificaciones.domain.fcm.FcmTokenProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.tasks.await

/**
 * Obtiene el token FCM actual mediante Firebase Messaging sin registrar nunca el token en logs.
 */
@Singleton
class FirebaseTokenProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) : FcmTokenProvider {

    override suspend fun obtenerTokenActual(): Result<String> = runCatching {
        asegurarFirebaseInicializado()
        val token = FirebaseMessaging.getInstance().token.await().trim()
        if (token.length < 10) {
            throw AppException("No se pudo obtener un token FCM válido.")
        }
        token
    }

    override suspend fun eliminarTokenLocal(): Result<Unit> = runCatching {
        asegurarFirebaseInicializado()
        FirebaseMessaging.getInstance().deleteToken().await()
    }

    private fun asegurarFirebaseInicializado() {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
                ?: throw AppException("Firebase no está inicializado en este dispositivo.")
        }
    }
}
