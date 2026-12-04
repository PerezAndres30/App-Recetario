package com.perezgomez.recetario.features.recetas.presentation.viewmodels

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.perezgomez.recetario.core.domain.error.UnauthorizedException
import com.perezgomez.recetario.core.domain.validation.Validadores
import com.perezgomez.recetario.core.hardware.storage.domain.EliminarFotoTemporalUseCase
import com.perezgomez.recetario.core.hardware.storage.domain.PrepararCapturaFotoUseCase
import com.perezgomez.recetario.core.navigation.Rutas
import com.perezgomez.recetario.core.notificaciones.domain.fcm.DesasociarDispositivoFcmUseCase
import com.perezgomez.recetario.features.auth.domain.usecases.CerrarSesionUseCase
import com.perezgomez.recetario.features.auth.domain.usecases.ObtenerSesionActualUseCase
import com.perezgomez.recetario.features.recetas.domain.entities.CambioImagen
import com.perezgomez.recetario.features.recetas.domain.entities.Ingrediente
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.features.recetas.domain.usecases.ActualizarRecetaUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.CrearRecetaUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.DescartarImagenTemporalUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.ObtenerRecetaUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.PrepararImagenRecetaUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.SubirImagenRecetaUseCase
import com.perezgomez.recetario.features.recetas.presentation.screens.FormErrores
import com.perezgomez.recetario.features.recetas.presentation.screens.FormUiState
import com.perezgomez.recetario.features.recetas.presentation.screens.IngredienteForm
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Un solo ViewModel para crear y editar: si llega un id por navegación, precarga la receta. */
@HiltViewModel
class FormViewModel @Inject constructor(
    private val obtenerRecetaUseCase: ObtenerRecetaUseCase,
    private val crearRecetaUseCase: CrearRecetaUseCase,
    private val actualizarRecetaUseCase: ActualizarRecetaUseCase,
    private val subirImagenRecetaUseCase: SubirImagenRecetaUseCase,
    private val obtenerSesionActualUseCase: ObtenerSesionActualUseCase,
    private val cerrarSesionUseCase: CerrarSesionUseCase,
    private val desasociarDispositivoFcmUseCase: DesasociarDispositivoFcmUseCase,
    private val prepararImagenRecetaUseCase: PrepararImagenRecetaUseCase,
    private val descartarImagenTemporalUseCase: DescartarImagenTemporalUseCase,
    private val prepararCapturaFotoUseCase: PrepararCapturaFotoUseCase,
    private val eliminarFotoTemporalUseCase: EliminarFotoTemporalUseCase,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val recetaId: String? = savedStateHandle[Rutas.ARG_ID]
    private var creadaEn: String = ""
    private var imagenOriginalUrl: String? = null
    private var rutaCapturaCamaraPendiente: String?
        get() = savedStateHandle[KEY_RUTA_CAMARA_PENDIENTE]
        set(value) {
            savedStateHandle[KEY_RUTA_CAMARA_PENDIENTE] = value
        }

    private val _uiState = MutableStateFlow(
        FormUiState(esEdicion = recetaId != null, cargando = recetaId != null),
    )
    val uiState: StateFlow<FormUiState> = _uiState.asStateFlow()

    init {
        if (recetaId != null) cargarReceta(recetaId)
    }

    fun cargarReceta(id: String = recetaId.orEmpty()) {
        if (id.isEmpty()) return
        _uiState.update { it.copy(cargando = true, error = null, errorCargaInicial = null) }
        viewModelScope.launch {
            obtenerRecetaUseCase(id)
                .onSuccess { receta ->
                    creadaEn = receta.creadaEn
                    imagenOriginalUrl = receta.imagenUrl
                    _uiState.update {
                        it.copy(
                            cargando = false,
                            errorCargaInicial = null,
                            titulo = receta.titulo,
                            descripcion = receta.descripcion,
                            categoria = receta.categoria,
                            tiempoMinutos = receta.tiempoMinutos.toString(),
                            porciones = receta.porciones.toString(),
                            ingredientes = receta.ingredientes
                                .map { i -> IngredienteForm(i.nombre, i.cantidad, i.unidad) }
                                .ifEmpty { listOf(IngredienteForm()) },
                            pasos = receta.pasos.ifEmpty { listOf("") },
                            imagenUrlActual = receta.imagenUrl,
                        )
                    }
                }
                .onFailure { e ->
                    if (e is UnauthorizedException) {
                        manejarSesionExpirada(e.message)
                    } else {
                        val mensaje = e.message ?: "No se pudo cargar la receta para editar."
                        _uiState.update { it.copy(cargando = false, error = mensaje, errorCargaInicial = mensaje) }
                    }
                }
        }
    }

    // ---- eventos de la UI -------------------------------------------------

    fun onTituloChange(valor: String) =
        _uiState.update { it.copy(titulo = valor, errores = it.errores.copy(titulo = null)) }

    fun onDescripcionChange(valor: String) =
        _uiState.update { it.copy(descripcion = valor, errores = it.errores.copy(descripcion = null)) }

    fun onCategoriaChange(valor: String) =
        _uiState.update { it.copy(categoria = valor, errores = it.errores.copy(categoria = null)) }

    fun onTiempoChange(valor: String) =
        _uiState.update {
            it.copy(tiempoMinutos = valor.filter(Char::isDigit), errores = it.errores.copy(tiempo = null))
        }

    fun onPorcionesChange(valor: String) =
        _uiState.update {
            it.copy(porciones = valor.filter(Char::isDigit), errores = it.errores.copy(porciones = null))
        }

    fun onIngredienteChange(indice: Int, ingrediente: IngredienteForm) =
        _uiState.update {
            it.copy(
                ingredientes = it.ingredientes.mapIndexed { i, actual -> if (i == indice) ingrediente else actual },
                errores = it.errores.copy(ingredientes = null),
            )
        }

    fun onAgregarIngrediente() =
        _uiState.update { it.copy(ingredientes = it.ingredientes + IngredienteForm()) }

    fun onQuitarIngrediente(indice: Int) =
        _uiState.update {
            if (it.ingredientes.size <= 1) it
            else it.copy(ingredientes = it.ingredientes.filterIndexed { i, _ -> i != indice })
        }

    fun onPasoChange(indice: Int, texto: String) =
        _uiState.update {
            it.copy(
                pasos = it.pasos.mapIndexed { i, actual -> if (i == indice) texto else actual },
                errores = it.errores.copy(pasos = null),
            )
        }

    fun onAgregarPaso() = _uiState.update { it.copy(pasos = it.pasos + "") }

    fun onQuitarPaso(indice: Int) =
        _uiState.update {
            if (it.pasos.size <= 1) it else it.copy(pasos = it.pasos.filterIndexed { i, _ -> i != indice })
        }

    // ---- foto -------------------------------------------------------------

    /**
     * Solicita a la capa de dominio/almacenamiento un archivo temporal y su URI segura
     * para lanzar la cámara del sistema sin acoplar la UI a `File` ni `FileProvider`.
     */
    fun onSolicitarCapturaCamara(): String? {
        if (_uiState.value.procesandoImagen || _uiState.value.guardando) return null
        limpiarCapturaCamaraPendiente()
        return prepararCapturaFotoUseCase().fold(
            onSuccess = { destino ->
                rutaCapturaCamaraPendiente = destino.rutaArchivo
                _uiState.update { it.copy(error = null) }
                destino.uri
            },
            onFailure = { e ->
                _uiState.update {
                    it.copy(error = e.message ?: "No se pudo preparar la cámara en este dispositivo.")
                }
                null
            },
        )
    }

    /** Limpia el archivo temporal si la cámara falló al abrirse (p. ej. sin app de cámara o permiso). */
    fun onFalloAbrirCamara(mensaje: String) {
        limpiarCapturaCamaraPendiente()
        _uiState.update { it.copy(error = mensaje) }
    }

    /**
     * Procesa el resultado de la cámara:
     * - Si el usuario canceló (`tomada == false`), elimina el archivo temporal sin error.
     * - Si se tomó la foto, la comprime y elimina el archivo crudo al concluir el procesamiento.
     */
    fun onResultadoCapturaCamara(tomada: Boolean, uriCaptura: String?) {
        val rutaCruda = rutaCapturaCamaraPendiente
        rutaCapturaCamaraPendiente = null
        if (!tomada || uriCaptura.isNullOrBlank()) {
            if (rutaCruda != null) eliminarFotoTemporalUseCase(rutaCruda)
            return
        }
        onFotoElegida(origen = uriCaptura, rutaCrudaALimpiar = rutaCruda)
    }

    /** La cámara o la galería devolvieron [origen] (uri): se comprime y queda como vista previa. */
    fun onFotoElegida(origen: String, rutaCrudaALimpiar: String? = null) {
        if (_uiState.value.procesandoImagen || _uiState.value.guardando) {
            if (rutaCrudaALimpiar != null) eliminarFotoTemporalUseCase(rutaCrudaALimpiar)
            return
        }
        _uiState.update { it.copy(procesandoImagen = true, error = null) }
        viewModelScope.launch {
            try {
                prepararImagenRecetaUseCase(origen)
                    .onSuccess { lista ->
                        _uiState.value.imagenLocal?.let(descartarImagenTemporalUseCase::invoke)
                        _uiState.update { it.copy(procesandoImagen = false, imagenLocal = lista.ruta) }
                    }
                    .onFailure { e -> _uiState.update { it.copy(procesandoImagen = false, error = e.message) } }
            } finally {
                if (rutaCrudaALimpiar != null) eliminarFotoTemporalUseCase(rutaCrudaALimpiar)
            }
        }
    }

    /** Quita la foto de la vista previa: la nueva (si había) y la que ya tenía la receta. */
    fun onQuitarFoto() {
        _uiState.value.imagenLocal?.let(descartarImagenTemporalUseCase::invoke)
        _uiState.update { it.copy(imagenLocal = null, imagenUrlActual = null) }
    }

    fun onFotoError(mensaje: String) = _uiState.update { it.copy(error = mensaje) }

    private fun limpiarCapturaCamaraPendiente() {
        val pendiente = rutaCapturaCamaraPendiente
        rutaCapturaCamaraPendiente = null
        if (pendiente != null) eliminarFotoTemporalUseCase(pendiente)
    }

    override fun onCleared() {
        super.onCleared()
        limpiarCapturaCamaraPendiente()
        // Si salió sin guardar, el archivo temporal ya no sirve.
        if (!_uiState.value.guardado) _uiState.value.imagenLocal?.let(descartarImagenTemporalUseCase::invoke)
    }

    fun onGuardar() {
        val actual = _uiState.value
        if (actual.guardando || actual.cargando || actual.procesandoImagen) return

        if (!obtenerSesionActualUseCase().autenticado) {
            _uiState.update { it.copy(error = "Debes iniciar sesión para crear o editar recetas.") }
            return
        }

        val errores = validar(actual)
        if (errores.hayErrores()) {
            _uiState.update { it.copy(errores = errores, error = null) }
            return
        }

        val receta = Receta(
            id = recetaId.orEmpty(),
            titulo = actual.titulo.trim(),
            descripcion = actual.descripcion.trim(),
            categoria = actual.categoria,
            tiempoMinutos = actual.tiempoMinutos.trim().toInt(),
            porciones = actual.porciones.trim().toInt(),
            ingredientes = actual.ingredientes
                .filter { it.nombre.isNotBlank() }
                .map { Ingrediente(it.nombre.trim(), it.cantidad.trim(), it.unidad.trim()) },
            pasos = actual.pasos.filter { it.isNotBlank() },
            creadaEn = creadaEn,
        )

        _uiState.update { it.copy(guardando = true, error = null) }
        viewModelScope.launch {
            if (recetaId == null) guardarNueva(receta, actual.imagenLocal) else guardarEdicion(receta, actual)
        }
    }

    /** Receta nueva: primero se guarda el texto (así existe un id) y después se sube la foto. */
    private suspend fun guardarNueva(receta: Receta, fotoLocal: String?) {
        val creada = crearRecetaUseCase(receta).getOrElse { e ->
            if (e is UnauthorizedException) {
                manejarSesionExpirada(e.message)
            } else {
                _uiState.update { it.copy(guardando = false, error = e.message) }
            }
            return
        }
        var mensaje = "Receta creada"
        if (fotoLocal != null) {
            val subida = subirImagenRecetaUseCase(creada.id, fotoLocal)
                .mapCatching { img ->
                    actualizarRecetaUseCase(creada, CambioImagen.Establecer(img.url, img.publicId)).getOrThrow()
                }
            if (subida.isFailure) {
                val errorSubida = subida.exceptionOrNull()
                if (errorSubida is UnauthorizedException) {
                    descartarImagenTemporalUseCase(fotoLocal)
                    manejarSesionExpirada(errorSubida.message)
                    return
                }
                mensaje = "Receta creada, pero la foto no se pudo subir. Edita la receta para intentarlo otra vez."
            }
            descartarImagenTemporalUseCase(fotoLocal)
        }
        _uiState.update { it.copy(guardando = false, guardado = true, mensajeExito = mensaje) }
    }

    /** Edición: si hay foto nueva se sube primero; si falla, no se guarda nada y se puede reintentar. */
    private suspend fun guardarEdicion(receta: Receta, actual: FormUiState) {
        val cambio: CambioImagen = if (actual.imagenLocal != null) {
            val img = subirImagenRecetaUseCase(receta.id, actual.imagenLocal).getOrElse { e ->
                if (e is UnauthorizedException) {
                    manejarSesionExpirada(e.message)
                } else {
                    _uiState.update { it.copy(guardando = false, error = e.message) }
                }
                return
            }
            CambioImagen.Establecer(img.url, img.publicId)
        } else if (imagenOriginalUrl != null && actual.imagenUrlActual == null) {
            CambioImagen.Quitar
        } else {
            CambioImagen.Mantener
        }

        actualizarRecetaUseCase(receta, cambio)
            .onSuccess {
                actual.imagenLocal?.let(descartarImagenTemporalUseCase::invoke)
                _uiState.update { it.copy(guardando = false, guardado = true, mensajeExito = "Receta actualizada") }
            }
            .onFailure { e ->
                if (e is UnauthorizedException) {
                    manejarSesionExpirada(e.message)
                } else {
                    _uiState.update { it.copy(guardando = false, error = e.message) }
                }
            }
    }

    private fun manejarSesionExpirada(mensaje: String?) {
        desasociarDispositivoFcmUseCase.marcarInvalidacionPendiente()
        cerrarSesionUseCase()
        viewModelScope.launch { desasociarDispositivoFcmUseCase.porSesionExpirada() }
        _uiState.update {
            it.copy(
                cargando = false,
                guardando = false,
                sesionExpirada = true,
                error = mensaje ?: "Tu sesión expiró. Inicia sesión de nuevo.",
            )
        }
    }

    // ---- validación -------------------------------------------------------

    private fun validar(s: FormUiState) = FormErrores(
        titulo = Validadores.obligatorio(s.titulo, "El título")
            ?: Validadores.longitudMaxima(s.titulo.trim(), "El título", 120),
        descripcion = Validadores.longitudMaxima(s.descripcion.trim(), "La descripción", 1000),
        categoria = if (s.categoria.isBlank()) "Elige una categoría" else null,
        tiempo = Validadores.enteroEnRango(s.tiempoMinutos, "El tiempo", 0, 100000),
        porciones = Validadores.enteroEnRango(s.porciones, "Las porciones", 1, 1000),
        ingredientes = if (s.ingredientes.none { it.nombre.isNotBlank() }) "Agrega al menos un ingrediente" else null,
        pasos = if (s.pasos.none { it.isNotBlank() }) "Agrega al menos un paso" else null,
    )

    companion object {
        private const val KEY_RUTA_CAMARA_PENDIENTE = "ruta_camara_pendiente"
    }
}
