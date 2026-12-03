package com.perezgomez.recetario.features.auth.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.perezgomez.recetario.core.domain.validation.Validadores
import com.perezgomez.recetario.features.auth.domain.usecases.IniciarSesionUseCase
import com.perezgomez.recetario.features.auth.presentation.screens.LoginUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val iniciarSesionUseCase: IniciarSesionUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    fun onCorreoChange(valor: String) =
        _uiState.update { it.copy(correo = valor, correoError = null, error = null) }

    fun onPasswordChange(valor: String) =
        _uiState.update { it.copy(password = valor, passwordError = null, error = null) }

    fun onIniciarSesion() {
        val actual = _uiState.value
        if (actual.cargando) return

        val correoError = Validadores.correo(actual.correo)
        val passwordError = Validadores.obligatorio(actual.password, "La contraseña")
        if (correoError != null || passwordError != null) {
            _uiState.update { it.copy(correoError = correoError, passwordError = passwordError) }
            return
        }

        _uiState.update { it.copy(cargando = true, error = null) }
        viewModelScope.launch {
            iniciarSesionUseCase(actual.correo.trim(), actual.password)
                .onSuccess { _uiState.update { it.copy(cargando = false, autenticado = true) } }
                .onFailure { e -> _uiState.update { it.copy(cargando = false, error = e.message) } }
        }
    }
}
