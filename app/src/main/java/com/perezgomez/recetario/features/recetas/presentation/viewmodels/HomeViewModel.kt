package com.perezgomez.recetario.features.recetas.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.perezgomez.recetario.core.domain.error.UnauthorizedException
import com.perezgomez.recetario.core.domain.usecase.ObservarConectividadUseCase
import com.perezgomez.recetario.core.notificaciones.domain.fcm.DesasociarDispositivoFcmUseCase
import com.perezgomez.recetario.features.auth.domain.usecases.CerrarSesionUseCase
import com.perezgomez.recetario.features.auth.domain.usecases.ObtenerSesionActualUseCase
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.features.recetas.domain.usecases.AlternarFavoritoUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.AlternarLikeRecetaUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.EliminarRecetaPropiaUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.GetMisRecetasUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.ObservarCatalogoRecetasUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.ObservarMisRecetasUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.RefrescarCatalogoRecetasUseCase
import com.perezgomez.recetario.features.recetas.presentation.screens.HomeUiState
import com.perezgomez.recetario.features.recetas.presentation.screens.ListaUi
import com.perezgomez.recetario.features.recetas.presentation.screens.ModoHome
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val observarCatalogoUseCase: ObservarCatalogoRecetasUseCase,
    private val refrescarCatalogoUseCase: RefrescarCatalogoRecetasUseCase,
    private val observarMisRecetasUseCase: ObservarMisRecetasUseCase,
    private val getMisRecetasUseCase: GetMisRecetasUseCase,
    private val eliminarRecetaPropiaUseCase: EliminarRecetaPropiaUseCase,
    private val alternarLikeUseCase: AlternarLikeRecetaUseCase,
    private val alternarFavoritoUseCase: AlternarFavoritoUseCase,
    private val obtenerSesionActualUseCase: ObtenerSesionActualUseCase,
    private val cerrarSesionUseCase: CerrarSesionUseCase,
    private val desasociarDispositivoFcmUseCase: DesasociarDispositivoFcmUseCase,
    private val observarConectividadUseCase: ObservarConectividadUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        obtenerSesionActualUseCase().let { sesion ->
            val puedeGestionar = sesion.autenticado && sesion.usuario?.rol?.puedeGestionarRecetas == true
            HomeUiState(
                estaAutenticado = sesion.autenticado,
                puedeGestionarRecetas = puedeGestionar,
                nombreUsuario = sesion.usuario?.nombre.orEmpty(),
                modo = if (puedeGestionar) ModoHome.MIS_RECETAS else ModoHome.EXPLORAR,
                sinConexion = !observarConectividadUseCase.estaConectado.value,
            )
        },
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var observacionJob: Job? = null
    private var syncJob: Job? = null
    private var modoObservado: ModoHome? = null
    private var sesionObservada: String? = null
    private var sincronizacionCompletada: Boolean = false
    private var haSolicitadoCarga: Boolean = false

    init {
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
        asegurarObservacionCache(_uiState.value.modo, claveSesionActual())
    }

    fun configurarModo(modo: ModoHome) {
        val sesion = obtenerSesionActualUseCase()
        val puedeGestionar = sesion.autenticado && sesion.usuario?.rol?.puedeGestionarRecetas == true
        val modoEfectivo = if (modo == ModoHome.MIS_RECETAS && !puedeGestionar) ModoHome.EXPLORAR else modo
        val claveSesion = sesion.claveActor
        val cambioModoOSesion = modoObservado != modoEfectivo || sesionObservada != claveSesion
        if (cambioModoOSesion) {
            sincronizacionCompletada = false
        }
        _uiState.update {
            it.copy(
                modo = modoEfectivo,
                estaAutenticado = sesion.autenticado,
                puedeGestionarRecetas = puedeGestionar,
                nombreUsuario = sesion.usuario?.nombre.orEmpty(),
            )
        }
        asegurarObservacionCache(modoEfectivo, claveSesion)
    }

    /** Se llama al entrar/volver a primer plano, al pulsar Actualizar/Reintentar o al recuperar conexión. */
    fun cargar() {
        haSolicitadoCarga = true
        val sesion = obtenerSesionActualUseCase()
        val puedeGestionar = sesion.autenticado && sesion.usuario?.rol?.puedeGestionarRecetas == true
        val modoActual = if (_uiState.value.modo == ModoHome.MIS_RECETAS && !puedeGestionar) {
            ModoHome.EXPLORAR
        } else {
            _uiState.value.modo
        }
        asegurarObservacionCache(modoActual, sesion.claveActor)

        val yaHayDatos = _uiState.value.lista is ListaUi.Contenido
        _uiState.update {
            it.copy(
                modo = modoActual,
                lista = if (yaHayDatos) it.lista else ListaUi.Cargando,
                actualizando = true,
                estaAutenticado = sesion.autenticado,
                puedeGestionarRecetas = puedeGestionar,
                nombreUsuario = sesion.usuario?.nombre.orEmpty(),
                sesionExpirada = false,
            )
        }

        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            val resultado = when (modoActual) {
                ModoHome.EXPLORAR -> refrescarCatalogoUseCase()
                ModoHome.MIS_RECETAS -> getMisRecetasUseCase()
            }
            resultado
                .onSuccess { recetas ->
                    sincronizacionCompletada = true
                    _uiState.update { estado ->
                        estado.copy(
                            lista = if (recetas.isEmpty()) ListaUi.Vacia else ListaUi.Contenido(recetas),
                            actualizando = false,
                        )
                    }
                }
                .onFailure { e ->
                    if (e is UnauthorizedException) {
                        manejarSesionExpirada(e.message)
                        return@onFailure
                    }
                    val texto = e.message ?: "No se pudieron cargar las recetas."
                    _uiState.update { estado ->
                        if (estado.lista is ListaUi.Contenido) {
                            estado.copy(mensaje = texto, actualizando = false)
                        } else {
                            estado.copy(lista = ListaUi.Error(texto), actualizando = false)
                        }
                    }
                }
        }
    }

    fun onToggleLike(recetaId: String) {
        val actual = _uiState.value
        if (actual.likesEnProceso.contains(recetaId)) return
        val contenido = actual.lista as? ListaUi.Contenido ?: return
        val previa = contenido.recetas.find { it.id == recetaId } ?: return

        val nuevoLike = !previa.leDiLike
        val nuevoConteo = if (nuevoLike) previa.likesCount + 1 else (previa.likesCount - 1).coerceAtLeast(0)

        _uiState.update { estado ->
            estado.copy(
                likesEnProceso = estado.likesEnProceso + recetaId,
                lista = actualizarReceta(
                    estado.lista,
                    previa.copy(likesCount = nuevoConteo, leDiLike = nuevoLike),
                ),
            )
        }

        viewModelScope.launch {
            alternarLikeUseCase(recetaId = recetaId, darLike = nuevoLike)
                .onSuccess { confirmado ->
                    _uiState.update { estado ->
                        estado.copy(
                            likesEnProceso = estado.likesEnProceso - recetaId,
                            lista = actualizarRecetaPorId(estado.lista, recetaId) {
                                it.copy(likesCount = confirmado.likesCount, leDiLike = confirmado.leDiLike)
                            },
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update { estado ->
                        estado.copy(
                            likesEnProceso = estado.likesEnProceso - recetaId,
                            lista = actualizarReceta(estado.lista, previa),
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

    fun onToggleFavorito(recetaId: String) {
        val actual = _uiState.value
        if (actual.favoritosEnProceso.contains(recetaId)) return
        if (!obtenerSesionActualUseCase().autenticado) {
            _uiState.update { it.copy(mensaje = "Inicia sesión para guardar recetas en favoritos.") }
            return
        }

        val contenido = actual.lista as? ListaUi.Contenido ?: return
        val previa = contenido.recetas.find { it.id == recetaId } ?: return
        val nuevoFavorito = !previa.esFavorito

        _uiState.update { estado ->
            estado.copy(
                favoritosEnProceso = estado.favoritosEnProceso + recetaId,
                lista = actualizarReceta(estado.lista, previa.copy(esFavorito = nuevoFavorito)),
            )
        }

        viewModelScope.launch {
            alternarFavoritoUseCase(recetaId = recetaId, guardar = nuevoFavorito)
                .onSuccess { confirmado ->
                    _uiState.update { estado ->
                        estado.copy(
                            favoritosEnProceso = estado.favoritosEnProceso - recetaId,
                            lista = actualizarRecetaPorId(estado.lista, recetaId) {
                                it.copy(esFavorito = confirmado)
                            },
                            mensaje = if (confirmado) "Guardada en favoritos" else "Quitada de favoritos",
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update { estado ->
                        estado.copy(
                            favoritosEnProceso = estado.favoritosEnProceso - recetaId,
                            lista = actualizarReceta(estado.lista, previa),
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

    fun onEliminarClick(receta: Receta) {
        if (!obtenerSesionActualUseCase().autenticado || !receta.esPropia) return
        _uiState.update { it.copy(recetaAEliminar = receta) }
    }

    fun onCancelarEliminar() = _uiState.update { it.copy(recetaAEliminar = null) }

    fun onConfirmarEliminar() {
        val receta = _uiState.value.recetaAEliminar ?: return
        if (!obtenerSesionActualUseCase().autenticado || !receta.esPropia) {
            _uiState.update { it.copy(recetaAEliminar = null) }
            return
        }
        if (_uiState.value.eliminando) return

        _uiState.update { it.copy(eliminando = true) }
        viewModelScope.launch {
            eliminarRecetaPropiaUseCase(receta.id, receta.esPropia)
                .onSuccess {
                    _uiState.update { estado ->
                        val restantes = (estado.lista as? ListaUi.Contenido)?.recetas
                            .orEmpty()
                            .filterNot { it.id == receta.id }
                        estado.copy(
                            lista = if (restantes.isEmpty()) ListaUi.Vacia else ListaUi.Contenido(restantes),
                            recetaAEliminar = null,
                            eliminando = false,
                            mensaje = "Receta eliminada",
                        )
                    }
                }
                .onFailure { e ->
                    if (e is UnauthorizedException) {
                        _uiState.update { it.copy(recetaAEliminar = null, eliminando = false) }
                        manejarSesionExpirada(e.message)
                    } else {
                        _uiState.update {
                            it.copy(recetaAEliminar = null, eliminando = false, mensaje = e.message)
                        }
                    }
                }
        }
    }

    fun onMensajeMostrado() = _uiState.update { it.copy(mensaje = null) }

    private var cerrandoSesion: Boolean = false

    fun onCerrarSesion() {
        if (cerrandoSesion) return
        cerrandoSesion = true
        syncJob?.cancel()
        observacionJob?.cancel()
        modoObservado = null
        sesionObservada = null
        sincronizacionCompletada = false

        viewModelScope.launch {
            // Desasocia el dispositivo con `DELETE /devices` mientras el JWT sigue activo.
            // Si excede el tiempo de espera, marcamos invalidación pendiente para revocar el token sin retener el JWT.
            val desasociacionCompletada = withTimeoutOrNull(TIMEOUT_DESASOCIAR_FCM_MS) {
                desasociarDispositivoFcmUseCase()
            }
            if (desasociacionCompletada == null) {
                desasociarDispositivoFcmUseCase.marcarInvalidacionPendiente()
            }
            cerrarSesionUseCase()
            cerrandoSesion = false
            _uiState.update { estado ->
                val listaPublicaLimpia = when {
                    estado.modo == ModoHome.MIS_RECETAS -> ListaUi.Vacia
                    estado.lista is ListaUi.Contenido -> ListaUi.Contenido(
                        estado.lista.recetas.map { it.copy(esPropia = false, esFavorito = false) },
                    )
                    else -> estado.lista
                }
                estado.copy(
                    sesionCerrada = true,
                    estaAutenticado = false,
                    puedeGestionarRecetas = false,
                    nombreUsuario = "",
                    modo = ModoHome.EXPLORAR,
                    lista = listaPublicaLimpia,
                )
            }
        }
    }

    private fun asegurarObservacionCache(modo: ModoHome, claveSesion: String) {
        if (observacionJob?.isActive == true && modoObservado == modo && sesionObservada == claveSesion) {
            return
        }
        modoObservado = modo
        sesionObservada = claveSesion
        observacionJob?.cancel()

        val flujo = when (modo) {
            ModoHome.EXPLORAR -> observarCatalogoUseCase()
            ModoHome.MIS_RECETAS -> observarMisRecetasUseCase()
        }

        observacionJob = viewModelScope.launch {
            flujo.collect { recetasLocales ->
                _uiState.update { estado ->
                    if (estado.sesionCerrada || estado.sesionExpirada) return@update estado
                    if (recetasLocales.isNotEmpty()) {
                        val combinadas = combinarConCambiosEnVuelo(estado, recetasLocales)
                        estado.copy(lista = ListaUi.Contenido(combinadas))
                    } else if (sincronizacionCompletada && !estado.actualizando) {
                        estado.copy(lista = ListaUi.Vacia)
                    } else {
                        estado
                    }
                }
            }
        }
    }

    /** Preserva actualizaciones optimistas en curso para evitar parpadeos mientras responde la API. */
    private fun combinarConCambiosEnVuelo(estado: HomeUiState, locales: List<Receta>): List<Receta> {
        if (estado.likesEnProceso.isEmpty() && estado.favoritosEnProceso.isEmpty()) return locales
        val previas = (estado.lista as? ListaUi.Contenido)?.recetas?.associateBy { it.id }.orEmpty()
        return locales.map { local ->
            val previa = previas[local.id] ?: return@map local
            var resultado = local
            if (local.id in estado.likesEnProceso) {
                resultado = resultado.copy(likesCount = previa.likesCount, leDiLike = previa.leDiLike)
            }
            if (local.id in estado.favoritosEnProceso) {
                resultado = resultado.copy(esFavorito = previa.esFavorito)
            }
            resultado
        }
    }

    private fun claveSesionActual(): String = obtenerSesionActualUseCase().claveActor

    private fun manejarSesionExpirada(mensaje: String?) {
        syncJob?.cancel()
        observacionJob?.cancel()
        modoObservado = null
        sesionObservada = null
        desasociarDispositivoFcmUseCase.marcarInvalidacionPendiente()
        cerrarSesionUseCase()
        viewModelScope.launch { desasociarDispositivoFcmUseCase.porSesionExpirada() }
        _uiState.update { estado ->
            val listaSinPrivados = when {
                estado.modo == ModoHome.MIS_RECETAS -> ListaUi.Vacia
                estado.lista is ListaUi.Contenido -> ListaUi.Contenido(
                    estado.lista.recetas.map { it.copy(esPropia = false, esFavorito = false) },
                )
                else -> estado.lista
            }
            estado.copy(
                estaAutenticado = false,
                puedeGestionarRecetas = false,
                nombreUsuario = "",
                actualizando = false,
                lista = listaSinPrivados,
                mensaje = mensaje ?: "Tu sesión expiró. Inicia sesión de nuevo.",
                sesionExpirada = true,
            )
        }
    }

    private fun actualizarReceta(lista: ListaUi, receta: Receta): ListaUi =
        actualizarRecetaPorId(lista, receta.id) { receta }

    private inline fun actualizarRecetaPorId(
        lista: ListaUi,
        recetaId: String,
        transformar: (Receta) -> Receta,
    ): ListaUi {
        val contenido = lista as? ListaUi.Contenido ?: return lista
        return ListaUi.Contenido(
            contenido.recetas.map { if (it.id == recetaId) transformar(it) else it },
        )
    }

    private companion object {
        const val TIMEOUT_DESASOCIAR_FCM_MS = 3_000L
    }
}
