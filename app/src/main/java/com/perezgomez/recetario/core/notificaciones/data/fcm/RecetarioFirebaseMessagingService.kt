package com.perezgomez.recetario.core.notificaciones.data.fcm

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.perezgomez.recetario.core.notificaciones.domain.fcm.ActualizarTokenFcmUseCase
import com.perezgomez.recetario.core.notificaciones.domain.fcm.NotificacionPushParser
import com.perezgomez.recetario.core.notificaciones.domain.fcm.ProcesarNotificacionPushUseCase
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Servicio receptor de Firebase Cloud Messaging.
 *
 * - `onNewToken`: actualiza y sincroniza el token renovado sin exponerlo en logs.
 * - `onMessageReceived`: interpreta el payload oficial de `Api_Recetario/main` y muestra la
 *   notificación en el canal correspondiente evitando duplicados con WorkManager.
 */
@AndroidEntryPoint
class RecetarioFirebaseMessagingService : FirebaseMessagingService() {

    @Inject
    lateinit var actualizarTokenFcmUseCase: ActualizarTokenFcmUseCase

    @Inject
    lateinit var procesarNotificacionPushUseCase: ProcesarNotificacionPushUseCase

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        serviceScope.launch {
            actualizarTokenFcmUseCase(token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val push = NotificacionPushParser.parsear(
            data = message.data,
            tituloRemoto = message.notification?.title,
            cuerpoRemoto = message.notification?.body,
            canalOrigen = message.notification?.channelId,
        )
        procesarNotificacionPushUseCase(push)
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
