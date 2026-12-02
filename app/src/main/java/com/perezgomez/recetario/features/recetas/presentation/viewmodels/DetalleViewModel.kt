package com.perezgomez.recetario.features.recetas.presentation.viewmodels

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.perezgomez.recetario.core.domain.error.UnauthorizedException
import com.perezgomez.recetario.core.navigation.Rutas
import com.perezgomez.recetario.core.network.ObservadorConectividad
import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import com.perezgomez.recetario.features.recetas.domain.tts.RecetaTtsService
import com.perezgomez.recetario.features.recetas.domain.usecases.AlternarFavoritoUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.AlternarLikeRecetaUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.EliminarRecetaPropiaUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.ObservarDetalleRecetaUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.RefrescarDetalleRecetaUseCase
import com.perezgomez.recetario.features.recetas.presentation.screens.DetalleContenido
import com.perezgomez.recetario.features.recetas.presentation.screens.DetalleUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class DetalleViewModel @Inject constructor(
    private val observarDetalleUseCase: ObservarDetalleRecetaUseCase,
    private val refrescarDetalleUseCase: RefrescarDetalleRecetaUseCase,
    private val alternarLikeUseCase: AlternarLikeRecetaUseCase,
    private val alternarFavoritoUseCase: AlternarFavoritoUseCase,
    private val eliminarRecetaPropiaUseCase: EliminarRecetaPropiaUseCase,
    private val authRepository: AuthRepository,
    private val recetaTtsService: RecetaTtsService,
    private val observadorConectividad: ObservadorConectividad,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val recetaId: String = checkNotNull(savedStateHandle.get<String>(Rutas.ARG_ID))

    private val _uiState = MutableStateFlow(
        DetalleUiState(
            estaAutenticado = authRepository.haySesion(),
            sinConexion = !observadorConectividad.estaConectado.value,
            ttsState = recetaTtsService.estado.value,
        ),
    )
    val uiState: StateFlow<DetalleUiState> = _uiState.asStateFlow()

    private var observacionJob: Job? = null
    private var syncJob: Job? = null
    private var sesionObservada: String? = null
    private var haSolicitadoCarga: Boolean = false

    init {
        viewModelScope.launch {
            recetaTtsService.estado.collect { estadoTts ->
                _uiState.update { it.copy(ttsState = estadoTts) }
            }
        }
        viewModelScope.launch {
            observadorConectividad.estaConectado.collect { conectado ->
                _uiState.update { it.copy(sinConexion = !conectado) }
            }
        }
        viewModelScope.launch {
            observadorConectividad.reconexion.collect {
                if (haSolicitadoCarga && !_uiState.value.actualizando) {
                    cargar()
                }
            }
        }
        asegurarObservacionCache(claveSesionActual())
    }

    fun cargar() {
        haSolicitadoCarga = true
        val autenticado = authRepository.haySesion()
        asegurarObservacionCache(claveSesionActual())

        val yaHayDatos = _uiState.value.contenido is DetalleContenido.Listo
        _uiState.update {
            it.copy(
                contenido = if (yaHayDatos) it.contenido else DetalleContenido.Cargando,
                estaAutenticado = autenticado,
                actualizando = true,
                sesionExpirada = false,
            )
        }

        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            refrescarDetalleUseCase(recetaId)
                .onSuccess { receta ->
                    val sesionActiva = authRepository.haySesion()
                    _uiState.update {
                        it.copy(
                            contenido = DetalleContenido.Listo(receta),
                            estaAutenticado = sesionActiva,
                            esPropietarioVerificado = sesionActiva && receta.esPropia,
                            actualizando = false,
                        )
                    }
                }
                .onFailure { e ->
                    val texto = e.message ?: "No se pudo cargar la receta."
                    _uiState.update { estado ->
                        if (estado.contenido is DetalleContenido.Listo) {
                            estado.copy(mensaje = texto, actualizando = false)
                        } else {
                            estado.copy(contenido = DetalleContenido.Error(texto), actualizando = false)
                        }
                    }
                }
        }
    }

    fun onToggleLike() {
        val actual = _uiState.value
        if (actual.procesandoLike) return
        val previa = (actual.contenido as? DetalleContenido.Listo)?.receta ?: return

        val nuevoLike = !previa.leDiLike
        val nuevoConteo = if (nuevoLike) previa.likesCount + 1 else (previa.likesCount - 1).coerceAtLeast(0)

        _uiState.update {
            it.copy(
                procesandoLike = true,
                contenido = DetalleContenido.Listo(previa.copy(likesCount = nuevoConteo, leDiLike = nuevoLike)),
            )
        }

        viewModelScope.launch {
            alternarLikeUseCase(recetaId = recetaId, darLike = nuevoLike)
                .onSuccess { confirmado ->
                    _uiState.update { estado ->
                        val recetaActual = (estado.contenido as? DetalleContenido.Listo)?.receta ?: previa
                        estado.copy(
                            procesandoLike = false,
                            contenido = DetalleContenido.Listo(
                                recetaActual.copy(
                                    likesCount = confirmado.likesCount,
                                    leDiLike = confirmado.leDiLike,
                                ),
                            ),
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            procesandoLike = false,
                            contenido = DetalleContenido.Listo(previa),
                        )
                    }
                    if (e is UnauthorizedException) {
                        manejarSesionExpirada(e.message)
                    } else {
                        _uiState.update { it.copy(mensaje = e.message ?: "No se pudo actualizar el me gusta.") }
                    }
                }
        }
    }

    fun onToggleFavorito() {
        val actual = _uiState.value
        if (actual.procesandoFavorito) return
        if (!authRepository.haySesion()) {
            _uiState.update { it.copy(mensaje = "Inicia sesión para guardar recetas en favoritos.") }
            return
        }
        val previa = (actual.contenido as? DetalleContenido.Listo)?.receta ?: return
        val nuevoFavorito = !previa.esFavorito

        _uiState.update {
            it.copy(
                procesandoFavorito = true,
                contenido = DetalleContenido.Listo(previa.copy(esFavorito = nuevoFavorito)),
            )
        }

        viewModelScope.launch {
            alternarFavoritoUseCase(recetaId = recetaId, guardar = nuevoFavorito)
                .onSuccess { confirmado ->
                    _uiState.update { estado ->
                        val recetaActual = (estado.contenido as? DetalleContenido.Listo)?.receta ?: previa
                        estado.copy(
                            procesandoFavorito = false,
                            contenido = DetalleContenido.Listo(recetaActual.copy(esFavorito = confirmado)),
                            mensaje = if (confirmado) "Guardada en favoritos" else "Quitada de favoritos",
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            procesandoFavorito = false,
                            contenido = DetalleContenido.Listo(previa),
                        )
                    }
                    if (e is UnauthorizedException) {
                        manejarSesionExpirada(e.message)
                    } else {
                        _uiState.update { it.copy(mensaje = e.message ?: "No se pudo actualizar favoritos.") }
                    }
                }
        }
    }

    /** Inicia la lectura en voz alta de la receta (funciona también con recetas almacenadas localmente en Room). */
    fun onReproducirTts() {
        val receta = (_uiState.value.contenido as? DetalleContenido.Listo)?.receta ?: return
        recetaTtsService.reproducir(receta)
    }

    /** Avanza al siguiente paso de preparación o anuncia la finalización. */
    fun onContinuarTts() {
        recetaTtsService.continuar()
    }

    /** Vuelve a escuchar la introducción o el paso actual. */
    fun onRepetirTts() {
        recetaTtsService.repetir()
    }

    /** Detiene de inmediato la locución activa (por ejemplo, al salir de la pantalla). */
    fun detenerLectura() {
        recetaTtsService.detener()
    }

    fun onEliminarClick() {
        if (!_uiState.value.esPropietarioVerificado) return
        _uiState.update { it.copy(confirmandoEliminar = true) }
    }

    fun onCancelarEliminar() = _uiState.update { it.copy(confirmandoEliminar = false) }

    fun onConfirmarEliminar() {
        if (_uiState.value.eliminando) return
        val esPropia = (_uiState.value.contenido as? DetalleContenido.Listo)?.receta?.esPropia == true
        _uiState.update { it.copy(eliminando = true) }
        viewModelScope.launch {
            eliminarRecetaPropiaUseCase(recetaId, esPropia)
                .onSuccess {
                    recetaTtsService.detener()
                    _uiState.update { it.copy(eliminando = false, confirmandoEliminar = false, eliminada = true) }
                }
                .onFailure { e ->
                    if (e is UnauthorizedException) {
                        _uiState.update { it.copy(eliminando = false, confirmandoEliminar = false) }
                        manejarSesionExpirada(e.message)
                    } else {
                        _uiState.update {
                            it.copy(eliminando = false, confirmandoEliminar = false, mensaje = e.message)
                        }
                    }
                }
        }
    }

    fun onMensajeMostrado() = _uiState.update { it.copy(mensaje = null) }

    private fun asegurarObservacionCache(claveSesion: String) {
        if (observacionJob?.isActive == true && sesionObservada == claveSesion) return
        sesionObservada = claveSesion
        observacionJob?.cancel()
        observacionJob = viewModelScope.launch {
            observarDetalleUseCase(recetaId).collect { recetaLocal ->
                if (recetaLocal == null) return@collect
                val sesionActiva = authRepository.haySesion()
                _uiState.update { estado ->
                    if (estado.eliminada || estado.sesionExpirada) return@update estado
                    val previa = (estado.contenido as? DetalleContenido.Listo)?.receta
                    var combinada = recetaLocal
                    if (estado.procesandoLike && previa != null) {
                        combinada = combinada.copy(likesCount = previa.likesCount, leDiLike = previa.leDiLike)
                    }
                    if (estado.procesandoFavorito && previa != null) {
                        combinada = combinada.copy(esFavorito = previa.esFavorito)
                    }
                    estado.copy(
                        contenido = DetalleContenido.Listo(combinada),
                        estaAutenticado = sesionActiva,
                        esPropietarioVerificado = sesionActiva && combinada.esPropia,
                    )
                }
            }
        }
    }

    private fun claveSesionActual(): String =
        if (authRepository.haySesion()) {
            "USER#${authRepository.usuarioActual()?.id.orEmpty()}"
        } else {
            "ANON"
        }

    private fun manejarSesionExpirada(mensaje: String?) {
        syncJob?.cancel()
        observacionJob?.cancel()
        sesionObservada = null
        authRepository.cerrarSesion()
        _uiState.update { estado ->
            val listaLimpiada = (estado.contenido as? DetalleContenido.Listo)?.let {
                DetalleContenido.Listo(it.receta.copy(esPropia = false, esFavorito = false))
            } ?: estado.contenido
            estado.copy(
                contenido = listaLimpiada,
                estaAutenticado = false,
                esPropietarioVerificado = false,
                actualizando = false,
                mensaje = mensaje ?: "Tu sesión expiró. Inicia sesión de nuevo.",
                sesionExpirada = true,
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        recetaTtsService.detener()
    }
}
