package com.perezgomez.recetario.features.auth.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.perezgomez.recetario.core.domain.validation.Validadores
import com.perezgomez.recetario.features.auth.domain.entities.RolUsuario
import com.perezgomez.recetario.features.auth.domain.usecases.RegistrarUsuarioUseCase
import com.perezgomez.recetario.features.auth.presentation.screens.RegisterUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class RegisterViewModel @Inject constructor(
    private val registrarUsuarioUseCase: RegistrarUsuarioUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RegisterUiState())
    val uiState: StateFlow<RegisterUiState> = _uiState.asStateFlow()

    fun onNombreChange(valor: String) =
        _uiState.update { it.copy(nombre = valor, nombreError = null, error = null) }

    fun onCorreoChange(valor: String) =
        _uiState.update { it.copy(correo = valor, correoError = null, error = null) }

    fun onPasswordChange(valor: String) =
        _uiState.update { it.copy(password = valor, passwordError = null, error = null) }

    fun onConfirmacionChange(valor: String) =
        _uiState.update { it.copy(confirmacion = valor, confirmacionError = null, error = null) }

    fun onRolSelected(rol: RolUsuario) =
        _uiState.update { it.copy(rolSeleccionado = rol, rolError = null, error = null) }

    fun onRegistrar() {
        val actual = _uiState.value
        if (actual.cargando) return

        val nombreError = Validadores.obligatorio(actual.nombre, "El nombre")
            ?: Validadores.longitudMaxima(actual.nombre.trim(), "El nombre", 80)
        val correoError = Validadores.correo(actual.correo)
        val passwordError = Validadores.password(actual.password)
        val confirmacionError = Validadores.confirmacion(actual.password, actual.confirmacion)
        val rolError = if (actual.rolSeleccionado == null) {
            "Selecciona tu tipo de cuenta para continuar"
        } else {
            null
        }

        if (listOf(nombreError, correoError, passwordError, confirmacionError, rolError).any { it != null }) {
            _uiState.update {
                it.copy(
                    nombreError = nombreError,
                    correoError = correoError,
                    passwordError = passwordError,
                    confirmacionError = confirmacionError,
                    rolError = rolError,
                )
            }
            return
        }

        val rolElegido = actual.rolSeleccionado ?: return
        _uiState.update { it.copy(cargando = true, error = null) }
        viewModelScope.launch {
            registrarUsuarioUseCase(actual.nombre.trim(), actual.correo.trim(), actual.password, rolElegido)
                .onSuccess { _uiState.update { it.copy(cargando = false, registrado = true) } }
                .onFailure { e -> _uiState.update { it.copy(cargando = false, error = e.message) } }
        }
    }
}
