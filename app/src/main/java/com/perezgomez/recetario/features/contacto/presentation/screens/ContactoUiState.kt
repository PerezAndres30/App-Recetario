package com.perezgomez.recetario.features.contacto.presentation.screens

import androidx.compose.runtime.Immutable
import com.perezgomez.recetario.features.auth.domain.entities.RolUsuario
import com.perezgomez.recetario.features.contacto.domain.entities.AccionIntentContacto

@Immutable
data class ContactoErroresUi(
    val nombre: String? = null,
    val correo: String? = null,
    val asunto: String? = null,
    val mensaje: String? = null,
) {
    fun hayErrores(): Boolean =
        nombre != null || correo != null || asunto != null || mensaje != null
}

@Immutable
data class ContactoUiState(
    val estaAutenticado: Boolean = false,
    val rolUsuario: RolUsuario? = null,
    val nombre: String = "",
    val correo: String = "",
    val asunto: String = "",
    val mensaje: String = "",
    val errores: ContactoErroresUi = ContactoErroresUi(),
    val enviando: Boolean = false,
    val correoSoporte: String? = null,
    val telefonoSoporte: String? = null,
    val whatsappSoporte: String? = null,
    val avisoFormulario: String? = null,
    val esErrorAviso: Boolean = false,
    val mensajeSnackbar: String? = null,
    val accionIntentPendiente: AccionIntentContacto? = null,
)
