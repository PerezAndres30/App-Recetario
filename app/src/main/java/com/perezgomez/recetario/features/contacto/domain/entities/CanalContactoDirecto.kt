package com.perezgomez.recetario.features.contacto.domain.entities

/** Canales externos soportados mediante Android Intents en la pantalla Contáctame. */
enum class CanalContactoDirecto {
    CORREO,
    TELEFONO,
    WHATSAPP,
}

/**
 * Representación pura de dominio de una acción de contacto directo lista para
 * traducirse en un [android.content.Intent] en la capa de presentación.
 */
sealed interface AccionIntentContacto {
    data class Correo(
        val destinatario: String,
        val asunto: String,
        val cuerpo: String,
    ) : AccionIntentContacto

    data class Telefono(
        val numero: String,
    ) : AccionIntentContacto

    data class WhatsApp(
        val numeroE164SinMas: String,
        val textoInicial: String,
    ) : AccionIntentContacto
}
