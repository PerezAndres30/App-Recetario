package com.perezgomez.recetario.features.contacto.domain.usecases

import com.perezgomez.recetario.core.domain.validation.Validadores
import javax.inject.Inject

/** Errores de validación campo por campo del formulario de contacto. */
data class ErroresValidacionContacto(
    val nombre: String? = null,
    val correo: String? = null,
    val asunto: String? = null,
    val mensaje: String? = null,
) {
    fun hayErrores(): Boolean =
        nombre != null || correo != null || asunto != null || mensaje != null
}

/**
 * Caso de uso puro de dominio para validar los campos provisionales del formulario Contáctame.
 */
class ValidarFormularioContactoUseCase @Inject constructor() {

    operator fun invoke(
        nombre: String,
        correo: String,
        asunto: String,
        mensaje: String,
    ): ErroresValidacionContacto {
        val nombreLimpio = nombre.trim()
        val asuntoLimpio = asunto.trim()
        val mensajeLimpio = mensaje.trim()

        val errorNombre = Validadores.obligatorio(nombre, "El nombre")
            ?: if (nombreLimpio.length < MIN_NOMBRE) "El nombre debe tener al menos $MIN_NOMBRE caracteres" else null
            ?: Validadores.longitudMaxima(nombreLimpio, "El nombre", MAX_NOMBRE)

        val errorCorreo = Validadores.correo(correo)

        val errorAsunto = Validadores.obligatorio(asunto, "El asunto")
            ?: if (asuntoLimpio.length < MIN_ASUNTO) "El asunto debe tener al menos $MIN_ASUNTO caracteres" else null
            ?: Validadores.longitudMaxima(asuntoLimpio, "El asunto", MAX_ASUNTO)

        val errorMensaje = Validadores.obligatorio(mensaje, "El mensaje")
            ?: if (mensajeLimpio.length < MIN_MENSAJE) "El mensaje debe tener al menos $MIN_MENSAJE caracteres" else null
            ?: Validadores.longitudMaxima(mensajeLimpio, "El mensaje", MAX_MENSAJE)

        return ErroresValidacionContacto(
            nombre = errorNombre,
            correo = errorCorreo,
            asunto = errorAsunto,
            mensaje = errorMensaje,
        )
    }

    companion object {
        const val MIN_NOMBRE = 2
        const val MAX_NOMBRE = 80
        const val MIN_ASUNTO = 3
        const val MAX_ASUNTO = 120
        const val MIN_MENSAJE = 10
        const val MAX_MENSAJE = 1000
    }
}
