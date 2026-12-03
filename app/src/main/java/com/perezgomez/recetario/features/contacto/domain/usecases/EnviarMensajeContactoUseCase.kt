package com.perezgomez.recetario.features.contacto.domain.usecases

import com.perezgomez.recetario.core.domain.error.AppException
import com.perezgomez.recetario.features.contacto.domain.entities.SolicitudContacto
import com.perezgomez.recetario.features.contacto.domain.repositories.ContactoRepository
import javax.inject.Inject

/**
 * Caso de uso para validar y enviar una solicitud de contacto al repositorio.
 * Nunca marca como exitoso un envío que el servidor no haya confirmado.
 */
class EnviarMensajeContactoUseCase @Inject constructor(
    private val validarFormularioContactoUseCase: ValidarFormularioContactoUseCase,
    private val contactoRepository: ContactoRepository,
) {
    suspend operator fun invoke(solicitud: SolicitudContacto): Result<Unit> {
        val errores = validarFormularioContactoUseCase(
            nombre = solicitud.nombre,
            correo = solicitud.correo,
            asunto = solicitud.asunto,
            mensaje = solicitud.mensaje,
        )
        if (errores.hayErrores()) {
            return Result.failure(AppException("Revisa los campos marcados antes de enviar tu mensaje."))
        }
        val limpia = SolicitudContacto(
            nombre = solicitud.nombre.trim(),
            correo = solicitud.correo.trim(),
            asunto = solicitud.asunto.trim(),
            mensaje = solicitud.mensaje.trim(),
        )
        return contactoRepository.enviarMensaje(limpia)
    }
}
