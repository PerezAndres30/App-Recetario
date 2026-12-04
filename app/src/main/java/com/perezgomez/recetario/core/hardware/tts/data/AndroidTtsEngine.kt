package com.perezgomez.recetario.core.hardware.tts.data

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.perezgomez.recetario.BuildConfig
import com.perezgomez.recetario.core.hardware.tts.domain.TtsEngine
import com.perezgomez.recetario.core.hardware.tts.domain.TtsEventListener
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implementación nativa de [TtsEngine] utilizando [android.speech.tts.TextToSpeech].
 * Administra el ciclo de vida del sintetizador, la configuración en idioma español,
 * la propagación de eventos mediante [UtteranceProgressListener] y la liberación de recursos.
 */
@Singleton
class AndroidTtsEngine @Inject constructor(
    @ApplicationContext private val context: Context,
) : TtsEngine, TextToSpeech.OnInitListener {

    private val tag = "RecetarioTTS"
    private val lock = Any()

    @Volatile
    private var tts: TextToSpeech? = null
    @Volatile
    private var inicializado = false
    @Volatile
    private var listener: TtsEventListener? = null

    // Almacena una petición pendiente de locución si se invocó hablar() antes de que concluya OnInit
    private var peticionPendiente: Pair<String, String>? = null

    init {
        inicializar()
    }

    private fun logInfo(msg: String) {
        if (BuildConfig.DEBUG) Log.i(tag, msg)
    }

    private fun logWarn(msg: String) {
        if (BuildConfig.DEBUG) Log.w(tag, msg)
    }

    private fun logError(msg: String, error: Throwable? = null) {
        if (BuildConfig.DEBUG) {
            if (error != null) Log.e(tag, msg, error) else Log.e(tag, msg)
        }
    }

    private fun inicializar() {
        synchronized(lock) {
            if (tts == null) {
                try {
                    logInfo("Instanciando TextToSpeech nativo de Android...")
                    tts = TextToSpeech(context, this)
                } catch (e: Exception) {
                    logError("No se pudo instanciar TextToSpeech", e)
                    peticionPendiente = null
                    inicializado = false
                    listener?.onError("El motor de síntesis de voz no está disponible en este dispositivo.")
                }
            }
        }
    }

    override fun setListener(listener: TtsEventListener?) {
        this.listener = listener
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val pendiente: Pair<String, String>?
            synchronized(lock) {
                val ttsInstance = tts ?: return
                logInfo("TextToSpeech inicializado con éxito. Evaluando idiomas disponibles...")
                // Intentar configurar español (España / México / genérico)
                var resultadoIdioma = ttsInstance.setLanguage(Locale.forLanguageTag("es-ES"))
                if (resultadoIdioma == TextToSpeech.LANG_MISSING_DATA || resultadoIdioma == TextToSpeech.LANG_NOT_SUPPORTED) {
                    resultadoIdioma = ttsInstance.setLanguage(Locale.forLanguageTag("es-MX"))
                }
                if (resultadoIdioma == TextToSpeech.LANG_MISSING_DATA || resultadoIdioma == TextToSpeech.LANG_NOT_SUPPORTED) {
                    resultadoIdioma = ttsInstance.setLanguage(Locale.forLanguageTag("es"))
                }

                if (resultadoIdioma == TextToSpeech.LANG_MISSING_DATA || resultadoIdioma == TextToSpeech.LANG_NOT_SUPPORTED) {
                    logError("Idioma español NO disponible en este dispositivo (código $resultadoIdioma).")
                    peticionPendiente = null
                    inicializado = false
                    listener?.onError("El idioma español no está disponible en el sintetizador de voz de este dispositivo.")
                    return
                }

                logInfo("Idioma español configurado correctamente: ${ttsInstance.voice?.locale}")
                configurarListenerProgreso(ttsInstance)
                inicializado = true
                pendiente = peticionPendiente
                peticionPendiente = null
            }

            // Si había una petición previa en espera de inicialización, procesarla fuera del candado
            pendiente?.let { (texto, utteranceId) ->
                hablar(texto, utteranceId)
            }
        } else {
            synchronized(lock) {
                peticionPendiente = null
                inicializado = false
            }
            logError("Fallo en onInit() de TextToSpeech (status: $status)")
            listener?.onError("Error al inicializar el servicio TextToSpeech de Android.")
        }
    }

    private fun configurarListenerProgreso(ttsInstance: TextToSpeech) {
        ttsInstance.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                logInfo("TTS onStart locución: utteranceId='$utteranceId'")
                listener?.onInicio()
            }

            override fun onDone(utteranceId: String?) {
                logInfo("TTS onDone locución: utteranceId='$utteranceId'")
                listener?.onFin()
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                logError("TTS onError: utteranceId='$utteranceId'")
                listener?.onError("Error durante la síntesis de voz.")
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                logError("TTS onError con código $errorCode: utteranceId='$utteranceId'")
                listener?.onError("Error de síntesis de voz (código $errorCode).")
            }
        })
    }

    override fun hablar(texto: String, utteranceId: String) {
        logInfo("Solicitud hablar(id='$utteranceId', chars=${texto.length})")
        val instancia: TextToSpeech?
        synchronized(lock) {
            if (!inicializado || tts == null) {
                logWarn("TTS no está inicializado todavía; encolando petición...")
                peticionPendiente = Pair(texto, utteranceId)
                inicializar()
                return
            }
            instancia = tts
        }

        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
        }

        val res = runCatching {
            instancia?.speak(texto, TextToSpeech.QUEUE_FLUSH, params, utteranceId) ?: TextToSpeech.ERROR
        }.getOrElse {
            logError("Excepción al invocar tts.speak()", it)
            TextToSpeech.ERROR
        }
        logInfo("tts.speak() retorno: $res (0=SUCCESS, -1=ERROR)")
        if (res == TextToSpeech.ERROR) {
            listener?.onError("No se pudo iniciar la lectura en voz alta en este dispositivo.")
        }
    }

    override fun detener() {
        logInfo("tts.detener() invocado")
        synchronized(lock) {
            peticionPendiente = null
            runCatching { tts?.stop() }
        }
    }

    override fun liberar() {
        logInfo("tts.liberar() invocado")
        synchronized(lock) {
            peticionPendiente = null
            runCatching { tts?.stop() }
            runCatching { tts?.shutdown() }
            tts = null
            inicializado = false
        }
    }
}
