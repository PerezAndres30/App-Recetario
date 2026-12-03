package com.perezgomez.recetario.features.contacto.domain.usecases

import com.perezgomez.recetario.core.domain.error.AppException
import com.perezgomez.recetario.features.contacto.domain.entities.AccionIntentContacto
import com.perezgomez.recetario.features.contacto.domain.entities.CanalContactoDirecto
import com.perezgomez.recetario.features.contacto.domain.repositories.ContactoRepository
import javax.inject.Inject

/**
 * Construye una [AccionIntentContacto] lista para lanzarse por Android Intent
 * (correo, teléfono o WhatsApp) siempre que exista el dato de contacto oficial.
 */
class PrepararAccionContactoDirectoUseCase @Inject constructor(
    private val contactoRepository: ContactoRepository,
) {
    operator fun invoke(
        canal: CanalContactoDirecto,
        asuntoBorrador: String = "",
        mensajeBorrador: String = "",
    ): Result<AccionIntentContacto> {
        val canales = contactoRepository.obtenerCanalesContacto()
        return when (canal) {
            CanalContactoDirecto.CORREO -> {
                val destinatario = canales.correoSoporte?.trim().takeUnless { it.isNullOrBlank() }
                    ?: return Result.failure(
                        AppException(
                            "El correo oficial de contacto aún no está configurado. Se activará al recibir los datos oficiales.",
                        ),
                    )
                Result.success(
                    AccionIntentContacto.Correo(
                        destinatario = destinatario,
                        asunto = asuntoBorrador.trim().ifBlank { "Consulta desde Recetario" },
                        cuerpo = mensajeBorrador.trim(),
                    ),
                )
            }

            CanalContactoDirecto.TELEFONO -> {
                val numero = canales.telefonoSoporte?.trim().takeUnless { it.isNullOrBlank() }
                    ?: return Result.failure(
                        AppException(
                            "El teléfono oficial de contacto aún no está configurado. Se activará al recibir los datos oficiales.",
                        ),
                    )
                Result.success(AccionIntentContacto.Telefono(numero = numero))
            }

            CanalContactoDirecto.WHATSAPP -> {
                val numeroCrudo = canales.whatsappSoporte?.trim().takeUnless { it.isNullOrBlank() }
                    ?: return Result.failure(
                        AppException(
                            "El número oficial de WhatsApp aún no está configurado. Se activará al recibir los datos oficiales.",
                        ),
                    )
                val soloDigitos = numeroCrudo.filter(Char::isDigit)
                if (soloDigitos.length < 8) {
                    return Result.failure(AppException("El número de WhatsApp configurado no tiene un formato válido."))
                }
                val texto = buildString {
                    if (asuntoBorrador.isNotBlank()) append(asuntoBorrador.trim()).append(": ")
                    append(mensajeBorrador.trim().ifBlank { "Hola, escribo desde la aplicación Recetario." })
                }
                Result.success(
                    AccionIntentContacto.WhatsApp(
                        numeroE164SinMas = soloDigitos,
                        textoInicial = texto,
                    ),
                )
            }
        }
    }
}
