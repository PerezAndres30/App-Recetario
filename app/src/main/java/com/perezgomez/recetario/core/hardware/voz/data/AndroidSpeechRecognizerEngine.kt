package com.perezgomez.recetario.core.hardware.voz.data

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.perezgomez.recetario.core.hardware.voz.domain.ComandoVoz
import com.perezgomez.recetario.core.hardware.voz.domain.ComandoVozParser
import com.perezgomez.recetario.core.hardware.voz.domain.EstadoVoz
import com.perezgomez.recetario.core.hardware.voz.domain.ReconocedorVozEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Implementación Android de [ReconocedorVozEngine] basada en [SpeechRecognizer].
 * Todas las llamadas al framework se ejecutan en el hilo principal y los recursos
 * se liberan explícitamente con [liberar].
 */
@Singleton
class AndroidSpeechRecognizerEngine @Inject constructor(
    @ApplicationContext private val context: Context,
) : ReconocedorVozEngine {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val _estado = MutableStateFlow(
        EstadoVoz(disponible = SpeechRecognizer.isRecognitionAvailable(appContext)),
    )
    override val estado: StateFlow<EstadoVoz> = _estado.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private var onComandoListener: ((ComandoVoz) -> Unit)? = null

    override fun esDisponible(): Boolean {
        val disponible = SpeechRecognizer.isRecognitionAvailable(appContext)
        _estado.update { it.copy(disponible = disponible) }
        return disponible
    }

    override fun setOnComandoListener(listener: ((ComandoVoz) -> Unit)?) {
        onComandoListener = listener
    }

    override fun iniciarEscucha() {
        val tienePermiso = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

        if (!tienePermiso) {
            _estado.update {
                it.copy(
                    escuchando = false,
                    permisoDenegado = true,
                    error = "Se requiere permiso de micrófono para usar comandos de voz.",
                )
            }
            return
        }

        if (!esDisponible()) {
            _estado.update {
                it.copy(
                    disponible = false,
                    escuchando = false,
                    error = "El reconocimiento de voz no está disponible en este dispositivo.",
                )
            }
            return
        }

        mainHandler.post {
            iniciarEnHiloPrincipal()
        }
    }

    override fun detenerEscucha() {
        mainHandler.post {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
            _estado.update { it.copy(escuchando = false) }
        }
    }

    override fun registrarPermisoDenegado(permanente: Boolean) {
        _estado.update {
            it.copy(
                escuchando = false,
                permisoDenegado = true,
                requiereAjustes = permanente,
                error = if (permanente) {
                    "Permiso de micrófono denegado permanentemente. Habilítalo en Ajustes."
                } else {
                    "Permiso de micrófono rechazado. Puedes seguir usando los botones manuales."
                },
            )
        }
    }

    override fun limpiarError() {
        _estado.update { it.copy(error = null) }
    }

    override fun liberar() {
        mainHandler.post {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
            speechRecognizer = null
            _estado.update { it.copy(escuchando = false) }
        }
    }

    private fun iniciarEnHiloPrincipal() {
        val recognizer = speechRecognizer ?: SpeechRecognizer.createSpeechRecognizer(appContext).also {
            it.setRecognitionListener(crearListener())
            speechRecognizer = it
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }

        _estado.update {
            it.copy(
                escuchando = true,
                permisoDenegado = false,
                requiereAjustes = false,
                error = null,
            )
        }
        recognizer.startListening(intent)
    }

    private fun crearListener(): RecognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() {
            _estado.update { it.copy(escuchando = false) }
        }

        override fun onError(error: Int) {
            val mensaje = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No se reconoció el comando. Di \"Continuar\" o \"Repetir\"."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permiso de micrófono requerido."
                SpeechRecognizer.ERROR_AUDIO -> "No se pudo acceder al micrófono."
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Error de red en el reconocimiento de voz."
                else -> "No se pudo procesar el comando de voz."
            }
            _estado.update {
                it.copy(
                    escuchando = false,
                    permisoDenegado = error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
                    error = mensaje,
                )
            }
        }

        override fun onResults(results: Bundle?) {
            val candidatos = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val comando = candidatos.firstNotNullOfOrNull { ComandoVozParser.parsear(it) }
            val textoReconocido = candidatos.firstOrNull()

            _estado.update {
                it.copy(
                    escuchando = false,
                    ultimoComando = comando,
                    ultimoTexto = textoReconocido,
                    error = if (comando == null) {
                        "Comando no reconocido (${textoReconocido ?: "sin texto"}). Di \"Continuar\" o \"Repetir\"."
                    } else {
                        null
                    },
                )
            }

            if (comando != null) {
                onComandoListener?.invoke(comando)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }
}
