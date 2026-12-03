package com.perezgomez.recetario.features.contacto.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.perezgomez.recetario.features.auth.domain.usecases.ObtenerSesionActualUseCase
import com.perezgomez.recetario.features.contacto.domain.entities.CanalContactoDirecto
import com.perezgomez.recetario.features.contacto.domain.entities.SolicitudContacto
import com.perezgomez.recetario.features.contacto.domain.usecases.EnviarMensajeContactoUseCase
import com.perezgomez.recetario.features.contacto.domain.usecases.ObtenerCanalesContactoUseCase
import com.perezgomez.recetario.features.contacto.domain.usecases.PrepararAccionContactoDirectoUseCase
import com.perezgomez.recetario.features.contacto.domain.usecases.ValidarFormularioContactoUseCase
import com.perezgomez.recetario.features.contacto.presentation.screens.ContactoErroresUi
import com.perezgomez.recetario.features.contacto.presentation.screens.ContactoUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class ContactoViewModel @Inject constructor(
    private val obtenerSesionActualUseCase: ObtenerSesionActualUseCase,
    private val obtenerCanalesContactoUseCase: ObtenerCanalesContactoUseCase,
    private val validarFormularioContactoUseCase: ValidarFormularioContactoUseCase,
    private val enviarMensajeContactoUseCase: EnviarMensajeContactoUseCase,
    private val prepararAccionContactoDirectoUseCase: PrepararAccionContactoDirectoUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(estadoInicial())
    val uiState: StateFlow<ContactoUiState> = _uiState.asStateFlow()

    private fun estadoInicial(): ContactoUiState {
        val sesion = obtenerSesionActualUseCase()
        val canales = obtenerCanalesContactoUseCase()
        return ContactoUiState(
            estaAutenticado = sesion.autenticado,
            rolUsuario = if (sesion.autenticado) sesion.usuario?.rol else null,
            nombre = sesion.usuario?.nombre.orEmpty(),
            correo = sesion.usuario?.correo.orEmpty(),
            correoSoporte = canales.correoSoporte,
            telefonoSoporte = canales.telefonoSoporte,
            whatsappSoporte = canales.whatsappSoporte,
        )
    }

    fun onNombreChange(valor: String) {
        _uiState.update {
            it.copy(
                nombre = valor,
                errores = it.errores.copy(nombre = null),
                avisoFormulario = null,
            )
        }
    }

    fun onCorreoChange(valor: String) {
        _uiState.update {
            it.copy(
                correo = valor,
                errores = it.errores.copy(correo = null),
                avisoFormulario = null,
            )
        }
    }

    fun onAsuntoChange(valor: String) {
        _uiState.update {
            it.copy(
                asunto = valor,
                errores = it.errores.copy(asunto = null),
                avisoFormulario = null,
            )
        }
    }

    fun onMensajeChange(valor: String) {
        _uiState.update {
            it.copy(
                mensaje = valor,
                errores = it.errores.copy(mensaje = null),
                avisoFormulario = null,
            )
        }
    }

    fun onEnviar() {
        val actual = _uiState.value
        if (actual.enviando) return

        val validacion = validarFormularioContactoUseCase(
            nombre = actual.nombre,
            correo = actual.correo,
            asunto = actual.asunto,
            mensaje = actual.mensaje,
        )
        if (validacion.hayErrores()) {
            _uiState.update {
                it.copy(
                    errores = ContactoErroresUi(
                        nombre = validacion.nombre,
                        correo = validacion.correo,
                        asunto = validacion.asunto,
                        mensaje = validacion.mensaje,
                    ),
                    avisoFormulario = null,
                )
            }
            return
        }

        _uiState.update { it.copy(enviando = true, errores = ContactoErroresUi(), avisoFormulario = null) }
        viewModelScope.launch {
            val solicitud = SolicitudContacto(
                nombre = actual.nombre,
                correo = actual.correo,
                asunto = actual.asunto,
                mensaje = actual.mensaje,
            )
            enviarMensajeContactoUseCase(solicitud)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            enviando = false,
                            asunto = "",
                            mensaje = "",
                            avisoFormulario = "Tu mensaje fue enviado correctamente. Gracias por escribirnos.",
                            esErrorAviso = false,
                            mensajeSnackbar = "Mensaje enviado correctamente.",
                        )
                    }
                }
                .onFailure { e ->
                    val detalle = e.message ?: "No se pudo enviar el mensaje en este momento."
                    _uiState.update {
                        it.copy(
                            enviando = false,
                            avisoFormulario = detalle,
                            esErrorAviso = true,
                            mensajeSnackbar = detalle,
                        )
                    }
                }
        }
    }

    fun onCanalDirectoClick(canal: CanalContactoDirecto) {
        val actual = _uiState.value
        prepararAccionContactoDirectoUseCase(
            canal = canal,
            asuntoBorrador = actual.asunto,
            mensajeBorrador = actual.mensaje,
        ).onSuccess { accion ->
            _uiState.update { it.copy(accionIntentPendiente = accion) }
        }.onFailure { e ->
            _uiState.update {
                it.copy(
                    mensajeSnackbar = e.message ?: "Este canal de contacto aún no está disponible.",
                )
            }
        }
    }

    fun onAccionIntentConsumida() {
        _uiState.update { it.copy(accionIntentPendiente = null) }
    }

    fun onErrorAlAbrirCanal(mensaje: String) {
        _uiState.update { it.copy(accionIntentPendiente = null, mensajeSnackbar = mensaje) }
    }

    fun onMensajeSnackbarMostrado() {
        _uiState.update { it.copy(mensajeSnackbar = null) }
    }
}
