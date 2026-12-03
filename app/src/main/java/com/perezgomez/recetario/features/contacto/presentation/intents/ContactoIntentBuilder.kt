package com.perezgomez.recetario.features.contacto.presentation.intents

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.perezgomez.recetario.core.domain.error.AppException
import com.perezgomez.recetario.features.contacto.domain.entities.AccionIntentContacto

/**
 * Construye y lanza Android Intents estándar para los canales directos de Contáctame:
 * - Correo electrónico (`ACTION_SENDTO` + `mailto:`)
 * - Teléfono (`ACTION_DIAL` + `tel:`, sin requerir permiso `CALL_PHONE`)
 * - WhatsApp (`ACTION_VIEW` + `https://wa.me/...`)
 */
object ContactoIntentBuilder {

    fun construirIntent(accion: AccionIntentContacto): Intent = when (accion) {
        is AccionIntentContacto.Correo -> {
            val uri = Uri.parse(
                "mailto:${accion.destinatario}" +
                    "?subject=${Uri.encode(accion.asunto)}" +
                    "&body=${Uri.encode(accion.cuerpo)}",
            )
            Intent(Intent.ACTION_SENDTO, uri).apply {
                putExtra(Intent.EXTRA_EMAIL, arrayOf(accion.destinatario))
                putExtra(Intent.EXTRA_SUBJECT, accion.asunto)
                putExtra(Intent.EXTRA_TEXT, accion.cuerpo)
            }
        }

        is AccionIntentContacto.Telefono -> {
            Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", accion.numero, null))
        }

        is AccionIntentContacto.WhatsApp -> {
            val urlBase = "https://wa.me/${accion.numeroE164SinMas}"
            val uri = Uri.parse(
                if (accion.textoInicial.isBlank()) {
                    urlBase
                } else {
                    "$urlBase?text=${Uri.encode(accion.textoInicial)}"
                },
            )
            Intent(Intent.ACTION_VIEW, uri)
        }
    }

    fun lanzar(context: Context, accion: AccionIntentContacto): Result<Unit> {
        val intent = construirIntent(accion)
        return try {
            context.startActivity(intent)
            Result.success(Unit)
        } catch (_: ActivityNotFoundException) {
            val canal = when (accion) {
                is AccionIntentContacto.Correo -> "una aplicación de correo electrónico"
                is AccionIntentContacto.Telefono -> "el marcador telefónico"
                is AccionIntentContacto.WhatsApp -> "WhatsApp o un navegador compatible"
            }
            Result.failure(AppException("No se encontró $canal en este dispositivo."))
        } catch (_: Exception) {
            Result.failure(AppException("No se pudo abrir el canal de contacto en este dispositivo."))
        }
    }
}
