package com.perezgomez.recetario.features.contacto.domain.usecases

import com.perezgomez.recetario.features.contacto.domain.entities.CanalesContacto
import com.perezgomez.recetario.features.contacto.domain.repositories.ContactoRepository
import javax.inject.Inject

/** Obtiene los canales oficiales de contacto directo configurados. */
class ObtenerCanalesContactoUseCase @Inject constructor(
    private val contactoRepository: ContactoRepository,
) {
    operator fun invoke(): CanalesContacto = contactoRepository.obtenerCanalesContacto()
}
