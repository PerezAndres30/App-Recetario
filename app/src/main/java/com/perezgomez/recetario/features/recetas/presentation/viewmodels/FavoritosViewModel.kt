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
import com.perezgomez.recetario.features.recetas.domain.usecases.GetFavoritosUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.ObservarFavoritosUseCase
import com.perezgomez.recetario.features.recetas.presentation.screens.FavoritosListaUi
import com.perezgomez.recetario.features.recetas.presentation.screens.FavoritosUiState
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
class FavoritosViewModel @Inject constructor(
    private val observarFavoritosUseCase: ObservarFavoritosUseCase,
    private val getFavoritosUseCase: GetFavoritosUseCase,
    private val alternarLikeUseCase: AlternarLikeRecetaUseCase,
    private val alternarFavoritoUseCase: AlternarFavoritoUseCase,
    private val obtenerSesionActualUseCase: ObtenerSesionActualUseCase,
    private val cerrarSesionUseCase: CerrarSesionUseCase,
    private val desasociarDispositivoFcmUseCase: DesasociarDispositivoFcmUseCase,
    private val observarConectividadUseCase: ObservarConectividadUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        obtenerSesionActualUseCase().let { sesion ->
            FavoritosUiState(
                nombreUsuario = sesion.usuario?.nombre.orEmpty(),
                puedeGestionarRecetas = sesion.autenticado && sesion.usuario?.rol?.puedeGestionarRecetas == true,
                sinConexion = !observarConectividadUseCase.estaConectado.value,
            )
        },
    )
    val uiState: StateFlow<FavoritosUiState> = _uiState.asStateFlow()

    private var observacionJob: Job? = null
    private var syncJob: Job? = null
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
                if (haSolicitadoCarga && obtenerSesionActualUseCase().autenticado && !_uiState.value.actualizando) {
                    cargar()
                }
            }
        }
        val sesion = obtenerSesionActualUseCase()
        if (sesion.autenticado) {
            asegurarObservacionCache(sesion.claveActor)
        }
    }

    fun cargar() {
        haSolicitadoCarga = true
        val sesion = obtenerSesionActualUseCase()
        if (!sesion.autenticado) {
            observacionJob?.cancel()
            syncJob?.cancel()
            sesionObservada = null
            _uiState.update {
                it.copy(
                    lista = FavoritosListaUi.Vacia,
                    nombreUsuario = "",
                    actualizando = false,
                    sesionCerrada = true,
                )
            }
            return
        }

        asegurarObservacionCache(sesion.claveActor)

        val yaHayDatos = _uiState.value.lista is FavoritosListaUi.Contenido
        _uiState.update {
            it.copy(
                lista = if (yaHayDatos) it.lista else FavoritosListaUi.Cargando,
                actualizando = true,
                nombreUsuario = sesion.usuario?.nombre.orEmpty(),
                puedeGestionarRecetas = sesion.usuario?.rol?.puedeGestionarRecetas == true,
                sesionExpirada = false,
            )
        }

        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            getFavoritosUseCase()
                .onSuccess { recetas ->
                    sincronizacionCompletada = true
                    _uiState.update {
                        it.copy(
                            lista = if (recetas.isEmpty()) FavoritosListaUi.Vacia else FavoritosListaUi.Contenido(recetas),
                            actualizando = false,
                        )
                    }
                }
                .onFailure { e ->
                    if (e is UnauthorizedException) {
                        manejarSesionExpirada(e.message)
                        return@onFailure
                    }
                    val texto = e.message ?: "No se pudieron cargar tus favoritos."
                    _uiState.update { estado ->
                        if (estado.lista is FavoritosListaUi.Contenido) {
                            estado.copy(mensaje = texto, actualizando = false)
                        } else {
                            estado.copy(lista = FavoritosListaUi.Error(texto), actualizando = false)
                        }
                    }
                }
        }
    }

    fun onToggleLike(recetaId: String) {
        val actual = _uiState.value
        if (actual.likesEnProceso.contains(recetaId)) return
        val recetas = (actual.lista as? FavoritosListaUi.Contenido)?.recetas ?: return
        val previa = recetas.find { it.id == recetaId } ?: return

        val nuevoLike = !previa.leDiLike
        val nuevoConteo = if (nuevoLike) previa.likesCount + 1 else (previa.likesCount - 1).coerceAtLeast(0)

        _uiState.update { estado ->
            estado.copy(
                likesEnProceso = estado.likesEnProceso + recetaId,
                lista = actualizarRecetaEnLista(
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
                    if (e is UnauthorizedException) {
                        _uiState.update { it.copy(likesEnProceso = it.likesEnProceso - recetaId) }
                        manejarSesionExpirada(e.message)
                        return@onFailure
                    }
                    _uiState.update { estado ->
                        estado.copy(
                            likesEnProceso = estado.likesEnProceso - recetaId,
                            lista = actualizarRecetaEnLista(estado.lista, previa),
                            mensaje = e.message ?: "No se pudo actualizar el me gusta.",
                        )
                    }
                }
        }
    }

    fun onQuitarFavorito(recetaId: String) {
        val actual = _uiState.value
        if (actual.favoritosEnProceso.contains(recetaId)) return
        val recetasPrevias = (actual.lista as? FavoritosListaUi.Contenido)?.recetas ?: return
        if (recetasPrevias.none { it.id == recetaId }) return

        val restantes = recetasPrevias.filterNot { it.id == recetaId }
        _uiState.update { estado ->
            estado.copy(
                favoritosEnProceso = estado.favoritosEnProceso + recetaId,
                lista = if (restantes.isEmpty()) FavoritosListaUi.Vacia else FavoritosListaUi.Contenido(restantes),
            )
        }

        viewModelScope.launch {
            alternarFavoritoUseCase(recetaId = recetaId, guardar = false)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            favoritosEnProceso = it.favoritosEnProceso - recetaId,
                            mensaje = "Receta quitada de favoritos",
                        )
                    }
                }
                .onFailure { e ->
                    if (e is UnauthorizedException) {
                        _uiState.update { it.copy(favoritosEnProceso = it.favoritosEnProceso - recetaId) }
                        manejarSesionExpirada(e.message)
                        return@onFailure
                    }
                    _uiState.update { estado ->
                        estado.copy(
                            favoritosEnProceso = estado.favoritosEnProceso - recetaId,
                            lista = FavoritosListaUi.Contenido(recetasPrevias),
                            mensaje = e.message ?: "No se pudo quitar de favoritos.",
                        )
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
        sesionObservada = null
        sincronizacionCompletada = false

        viewModelScope.launch {
            val desasociacionCompletada = withTimeoutOrNull(TIMEOUT_DESASOCIAR_FCM_MS) {
                desasociarDispositivoFcmUseCase()
            }
            if (desasociacionCompletada == null) {
                desasociarDispositivoFcmUseCase.marcarInvalidacionPendiente()
            }
            cerrarSesionUseCase()
            cerrandoSesion = false
            _uiState.update {
                it.copy(
                    lista = FavoritosListaUi.Vacia,
                    nombreUsuario = "",
                    likesEnProceso = emptySet(),
                    favoritosEnProceso = emptySet(),
                    sesionCerrada = true,
                )
            }
        }
    }

    private fun asegurarObservacionCache(claveSesion: String) {
        if (observacionJob?.isActive == true && sesionObservada == claveSesion) return
        sesionObservada = claveSesion
        observacionJob?.cancel()
        observacionJob = viewModelScope.launch {
            observarFavoritosUseCase().collect { favoritosLocales ->
                _uiState.update { estado ->
                    if (estado.sesionCerrada || estado.sesionExpirada) return@update estado
                    val visibles = favoritosLocales.filterNot { it.id in estado.favoritosEnProceso }
                    if (visibles.isNotEmpty()) {
                        val combinados = combinarLikesEnVuelo(estado, visibles)
                        estado.copy(lista = FavoritosListaUi.Contenido(combinados))
                    } else if (sincronizacionCompletada && !estado.actualizando) {
                        estado.copy(lista = FavoritosListaUi.Vacia)
                    } else {
                        estado
                    }
                }
            }
        }
    }

    private fun combinarLikesEnVuelo(estado: FavoritosUiState, locales: List<Receta>): List<Receta> {
        if (estado.likesEnProceso.isEmpty()) return locales
        val previas = (estado.lista as? FavoritosListaUi.Contenido)?.recetas?.associateBy { it.id }.orEmpty()
        return locales.map { local ->
            val previa = previas[local.id] ?: return@map local
            if (local.id in estado.likesEnProceso) {
                local.copy(likesCount = previa.likesCount, leDiLike = previa.leDiLike)
            } else {
                local
            }
        }
    }

    private fun manejarSesionExpirada(mensaje: String?) {
        syncJob?.cancel()
        observacionJob?.cancel()
        sesionObservada = null
        desasociarDispositivoFcmUseCase.marcarInvalidacionPendiente()
        cerrarSesionUseCase()
        viewModelScope.launch { desasociarDispositivoFcmUseCase.porSesionExpirada() }
        _uiState.update {
            it.copy(
                lista = FavoritosListaUi.Vacia,
                nombreUsuario = "",
                actualizando = false,
                mensaje = mensaje ?: "Tu sesión expiró. Inicia sesión de nuevo.",
                sesionExpirada = true,
            )
        }
    }

    private fun actualizarRecetaEnLista(lista: FavoritosListaUi, receta: Receta): FavoritosListaUi =
        actualizarRecetaPorId(lista, receta.id) { receta }

    private inline fun actualizarRecetaPorId(
        lista: FavoritosListaUi,
        recetaId: String,
        transformar: (Receta) -> Receta,
    ): FavoritosListaUi {
        val contenido = lista as? FavoritosListaUi.Contenido ?: return lista
        return FavoritosListaUi.Contenido(
            contenido.recetas.map { if (it.id == recetaId) transformar(it) else it },
        )
    }

    private companion object {
        const val TIMEOUT_DESASOCIAR_FCM_MS = 3_000L
    }
}
