package com.perezgomez.recetario.features.recetas.presentation.viewmodels

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.perezgomez.recetario.core.domain.error.UnauthorizedException
import com.perezgomez.recetario.core.domain.usecase.ObservarConectividadUseCase
import com.perezgomez.recetario.core.hardware.tts.domain.usecase.ControlarLecturaRecetaUseCase
import com.perezgomez.recetario.core.hardware.tts.domain.usecase.ObservarLecturaRecetaUseCase
import com.perezgomez.recetario.core.hardware.vibracion.domain.usecase.ControlarVibracionUseCase
import com.perezgomez.recetario.core.hardware.voz.domain.ComandoVoz
import com.perezgomez.recetario.core.hardware.voz.domain.usecase.ControlarReconocimientoVozUseCase
import com.perezgomez.recetario.core.hardware.voz.domain.usecase.ObservarEstadoVozUseCase
import com.perezgomez.recetario.core.navigation.Rutas
import com.perezgomez.recetario.core.notificaciones.domain.fcm.DesasociarDispositivoFcmUseCase
import com.perezgomez.recetario.features.auth.domain.usecases.CerrarSesionUseCase
import com.perezgomez.recetario.features.auth.domain.usecases.ObtenerSesionActualUseCase
import com.perezgomez.recetario.features.follow.domain.usecases.DejarDeSeguirCocineroUseCase
import com.perezgomez.recetario.features.follow.domain.usecases.ObservarEstadoSeguimientoUseCase
import com.perezgomez.recetario.features.follow.domain.usecases.RefrescarEstadoSeguimientoUseCase
import com.perezgomez.recetario.features.follow.domain.usecases.SeguirCocineroUseCase
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.features.recetas.domain.usecases.AlternarFavoritoUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.AlternarLikeRecetaUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.EliminarRecetaPropiaUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.ObservarDetalleRecetaUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.RefrescarDetalleRecetaUseCase
import com.perezgomez.recetario.features.recetas.presentation.screens.DetalleContenido
import com.perezgomez.recetario.features.recetas.presentation.screens.DetalleUiState
import com.perezgomez.recetario.features.recetas.presentation.screens.FollowUiState
import com.perezgomez.recetario.features.recetas.presentation.screens.TemporizadorUiState
import com.perezgomez.recetario.features.recetas.presentation.screens.toUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
    private val observarEstadoSeguimientoUseCase: ObservarEstadoSeguimientoUseCase,
    private val refrescarEstadoSeguimientoUseCase: RefrescarEstadoSeguimientoUseCase,
    private val seguirCocineroUseCase: SeguirCocineroUseCase,
    private val dejarDeSeguirCocineroUseCase: DejarDeSeguirCocineroUseCase,
    private val obtenerSesionActualUseCase: ObtenerSesionActualUseCase,
    private val cerrarSesionUseCase: CerrarSesionUseCase,
    private val desasociarDispositivoFcmUseCase: DesasociarDispositivoFcmUseCase,
    private val observarLecturaRecetaUseCase: ObservarLecturaRecetaUseCase,
    private val controlarLecturaRecetaUseCase: ControlarLecturaRecetaUseCase,
    private val observarEstadoVozUseCase: ObservarEstadoVozUseCase,
    private val controlarReconocimientoVozUseCase: ControlarReconocimientoVozUseCase,
    private val controlarVibracionUseCase: ControlarVibracionUseCase,
    private val observarConectividadUseCase: ObservarConectividadUseCase,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val recetaId: String = checkNotNull(savedStateHandle.get<String>(Rutas.ARG_ID))

    private val _uiState = MutableStateFlow(
        DetalleUiState(
            estaAutenticado = obtenerSesionActualUseCase().autenticado,
            sinConexion = !observarConectividadUseCase.estaConectado.value,
            ttsState = observarLecturaRecetaUseCase().value,
            vozState = observarEstadoVozUseCase().value.toUiState(),
            temporizadorState = TemporizadorUiState(
                vibradorDisponible = controlarVibracionUseCase.tieneVibrador(),
            ),
        ),
    )
    val uiState: StateFlow<DetalleUiState> = _uiState.asStateFlow()

    private var observacionJob: Job? = null
    private var followObservacionJob: Job? = null
    private var syncJob: Job? = null
    private var temporizadorJob: Job? = null
    private var sesionObservada: String? = null
    private var cocineroObservado: String? = null
    private var sesionFollowObservada: String? = null
    private var haSolicitadoCarga: Boolean = false

    init {
        controlarReconocimientoVozUseCase.registrarListener { comando ->
            when (comando) {
                ComandoVoz.CONTINUAR -> onContinuarTts()
                ComandoVoz.REPETIR -> onRepetirTts()
            }
        }
        viewModelScope.launch {
            observarLecturaRecetaUseCase().collect { estadoTts ->
                if (estadoTts.estaReproduciendo && observarEstadoVozUseCase().value.escuchando) {
                    controlarReconocimientoVozUseCase.detenerEscucha()
                }
                _uiState.update { it.copy(ttsState = estadoTts) }
            }
        }
        viewModelScope.launch {
            observarEstadoVozUseCase().collect { estadoVoz ->
                _uiState.update { it.copy(vozState = estadoVoz.toUiState()) }
            }
        }
        viewModelScope.launch {
            observarConectividadUseCase.estaConectado.collect { conectado ->
                _uiState.update { it.copy(sinConexion = !conectado) }
            }
        }
        viewModelScope.launch {
            observarConectividadUseCase.reconexion.collect {
                if (haSolicitadoCarga && !_uiState.value.actualizando) {
                    cargar()
                }
            }
        }
        asegurarObservacionCache(claveSesionActual())
    }

    fun cargar() {
        haSolicitadoCarga = true
        val sesion = obtenerSesionActualUseCase()
        asegurarObservacionCache(sesion.claveActor)

        val yaHayDatos = _uiState.value.contenido is DetalleContenido.Listo
        _uiState.update {
            it.copy(
                contenido = if (yaHayDatos) it.contenido else DetalleContenido.Cargando,
                estaAutenticado = sesion.autenticado,
                actualizando = true,
                sesionExpirada = false,
            )
        }

        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            refrescarDetalleUseCase(recetaId)
                .onSuccess { receta ->
                    val sesionActual = obtenerSesionActualUseCase()
                    val sesionActiva = sesionActual.autenticado
                    val puedeGestionar = sesionActiva && sesionActual.usuario?.rol?.puedeGestionarRecetas == true
                    _uiState.update { estado ->
                        estado.copy(
                            contenido = DetalleContenido.Listo(receta),
                            estaAutenticado = sesionActiva,
                            esPropietarioVerificado = puedeGestionar && receta.esPropia,
                            followState = construirFollowStateBase(estado.followState, receta, sesionActiva),
                            actualizando = false,
                        )
                    }
                    asegurarObservacionSeguimiento(receta, sesionActiva)
                    refrescarSeguimientoSiAplica(receta, sesionActiva)
                }
                .onFailure { e ->
                    if (e is UnauthorizedException) {
                        manejarSesionExpirada(e.message)
                        return@onFailure
                    }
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
        if (!obtenerSesionActualUseCase().autenticado) {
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

    /** Alterna entre «Seguir» y «Siguiendo» para el autor de la receta siguiendo UDF. */
    fun onToggleSeguir() {
        val actual = _uiState.value
        if (actual.followState.cargando) return
        val receta = (actual.contenido as? DetalleContenido.Listo)?.receta ?: return

        val cocineroId = receta.autorId?.trim().orEmpty()
        val nombreAutor = receta.autorNombre?.takeIf { it.isNotBlank() } ?: "este cocinero"
        val estabaSiguiendo = actual.followState.siguiendo

        _uiState.update {
            it.copy(followState = it.followState.copy(cargando = true, error = null))
        }

        viewModelScope.launch {
            val resultado = if (estabaSiguiendo) {
                dejarDeSeguirCocineroUseCase(cocineroId = cocineroId, esRecetaPropia = receta.esPropia)
            } else {
                seguirCocineroUseCase(cocineroId = cocineroId, esRecetaPropia = receta.esPropia)
            }

            resultado
                .onSuccess { estadoFollow ->
                    val sufijo = if (estadoFollow.esSimulado) " (simulación local)" else ""
                    val textoFeedback = if (estadoFollow.siguiendo) {
                        "Siguiendo a $nombreAutor$sufijo"
                    } else {
                        "Dejaste de seguir a $nombreAutor$sufijo"
                    }
                    _uiState.update { estado ->
                        estado.copy(
                            followState = estado.followState.copy(
                                siguiendo = estadoFollow.siguiendo,
                                esSimulado = estadoFollow.esSimulado,
                                cargando = false,
                                error = null,
                            ),
                            mensaje = textoFeedback,
                        )
                    }
                }
                .onFailure { e ->
                    if (e is UnauthorizedException) {
                        _uiState.update {
                            it.copy(followState = it.followState.copy(cargando = false, error = null))
                        }
                        manejarSesionExpirada(e.message)
                    } else {
                        val textoError = e.message ?: "No se pudo actualizar el seguimiento."
                        _uiState.update {
                            it.copy(
                                followState = it.followState.copy(cargando = false, error = textoError),
                                mensaje = textoError,
                            )
                        }
                    }
                }
        }
    }

    /** Inicia la lectura en voz alta de la receta (funciona también con recetas almacenadas localmente en Room). */
    fun onReproducirTts() {
        val receta = (_uiState.value.contenido as? DetalleContenido.Listo)?.receta ?: return
        controlarLecturaRecetaUseCase.reproducir(receta)
    }

    /** Avanza al siguiente paso de preparación o anuncia la finalización. */
    fun onContinuarTts() {
        controlarLecturaRecetaUseCase.continuar()
    }

    /** Vuelve a escuchar la introducción o el paso actual. */
    fun onRepetirTts() {
        controlarLecturaRecetaUseCase.repetir()
    }

    /** Detiene de inmediato la locución activa (por ejemplo, al salir de la pantalla). */
    fun detenerLectura() {
        controlarLecturaRecetaUseCase.detener()
        controlarReconocimientoVozUseCase.detenerEscucha()
    }

    /** Alterna la escucha de comandos de voz ("Continuar" / "Repetir"), evitando capturar el TTS. */
    fun onToggleEscuchaVoz() {
        if (observarEstadoVozUseCase().value.escuchando) {
            controlarReconocimientoVozUseCase.detenerEscucha()
            return
        }
        if (_uiState.value.ttsState.estaReproduciendo) {
            controlarLecturaRecetaUseCase.detener()
        }
        controlarReconocimientoVozUseCase.iniciarEscucha()
    }

    fun onPermisoVozDenegado(permanente: Boolean) {
        controlarReconocimientoVozUseCase.registrarPermisoDenegado(permanente)
    }

    fun iniciarTemporizador(minutos: Int) {
        val duracionSegundos = (minutos.coerceAtLeast(1)) * 60
        temporizadorJob?.cancel()
        controlarVibracionUseCase.cancelar()

        _uiState.update {
            it.copy(
                temporizadorState = it.temporizadorState.copy(
                    duracionTotalSegundos = duracionSegundos,
                    segundosRestantes = duracionSegundos,
                    corriendo = true,
                    finalizado = false,
                    vibradorDisponible = controlarVibracionUseCase.tieneVibrador(),
                ),
            )
        }

        temporizadorJob = viewModelScope.launch {
            while (_uiState.value.temporizadorState.segundosRestantes > 0) {
                delay(1000L)
                val restantes = (_uiState.value.temporizadorState.segundosRestantes - 1).coerceAtLeast(0)
                val termino = restantes == 0
                _uiState.update {
                    it.copy(
                        temporizadorState = it.temporizadorState.copy(
                            segundosRestantes = restantes,
                            corriendo = !termino,
                            finalizado = termino,
                        ),
                    )
                }
                if (termino) {
                    controlarVibracionUseCase.vibrarAlertaTemporizador()
                    _uiState.update { it.copy(mensaje = "¡Tiempo de cocina finalizado!") }
                }
            }
        }
    }

    fun pausarTemporizador() {
        temporizadorJob?.cancel()
        controlarVibracionUseCase.cancelar()
        _uiState.update {
            it.copy(temporizadorState = it.temporizadorState.copy(corriendo = false))
        }
    }

    fun reiniciarTemporizador() {
        temporizadorJob?.cancel()
        controlarVibracionUseCase.cancelar()
        _uiState.update {
            it.copy(
                temporizadorState = TemporizadorUiState(
                    vibradorDisponible = controlarVibracionUseCase.tieneVibrador(),
                ),
            )
        }
    }

    fun descartarAlertaTemporizador() {
        controlarVibracionUseCase.cancelar()
        _uiState.update {
            it.copy(temporizadorState = it.temporizadorState.copy(finalizado = false))
        }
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
                    controlarLecturaRecetaUseCase.detener()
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
                val sesionActual = obtenerSesionActualUseCase()
                val sesionActiva = sesionActual.autenticado
                val puedeGestionar = sesionActiva && sesionActual.usuario?.rol?.puedeGestionarRecetas == true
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
                        esPropietarioVerificado = puedeGestionar && combinada.esPropia,
                        followState = construirFollowStateBase(estado.followState, combinada, sesionActiva),
                    )
                }
                asegurarObservacionSeguimiento(recetaLocal, sesionActiva)
            }
        }
    }

    private fun construirFollowStateBase(
        previo: FollowUiState,
        receta: Receta,
        sesionActiva: Boolean,
    ): FollowUiState {
        val autorId = receta.autorId?.takeIf { it.isNotBlank() }
        val nombreAutor = receta.autorNombre?.takeIf { it.isNotBlank() }
        val usuario = obtenerSesionActualUseCase().usuario
        val rolPermitido = usuario?.rol?.puedeSeguirCocineros == true
        val esMismoUsuario = receta.esPropia || (autorId != null && usuario?.id == autorId)
        val puedeSeguir = sesionActiva && rolPermitido && autorId != null && !esMismoUsuario
        val cambioAutor = previo.cocineroId != autorId
        return previo.copy(
            cocineroId = autorId,
            nombreAutor = nombreAutor,
            puedeSeguir = puedeSeguir,
            siguiendo = when {
                !puedeSeguir -> false
                cambioAutor -> receta.siguiendoAutor
                else -> previo.siguiendo
            },
            esSimulado = if (!puedeSeguir || cambioAutor) false else previo.esSimulado,
            error = if (cambioAutor) null else previo.error,
        )
    }

    private fun refrescarSeguimientoSiAplica(receta: Receta, sesionActiva: Boolean) {
        val autorId = receta.autorId?.takeIf { it.isNotBlank() } ?: return
        val usuario = obtenerSesionActualUseCase().usuario
        val rolPermitido = usuario?.rol?.puedeSeguirCocineros == true
        val esMismoUsuario = receta.esPropia || usuario?.id == autorId
        if (!sesionActiva || !rolPermitido || esMismoUsuario) return
        viewModelScope.launch {
            refrescarEstadoSeguimientoUseCase(autorId)
        }
    }

    private fun asegurarObservacionSeguimiento(receta: Receta, sesionActiva: Boolean) {
        val autorId = receta.autorId?.takeIf { it.isNotBlank() }
        val sesion = obtenerSesionActualUseCase()
        val rolPermitido = sesion.usuario?.rol?.puedeSeguirCocineros == true
        val esMismoUsuario = receta.esPropia || (autorId != null && sesion.usuario?.id == autorId)
        val claveSesion = sesion.claveActor

        if (!sesionActiva || !rolPermitido || autorId == null || esMismoUsuario) {
            followObservacionJob?.cancel()
            cocineroObservado = null
            sesionFollowObservada = null
            return
        }

        if (followObservacionJob?.isActive == true && cocineroObservado == autorId && sesionFollowObservada == claveSesion) {
            return
        }

        cocineroObservado = autorId
        sesionFollowObservada = claveSesion
        followObservacionJob?.cancel()
        followObservacionJob = viewModelScope.launch {
            observarEstadoSeguimientoUseCase(autorId).collect { estadoFollow ->
                _uiState.update { estado ->
                    if (estado.followState.cocineroId != autorId || !estado.followState.puedeSeguir) {
                        return@update estado
                    }
                    estado.copy(
                        followState = estado.followState.copy(
                            siguiendo = estadoFollow.siguiendo,
                            esSimulado = estadoFollow.esSimulado,
                        ),
                    )
                }
            }
        }
    }

    private fun claveSesionActual(): String = obtenerSesionActualUseCase().claveActor

    private fun manejarSesionExpirada(mensaje: String?) {
        syncJob?.cancel()
        observacionJob?.cancel()
        followObservacionJob?.cancel()
        sesionObservada = null
        cocineroObservado = null
        sesionFollowObservada = null
        desasociarDispositivoFcmUseCase.marcarInvalidacionPendiente()
        cerrarSesionUseCase()
        viewModelScope.launch { desasociarDispositivoFcmUseCase.porSesionExpirada() }
        _uiState.update { estado ->
            val listaLimpiada = (estado.contenido as? DetalleContenido.Listo)?.let {
                DetalleContenido.Listo(it.receta.copy(esPropia = false, esFavorito = false))
            } ?: estado.contenido
            estado.copy(
                contenido = listaLimpiada,
                estaAutenticado = false,
                esPropietarioVerificado = false,
                followState = estado.followState.copy(
                    siguiendo = false,
                    cargando = false,
                    puedeSeguir = false,
                    error = null,
                ),
                actualizando = false,
                mensaje = mensaje ?: "Tu sesión expiró. Inicia sesión de nuevo.",
                sesionExpirada = true,
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        temporizadorJob?.cancel()
        controlarVibracionUseCase.cancelar()
        controlarLecturaRecetaUseCase.detener()
        controlarReconocimientoVozUseCase.liberar()
    }
}
