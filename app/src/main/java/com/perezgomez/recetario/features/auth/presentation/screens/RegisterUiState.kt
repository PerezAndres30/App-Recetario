package com.perezgomez.recetario.features.auth.presentation.screens

import androidx.compose.runtime.Immutable
import com.perezgomez.recetario.features.auth.domain.entities.RolUsuario

@Immutable
data class RegisterUiState(
    val nombre: String = "",
    val correo: String = "",
    val password: String = "",
    val confirmacion: String = "",
    val rolSeleccionado: RolUsuario? = null,
    val nombreError: String? = null,
    val correoError: String? = null,
    val passwordError: String? = null,
    val confirmacionError: String? = null,
    val rolError: String? = null,
    val cargando: Boolean = false,
    val error: String? = null,
    val registrado: Boolean = false,
)
