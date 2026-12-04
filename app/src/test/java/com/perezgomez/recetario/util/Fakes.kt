package com.perezgomez.recetario.util

import com.perezgomez.recetario.core.domain.error.AppException
import com.perezgomez.recetario.core.domain.error.ForbiddenException
import com.perezgomez.recetario.core.domain.error.UnauthorizedException
import com.perezgomez.recetario.core.hardware.storage.domain.AlmacenTemporalFotos
import com.perezgomez.recetario.core.hardware.storage.domain.CapturaFotoTemporal
import com.perezgomez.recetario.core.hardware.tts.domain.TtsEngine
import com.perezgomez.recetario.core.hardware.tts.domain.TtsEventListener
import com.perezgomez.recetario.core.hardware.vibracion.domain.VibradorEngine
import com.perezgomez.recetario.core.hardware.voz.domain.ComandoVoz
import com.perezgomez.recetario.core.hardware.voz.domain.EstadoVoz
import com.perezgomez.recetario.core.hardware.voz.domain.ReconocedorVozEngine
import com.perezgomez.recetario.core.network.ObservadorConectividad
import com.perezgomez.recetario.core.notificaciones.domain.fcm.DispositivoFcmRepository
import com.perezgomez.recetario.core.notificaciones.domain.fcm.EstadoRegistroFcm
import com.perezgomez.recetario.core.notificaciones.domain.fcm.FcmTokenProvider
import com.perezgomez.recetario.core.notificaciones.domain.fcm.FcmTokenStorage
import com.perezgomez.recetario.features.auth.domain.entities.RolUsuario
import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import com.perezgomez.recetario.features.auth.domain.repositories.SessionStorage
import com.perezgomez.recetario.features.auth.domain.repositories.VisitorStorage
import com.perezgomez.recetario.features.follow.data.datasources.local.SeguimientoDao
import com.perezgomez.recetario.features.follow.data.datasources.local.SeguimientoEntity
import com.perezgomez.recetario.features.follow.domain.entities.CocineroSeguido
import com.perezgomez.recetario.features.follow.domain.entities.EstadoSeguimiento
import com.perezgomez.recetario.features.follow.domain.repositories.FollowRepository
import com.perezgomez.recetario.features.recetas.data.datasources.local.RecetaConEstadoRow
import com.perezgomez.recetario.features.recetas.data.datasources.local.RecetaDao
import com.perezgomez.recetario.features.recetas.data.datasources.local.RecetaEntity
import com.perezgomez.recetario.features.recetas.data.datasources.local.RecetaEstadoUsuarioEntity
import com.perezgomez.recetario.features.recetas.domain.entities.CambioImagen
import com.perezgomez.recetario.features.recetas.domain.entities.EventoSocialReceta
import com.perezgomez.recetario.features.recetas.domain.entities.ImagenSubida
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.features.recetas.domain.entities.ResultadoLike
import com.perezgomez.recetario.features.recetas.domain.imagen.ImagenLista
import com.perezgomez.recetario.features.recetas.domain.imagen.ProcesadorImagen
import com.perezgomez.recetario.features.recetas.domain.repositories.ImagenRepository
import com.perezgomez.recetario.features.recetas.domain.repositories.RecetaRepository
import com.perezgomez.recetario.features.recetas.domain.tts.EstadoLectura
import com.perezgomez.recetario.features.recetas.domain.tts.EtapaLectura
import com.perezgomez.recetario.features.recetas.domain.tts.RecetaTtsService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeRecetaRepository : RecetaRepository {
    val recetas = mutableListOf<Receta>()
    var deberiaFallar: Boolean = false
    var simularUnauthorized: Boolean = false
    var simularForbidden: Boolean = false
    var retardoSocialMs: Long = 0L
    var mensajeError: String = "Error simulado en repositorio"

    private val _eventosSociales = MutableSharedFlow<EventoSocialReceta>(extraBufferCapacity = 32)
    override val eventosSociales: Flow<EventoSocialReceta> = _eventosSociales.asSharedFlow()

    private val _cacheLocal = MutableStateFlow<List<Receta>>(emptyList())

    /** Siembra recetas directamente en la caché local simulada (sin llamada remota). */
    fun sembrarCache(vararg items: Receta) {
        _cacheLocal.value = items.toList()
    }

    fun limpiarCache() {
        _cacheLocal.value = emptyList()
    }

    override fun observarCatalogo(): Flow<List<Receta>> = _cacheLocal.asStateFlow()

    override fun observarMisRecetas(): Flow<List<Receta>> =
        _cacheLocal.map { lista -> lista.filter { it.esPropia } }

    override fun observarFavoritos(): Flow<List<Receta>> =
        _cacheLocal.map { lista -> lista.filter { it.esFavorito } }

    override fun observarReceta(id: String): Flow<Receta?> =
        _cacheLocal.map { lista -> lista.find { it.id == id } }

    var llamadasListar: Int = 0
    var llamadasObtener: Int = 0
    var llamadasListarFavoritos: Int = 0
    var llamadasCrear: Int = 0
    var llamadasActualizar: Int = 0
    var llamadasEliminar: Int = 0
    var llamadasDarLike: Int = 0
    var llamadasQuitarLike: Int = 0
    var llamadasGuardarFavorito: Int = 0
    var llamadasQuitarFavorito: Int = 0

    var ultimoCambioImagen: CambioImagen? = null
    var ultimoSoloMias: Boolean? = null

    private fun hayFalloSimulado(): Boolean = deberiaFallar || simularUnauthorized || simularForbidden

    private fun errorSimulado(): Throwable = when {
        simularUnauthorized -> UnauthorizedException("Tu sesión expiró.")
        simularForbidden -> ForbiddenException("No tienes permisos para realizar esta acción.")
        else -> AppException(mensajeError)
    }

    private fun sincronizarEnCache(item: Receta) {
        _cacheLocal.update { actual ->
            val idx = actual.indexOfFirst { it.id == item.id }
            if (idx >= 0) actual.toMutableList().apply { this[idx] = item } else actual + item
        }
    }

    override suspend fun listar(soloMias: Boolean): Result<List<Receta>> {
        llamadasListar++
        ultimoSoloMias = soloMias
        if (hayFalloSimulado()) return Result.failure(errorSimulado())
        val resultado = if (soloMias) recetas.filter { it.esPropia } else recetas.toList()
        if (soloMias) {
            _cacheLocal.update { actual ->
                val ajenas = actual.filterNot { it.esPropia }
                (ajenas + resultado).distinctBy { it.id }
            }
        } else {
            _cacheLocal.value = resultado
        }
        return Result.success(resultado)
    }

    override suspend fun obtener(id: String): Result<Receta> {
        llamadasObtener++
        val receta = recetas.find { it.id == id }
        return if (hayFalloSimulado() || receta == null) {
            Result.failure(errorSimulado())
        } else {
            sincronizarEnCache(receta)
            Result.success(receta)
        }
    }

    override suspend fun crear(receta: Receta): Result<Receta> {
        llamadasCrear++
        return if (hayFalloSimulado()) {
            Result.failure(errorSimulado())
        } else {
            val creada = receta.copy(
                id = if (receta.id.isBlank()) "id-${recetas.size + 1}" else receta.id,
                esPropia = true,
            )
            recetas.add(creada)
            sincronizarEnCache(creada)
            Result.success(creada)
        }
    }

    override suspend fun actualizar(receta: Receta, imagen: CambioImagen): Result<Receta> {
        llamadasActualizar++
        ultimoCambioImagen = imagen
        return if (hayFalloSimulado()) {
            Result.failure(errorSimulado())
        } else {
            val actual = recetas.find { it.id == receta.id }
            val resultado = when (imagen) {
                CambioImagen.Mantener -> receta.copy(
                    esPropia = actual?.esPropia ?: receta.esPropia,
                    imagenUrl = actual?.imagenUrl,
                    imagenPublicId = actual?.imagenPublicId,
                    likesCount = actual?.likesCount ?: receta.likesCount,
                    leDiLike = actual?.leDiLike ?: receta.leDiLike,
                    esFavorito = actual?.esFavorito ?: receta.esFavorito,
                )
                CambioImagen.Quitar -> receta.copy(
                    imagenUrl = null,
                    imagenPublicId = null,
                    likesCount = actual?.likesCount ?: receta.likesCount,
                    leDiLike = actual?.leDiLike ?: receta.leDiLike,
                    esFavorito = actual?.esFavorito ?: receta.esFavorito,
                )
                is CambioImagen.Establecer -> receta.copy(
                    imagenUrl = imagen.url,
                    imagenPublicId = imagen.publicId,
                    likesCount = actual?.likesCount ?: receta.likesCount,
                    leDiLike = actual?.leDiLike ?: receta.leDiLike,
                    esFavorito = actual?.esFavorito ?: receta.esFavorito,
                )
            }
            val index = recetas.indexOfFirst { it.id == receta.id }
            if (index != -1) recetas[index] = resultado
            sincronizarEnCache(resultado)
            Result.success(resultado)
        }
    }

    override suspend fun eliminar(id: String): Result<Unit> {
        llamadasEliminar++
        return if (hayFalloSimulado()) {
            Result.failure(errorSimulado())
        } else {
            recetas.removeAll { it.id == id }
            _cacheLocal.update { lista -> lista.filterNot { it.id == id } }
            _eventosSociales.tryEmit(EventoSocialReceta.RecetaEliminada(id))
            Result.success(Unit)
        }
    }

    override suspend fun listarFavoritos(): Result<List<Receta>> {
        llamadasListarFavoritos++
        if (deberiaFallar || simularUnauthorized) return Result.failure(errorSimulado())
        val favs = recetas.filter { it.esFavorito }
        _cacheLocal.update { actual ->
            val noFavs = actual.map { it.copy(esFavorito = false) }
            val mapa = noFavs.associateBy { it.id }.toMutableMap()
            favs.forEach { mapa[it.id] = it.copy(esFavorito = true) }
            mapa.values.toList()
        }
        return Result.success(favs)
    }

    override suspend fun darLike(recetaId: String): Result<ResultadoLike> {
        llamadasDarLike++
        if (retardoSocialMs > 0) delay(retardoSocialMs)
        val idx = recetas.indexOfFirst { it.id == recetaId }
        if (deberiaFallar || simularUnauthorized || idx == -1) return Result.failure(errorSimulado())
        val actual = recetas[idx]
        val actualizada = if (actual.leDiLike) actual else actual.copy(likesCount = actual.likesCount + 1, leDiLike = true)
        recetas[idx] = actualizada
        sincronizarEnCache(actualizada)
        val res = ResultadoLike(recetaId, actualizada.likesCount, actualizada.leDiLike)
        _eventosSociales.tryEmit(EventoSocialReceta.LikeActualizado(recetaId, res.likesCount, res.leDiLike))
        return Result.success(res)
    }

    override suspend fun quitarLike(recetaId: String): Result<ResultadoLike> {
        llamadasQuitarLike++
        if (retardoSocialMs > 0) delay(retardoSocialMs)
        val idx = recetas.indexOfFirst { it.id == recetaId }
        if (deberiaFallar || simularUnauthorized || idx == -1) return Result.failure(errorSimulado())
        val actual = recetas[idx]
        val actualizada = if (!actual.leDiLike) actual else actual.copy(likesCount = (actual.likesCount - 1).coerceAtLeast(0), leDiLike = false)
        recetas[idx] = actualizada
        sincronizarEnCache(actualizada)
        val res = ResultadoLike(recetaId, actualizada.likesCount, actualizada.leDiLike)
        _eventosSociales.tryEmit(EventoSocialReceta.LikeActualizado(recetaId, res.likesCount, res.leDiLike))
        return Result.success(res)
    }

    override suspend fun guardarFavorito(recetaId: String): Result<Boolean> {
        llamadasGuardarFavorito++
        if (retardoSocialMs > 0) delay(retardoSocialMs)
        val idx = recetas.indexOfFirst { it.id == recetaId }
        if (deberiaFallar || simularUnauthorized || idx == -1) return Result.failure(errorSimulado())
        val actualizada = recetas[idx].copy(esFavorito = true)
        recetas[idx] = actualizada
        sincronizarEnCache(actualizada)
        _eventosSociales.tryEmit(EventoSocialReceta.FavoritoActualizado(recetaId, true))
        return Result.success(true)
    }

    override suspend fun quitarFavorito(recetaId: String): Result<Boolean> {
        llamadasQuitarFavorito++
        if (retardoSocialMs > 0) delay(retardoSocialMs)
        val idx = recetas.indexOfFirst { it.id == recetaId }
        if (deberiaFallar || simularUnauthorized || idx == -1) return Result.failure(errorSimulado())
        val actualizada = recetas[idx].copy(esFavorito = false)
        recetas[idx] = actualizada
        sincronizarEnCache(actualizada)
        _eventosSociales.tryEmit(EventoSocialReceta.FavoritoActualizado(recetaId, false))
        return Result.success(false)
    }
}

class FakeVisitorStorage : VisitorStorage {
    var activeId: String? = null
    var activeToken: String? = null
    var pendingUserId: String? = null
    var pendingCorreo: String? = null
    var pendingToken: String? = null

    override fun guardarIdentidadVisitante(visitorId: String, visitorToken: String) {
        activeId = visitorId
        activeToken = visitorToken
    }
    override fun visitorTokenSync(): String? = activeToken
    override fun visitorIdSync(): String? = activeId
    override fun tokenParaLogin(correo: String): String? =
        activeToken ?: if (pendingCorreo == correo.trim().lowercase()) pendingToken else null
    override fun tokenParaRegistro(): String? = activeToken
    override fun registrarMigracionPendiente(userId: String, correo: String, token: String) {
        pendingUserId = userId
        pendingCorreo = correo.trim().lowercase()
        pendingToken = token
        if (activeToken == token) {
            activeToken = null
            activeId = null
        }
    }
    override fun completarORetirarTokenUsado(tokenUsado: String, userId: String?, limpiarPendienteDeCuenta: Boolean) {
        if (activeToken == tokenUsado) {
            activeToken = null
            activeId = null
        }
        if (limpiarPendienteDeCuenta && pendingToken == tokenUsado && (userId == null || pendingUserId == userId)) {
            pendingToken = null
            pendingUserId = null
            pendingCorreo = null
        }
    }
    override fun rotarIdentidadVisitante() {
        activeToken = null
        activeId = null
    }
    override fun hayMigracionPendiente(): Boolean = !pendingToken.isNullOrBlank()
}

class FakeImagenRepository : ImagenRepository {
    var deberiaFallar = false
    val subidas = mutableListOf<Pair<String, String>>()

    override suspend fun subir(recetaId: String, rutaArchivo: String): Result<ImagenSubida> {
        subidas.add(recetaId to rutaArchivo)
        return if (deberiaFallar) Result.failure(Exception("No se pudo subir la foto"))
        else Result.success(ImagenSubida("https://res.cloudinary.com/demo/image/upload/v1/recetario/recetas/$recetaId.jpg", "recetario/recetas/$recetaId"))
    }
}

class FakeProcesadorImagen : ProcesadorImagen {
    var deberiaFallar = false
    val descartadas = mutableListOf<String>()
    private var contador = 0

    override suspend fun preparar(origen: String): Result<ImagenLista> =
        if (deberiaFallar) Result.failure(Exception("No se pudo preparar la foto"))
        else Result.success(ImagenLista("/cache/fotos/foto-${++contador}.jpg", 200_000))

    override fun descartar(ruta: String) {
        descartadas.add(ruta)
    }
}

class FakeAuthRepository(
    private var usuario: Usuario? = Usuario("user-1", "Chef Ivan", "ivan@test.com"),
) : AuthRepository {
    var ultimoRolRegistrado: RolUsuario? = null
    var llamadasRegistrar: Int = 0

    override fun haySesion(): Boolean = usuario != null
    override fun usuarioActual(): Usuario? = usuario
    override suspend fun iniciarSesion(correo: String, password: String): Result<Usuario> =
        Result.success(usuario ?: Usuario("user-1", "Chef Ivan", correo))
    override suspend fun registrar(
        nombre: String,
        correo: String,
        password: String,
        rol: RolUsuario,
    ): Result<Usuario> {
        llamadasRegistrar++
        ultimoRolRegistrado = rol
        val nuevo = Usuario("user-1", nombre, correo, rol)
        usuario = nuevo
        return Result.success(nuevo)
    }
    override suspend fun sincronizarPerfil(): Result<Usuario> =
        usuario?.let { Result.success(it) } ?: Result.failure(IllegalStateException("Sin sesión"))
    override fun cerrarSesion() { usuario = null }
}

class FakeSessionStorage(
    private var tokenActual: String? = "token-test-123",
    private var usuarioActual: Usuario? = Usuario("user-1", "Chef Ivan", "ivan@test.com"),
) : SessionStorage {
    override fun guardarSesion(token: String, usuario: Usuario) {
        tokenActual = token
        usuarioActual = usuario
    }
    override fun token(): String? = tokenActual
    override fun usuario(): Usuario? = usuarioActual
    override fun limpiar() {
        tokenActual = null
        usuarioActual = null
    }
}

class FakeTtsEngine : TtsEngine {
    private var eventListener: TtsEventListener? = null
    val textosHablados = mutableListOf<String>()
    val utteranceIds = mutableListOf<String>()
    var llamadasDetener = 0
    var llamadasLiberar = 0
    var estaHablando = false

    override fun setListener(listener: TtsEventListener?) {
        this.eventListener = listener
    }

    override fun hablar(texto: String, utteranceId: String) {
        textosHablados.add(texto)
        utteranceIds.add(utteranceId)
        estaHablando = true
        eventListener?.onInicio()
    }

    override fun detener() {
        llamadasDetener++
        estaHablando = false
        eventListener?.onFin()
    }

    override fun liberar() {
        llamadasLiberar++
        estaHablando = false
        eventListener = null
    }

    fun simularFinLocucion() {
        estaHablando = false
        eventListener?.onFin()
    }

    fun simularError(mensaje: String = "Error simulado en TTS") {
        estaHablando = false
        eventListener?.onError(mensaje)
    }
}

class FakeRecetaTtsService : RecetaTtsService {
    private val _estado = MutableStateFlow(EstadoLectura())
    override val estado: StateFlow<EstadoLectura> = _estado.asStateFlow()

    var recetaReproducida: Receta? = null
    var llamadasContinuar = 0
    var llamadasRepetir = 0
    var llamadasDetener = 0
    var llamadasLiberar = 0

    override fun reproducir(receta: Receta) {
        recetaReproducida = receta
        _estado.value = EstadoLectura(
            etapa = EtapaLectura.INTRODUCCION,
            pasoActual = 0,
            totalPasos = receta.pasos.size,
            estaReproduciendo = true,
            textoActual = "Intro: ${receta.titulo}",
        )
    }

    override fun continuar() {
        llamadasContinuar++
        val actual = _estado.value
        if (actual.etapa == EtapaLectura.INTRODUCCION) {
            if (actual.totalPasos > 0) {
                _estado.value = actual.copy(etapa = EtapaLectura.PASO, pasoActual = 1)
            } else {
                _estado.value = actual.copy(etapa = EtapaLectura.FINALIZADO)
            }
        } else if (actual.etapa == EtapaLectura.PASO) {
            if (actual.pasoActual < actual.totalPasos) {
                _estado.value = actual.copy(pasoActual = actual.pasoActual + 1)
            } else {
                _estado.value = actual.copy(etapa = EtapaLectura.FINALIZADO)
            }
        }
    }

    override fun repetir() {
        llamadasRepetir++
    }

    override fun detener() {
        llamadasDetener++
        _estado.update { it.copy(estaReproduciendo = false) }
    }

    override fun liberar() {
        llamadasLiberar++
        recetaReproducida = null
        _estado.value = EstadoLectura()
    }

    fun emitirEstado(nuevoEstado: EstadoLectura) {
        _estado.value = nuevoEstado
    }
}

class FakeObservadorConectividad(
    conectadoInicial: Boolean = true,
) : ObservadorConectividad {
    private val _estaConectado = MutableStateFlow(conectadoInicial)
    override val estaConectado: StateFlow<Boolean> = _estaConectado.asStateFlow()

    private val _reconexion = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    override val reconexion: Flow<Unit> = _reconexion.asSharedFlow()

    fun establecerConectividad(conectado: Boolean) {
        val previo = _estaConectado.value
        _estaConectado.value = conectado
        if (!previo && conectado) {
            _reconexion.tryEmit(Unit)
        }
    }
}

class FakeFollowRepository : FollowRepository {
    private val _seguidos = MutableStateFlow<Set<String>>(emptySet())
    var deberiaFallar: Boolean = false
    var simularUnauthorized: Boolean = false
    var retardoMs: Long = 0L
    var mensajeError: String = "Error simulado al actualizar seguimiento"
    var llamadasSeguir: Int = 0
    var llamadasDejarDeSeguir: Int = 0
    var llamadasRefrescar: Int = 0
    var llamadasSincronizar: Int = 0

    override fun observarEstadoSeguimiento(cocineroId: String): Flow<EstadoSeguimiento> =
        _seguidos.map { conjunto ->
            EstadoSeguimiento(
                cocineroId = cocineroId,
                siguiendo = cocineroId in conjunto,
                esSimulado = false,
            )
        }

    override fun observarSeguidos(): Flow<List<CocineroSeguido>> =
        _seguidos.map { conjunto ->
            conjunto.map { CocineroSeguido(autorId = it) }
        }

    override suspend fun refrescarEstadoSeguimiento(cocineroId: String): Result<EstadoSeguimiento> {
        llamadasRefrescar++
        if (simularUnauthorized) return Result.failure(UnauthorizedException("Tu sesión expiró."))
        if (deberiaFallar) return Result.failure(AppException(mensajeError))
        return Result.success(
            EstadoSeguimiento(
                cocineroId = cocineroId,
                siguiendo = cocineroId in _seguidos.value,
                esSimulado = false,
            ),
        )
    }

    override suspend fun sincronizarSeguidos(): Result<List<CocineroSeguido>> {
        llamadasSincronizar++
        if (simularUnauthorized) return Result.failure(UnauthorizedException("Tu sesión expiró."))
        if (deberiaFallar) return Result.failure(AppException(mensajeError))
        return Result.success(_seguidos.value.map { CocineroSeguido(autorId = it) })
    }

    override suspend fun seguir(cocineroId: String): Result<EstadoSeguimiento> {
        llamadasSeguir++
        if (retardoMs > 0) delay(retardoMs)
        if (simularUnauthorized) return Result.failure(UnauthorizedException("Tu sesión expiró."))
        if (deberiaFallar) return Result.failure(AppException(mensajeError))
        _seguidos.update { it + cocineroId }
        return Result.success(EstadoSeguimiento(cocineroId = cocineroId, siguiendo = true, esSimulado = false))
    }

    override suspend fun dejarDeSeguir(cocineroId: String): Result<EstadoSeguimiento> {
        llamadasDejarDeSeguir++
        if (retardoMs > 0) delay(retardoMs)
        if (simularUnauthorized) return Result.failure(UnauthorizedException("Tu sesión expiró."))
        if (deberiaFallar) return Result.failure(AppException(mensajeError))
        _seguidos.update { it - cocineroId }
        return Result.success(EstadoSeguimiento(cocineroId = cocineroId, siguiendo = false, esSimulado = false))
    }
}

/** Implementación en memoria de [SeguimientoDao] para pruebas unitarias JVM. */
class FakeSeguimientoDao : SeguimientoDao {
    private val items = MutableStateFlow<Map<Pair<String, String>, SeguimientoEntity>>(emptyMap())

    override fun observarSeguimiento(actorKey: String, autorId: String): Flow<SeguimientoEntity?> =
        items.map { it[actorKey to autorId] }

    override fun observarSeguidos(actorKey: String): Flow<List<SeguimientoEntity>> =
        items.map { mapa ->
            mapa.values
                .filter { it.actorKey == actorKey }
                .sortedWith(compareByDescending<SeguimientoEntity> { it.siguiendoDesde }.thenBy { it.autorId })
        }

    override suspend fun obtenerSeguimiento(actorKey: String, autorId: String): SeguimientoEntity? =
        items.value[actorKey to autorId]

    override suspend fun upsert(item: SeguimientoEntity) {
        items.update { it + ((item.actorKey to item.autorId) to item) }
    }

    override suspend fun upsertTodos(items: List<SeguimientoEntity>) {
        this.items.update { actual ->
            val copia = actual.toMutableMap()
            items.forEach { copia[it.actorKey to it.autorId] = it }
            copia
        }
    }

    override suspend fun eliminar(actorKey: String, autorId: String) {
        items.update { it - (actorKey to autorId) }
    }

    override suspend fun eliminarDeActor(actorKey: String) {
        items.update { mapa -> mapa.filterKeys { (actor, _) -> actor != actorKey } }
    }
}

/** Implementación en memoria de [RecetaDao] para pruebas unitarias JVM de [RecetaRepositoryImpl]. */
class FakeRecetaDao : RecetaDao {

    private data class Snapshot(
        val recetas: Map<String, RecetaEntity> = emptyMap(),
        val estados: Map<Pair<String, String>, RecetaEstadoUsuarioEntity> = emptyMap(),
    )

    private val state = MutableStateFlow(Snapshot())

    private fun Snapshot.construirRow(entity: RecetaEntity, actorKey: String): RecetaConEstadoRow {
        val estado = estados[actorKey to entity.id]
        return RecetaConEstadoRow(
            receta = entity,
            esPropia = estado?.esPropia,
            esFavorito = estado?.esFavorito,
            leDiLike = estado?.leDiLike,
            favorita = estado?.favorita,
            siguiendoAutor = estado?.siguiendoAutor,
        )
    }

    private fun List<RecetaConEstadoRow>.ordenarEditorial(): List<RecetaConEstadoRow> =
        sortedWith(
            compareByDescending<RecetaConEstadoRow> { it.receta.actualizadaEn }
                .thenByDescending { it.receta.creadaEn }
                .thenBy { it.receta.titulo },
        )

    override fun observarCatalogo(actorKey: String): Flow<List<RecetaConEstadoRow>> =
        state.map { snap ->
            snap.recetas.values
                .filter { it.enCatalogoPublico }
                .map { snap.construirRow(it, actorKey) }
                .ordenarEditorial()
        }

    override fun observarMisRecetas(actorKey: String): Flow<List<RecetaConEstadoRow>> =
        state.map { snap ->
            snap.estados.values
                .filter { it.actorKey == actorKey && it.esPropia && it.enMisRecetas }
                .mapNotNull { estado -> snap.recetas[estado.recetaId]?.let { snap.construirRow(it, actorKey) } }
                .ordenarEditorial()
        }

    override fun observarFavoritos(actorKey: String): Flow<List<RecetaConEstadoRow>> =
        state.map { snap ->
            snap.estados.values
                .filter { it.actorKey == actorKey && it.esFavorito && it.enFavoritos }
                .mapNotNull { estado -> snap.recetas[estado.recetaId]?.let { snap.construirRow(it, actorKey) } }
                .ordenarEditorial()
        }

    override fun observarPorId(id: String, actorKey: String): Flow<RecetaConEstadoRow?> =
        state.map { snap -> snap.recetas[id]?.let { snap.construirRow(it, actorKey) } }

    override suspend fun obtenerPorId(id: String, actorKey: String): RecetaConEstadoRow? {
        val snap = state.value
        return snap.recetas[id]?.let { snap.construirRow(it, actorKey) }
    }

    override suspend fun estaEnCatalogoPublico(id: String): Boolean? =
        state.value.recetas[id]?.enCatalogoPublico

    override suspend fun obtenerEstadoUsuario(actorKey: String, recetaId: String): RecetaEstadoUsuarioEntity? =
        state.value.estados[actorKey to recetaId]

    override suspend fun upsertRecetas(recetas: List<RecetaEntity>) {
        state.update { snap ->
            val nuevas = snap.recetas.toMutableMap()
            recetas.forEach { nuevas[it.id] = it }
            snap.copy(recetas = nuevas)
        }
    }

    override suspend fun upsertReceta(receta: RecetaEntity) = upsertRecetas(listOf(receta))

    override suspend fun upsertEstados(estados: List<RecetaEstadoUsuarioEntity>) {
        state.update { snap ->
            val nuevos = snap.estados.toMutableMap()
            estados.forEach { nuevos[it.actorKey to it.recetaId] = it }
            snap.copy(estados = nuevos)
        }
    }

    override suspend fun upsertEstado(estado: RecetaEstadoUsuarioEntity) = upsertEstados(listOf(estado))

    override suspend fun desmarcarCatalogoPublico() {
        state.update { snap ->
            snap.copy(recetas = snap.recetas.mapValues { (_, r) -> r.copy(enCatalogoPublico = false) })
        }
    }

    override suspend fun desmarcarMisRecetas(actorKey: String) {
        state.update { snap ->
            snap.copy(
                estados = snap.estados.mapValues { (k, e) ->
                    if (k.first == actorKey) e.copy(esPropia = false, enMisRecetas = false) else e
                },
            )
        }
    }

    override suspend fun desmarcarFavoritos(actorKey: String) {
        state.update { snap ->
            snap.copy(
                estados = snap.estados.mapValues { (k, e) ->
                    if (k.first == actorKey) e.copy(esFavorito = false, enFavoritos = false) else e
                },
            )
        }
    }

    override suspend fun actualizarLikesCount(recetaId: String, likesCount: Int) {
        state.update { snap ->
            val actual = snap.recetas[recetaId] ?: return@update snap
            snap.copy(recetas = snap.recetas + (recetaId to actual.copy(likesCount = likesCount)))
        }
    }

    override suspend fun actualizarSiguiendoPorAutor(actorKey: String, autorId: String, siguiendo: Boolean) {
        state.update { snap ->
            val idsAutor = snap.recetas.values.filter { it.autorId == autorId }.map { it.id }.toSet()
            snap.copy(
                estados = snap.estados.mapValues { (k, e) ->
                    if (k.first == actorKey && k.second in idsAutor) e.copy(siguiendoAutor = siguiendo) else e
                },
            )
        }
    }

    override suspend fun desmarcarSiguiendoDeActor(actorKey: String) {
        state.update { snap ->
            snap.copy(
                estados = snap.estados.mapValues { (k, e) ->
                    if (k.first == actorKey) e.copy(siguiendoAutor = false) else e
                },
            )
        }
    }

    override suspend fun eliminarReceta(id: String) {
        state.update { snap ->
            snap.copy(
                recetas = snap.recetas - id,
                estados = snap.estados.filterKeys { (_, rId) -> rId != id },
            )
        }
    }

    override suspend fun limpiarEstadoDeActor(actorKey: String) {
        state.update { snap ->
            snap.copy(estados = snap.estados.filterKeys { (actor, _) -> actor != actorKey })
        }
    }

    override suspend fun eliminarRecetasHuerfanas() {
        state.update { snap ->
            val referenciadas = snap.estados.values
                .filter { it.enMisRecetas || it.enFavoritos }
                .map { it.recetaId }
                .toSet()
            val retenidas = snap.recetas.filterValues { it.enCatalogoPublico || it.id in referenciadas }
            val estadosValidos = snap.estados.filterKeys { (_, rId) -> rId in retenidas }
            snap.copy(recetas = retenidas, estados = estadosValidos)
        }
    }
}

class FakeAlmacenTemporalFotos : AlmacenTemporalFotos {
    var deberiaFallarCrear = false
    var eliminadosPorLimpieza = 0
    val archivosCreados = mutableListOf<CapturaFotoTemporal>()
    val archivosEliminados = mutableListOf<String>()
    private var secuencia = 0

    override fun crearDestinoCapturaCamara(): Result<CapturaFotoTemporal> {
        if (deberiaFallarCrear) {
            return Result.failure(AppException("No se pudo preparar el archivo local para la cámara."))
        }
        val num = ++secuencia
        val destino = CapturaFotoTemporal(
            uri = "content://com.perezgomez.recetario.fileprovider/fotos/camara-$num.jpg",
            rutaArchivo = "/cache/fotos/camara-$num.jpg",
        )
        archivosCreados.add(destino)
        return Result.success(destino)
    }

    override fun eliminarArchivo(rutaArchivo: String) {
        if (rutaArchivo.isNotBlank()) archivosEliminados.add(rutaArchivo)
    }

    override fun limpiarTemporalesObsoletos(antiguedadMaximaMs: Long): Int = eliminadosPorLimpieza
}

class FakeReconocedorVozEngine(
    disponibleInicial: Boolean = true,
) : ReconocedorVozEngine {
    private val _estado = MutableStateFlow(EstadoVoz(disponible = disponibleInicial))
    override val estado: StateFlow<EstadoVoz> = _estado.asStateFlow()

    private var listener: ((ComandoVoz) -> Unit)? = null
    var liberado: Boolean = false
        private set

    override fun esDisponible(): Boolean = _estado.value.disponible

    override fun setOnComandoListener(listener: ((ComandoVoz) -> Unit)?) {
        this.listener = listener
    }

    override fun iniciarEscucha() {
        _estado.update { it.copy(escuchando = true, error = null) }
    }

    override fun detenerEscucha() {
        _estado.update { it.copy(escuchando = false) }
    }

    override fun registrarPermisoDenegado(permanente: Boolean) {
        _estado.update {
            it.copy(
                escuchando = false,
                permisoDenegado = true,
                requiereAjustes = permanente,
                error = if (permanente) "Permiso denegado permanentemente" else "Permiso rechazado",
            )
        }
    }

    override fun limpiarError() {
        _estado.update { it.copy(error = null) }
    }

    override fun liberar() {
        liberado = true
        _estado.update { it.copy(escuchando = false) }
    }

    fun simularComando(comando: ComandoVoz) {
        _estado.update { it.copy(escuchando = false, ultimoComando = comando) }
        listener?.invoke(comando)
    }
}

class FakeVibradorEngine(
    var disponible: Boolean = true,
) : VibradorEngine {
    var vibracionesEmitidas: Int = 0
        private set
    var cancelado: Boolean = false
        private set

    override fun tieneVibrador(): Boolean = disponible

    override fun vibrarAlertaTemporizador() {
        if (disponible) vibracionesEmitidas++
    }

    override fun cancelar() {
        cancelado = true
    }
}

class FakeNotificadorSistema : com.perezgomez.recetario.core.notificaciones.domain.NotificadorSistema {
    var llamadasCancelarTodas = 0
    override fun avisarLikes(nuevos: List<com.perezgomez.recetario.core.notificaciones.domain.LikeNuevo>) = Unit
    override fun avisarRecomendacion(receta: Receta) = Unit
    override fun avisarNuevaReceta(recetaId: String?, titulo: String, cuerpo: String) = Unit
    override fun avisarPushLike(recetaId: String?, titulo: String, cuerpo: String) = Unit
    override fun cancelarTodas() {
        llamadasCancelarTodas++
    }
}

class FakeFcmTokenProvider(
    var tokenActual: String = "fcm-token-dispositivo-1234567890",
    var deberiaFallar: Boolean = false,
    var deberiaFallarEliminar: Boolean = false,
    var tokenTrasEliminar: String? = null,
) : FcmTokenProvider {
    var llamadasObtener = 0
    var llamadasEliminar = 0

    override suspend fun obtenerTokenActual(): Result<String> {
        llamadasObtener++
        return if (deberiaFallar) {
            Result.failure(AppException("No se pudo obtener el token FCM."))
        } else {
            Result.success(tokenActual)
        }
    }

    override suspend fun eliminarTokenLocal(): Result<Unit> {
        llamadasEliminar++
        return if (deberiaFallarEliminar) {
            Result.failure(AppException("No se pudo invalidar el token FCM sin conexión."))
        } else {
            tokenTrasEliminar?.let { tokenActual = it }
            Result.success(Unit)
        }
    }
}

class FakeFcmTokenStorage : FcmTokenStorage {
    var registrado: String? = null
    var usuario: String? = null
    var ultimoConocido: String? = null
    var pendienteInvalidacion: Boolean = false

    override fun tokenRegistrado(): String? = registrado
    override fun usuarioAsociado(): String? = usuario
    override fun ultimoTokenConocido(): String? = ultimoConocido
    override fun invalidacionPendiente(): Boolean = pendienteInvalidacion
    override fun guardarUltimoTokenConocido(token: String) { ultimoConocido = token }
    override fun limpiarUltimoTokenConocido() { ultimoConocido = null }
    override fun marcarRegistrado(userId: String, token: String) {
        usuario = userId
        registrado = token
        ultimoConocido = token
        pendienteInvalidacion = false
    }
    override fun marcarInvalidacionPendiente(pendiente: Boolean) {
        pendienteInvalidacion = pendiente
    }
    override fun limpiarRegistro() {
        usuario = null
        registrado = null
    }
}

class FakeDispositivoFcmRepository : DispositivoFcmRepository {
    private val _estado = MutableStateFlow(EstadoRegistroFcm.INACTIVO)
    override val estadoSincronizacion: StateFlow<EstadoRegistroFcm> = _estado.asStateFlow()

    var llamadasRegistrar = 0
    var llamadasActualizarToken = 0
    var llamadasDesasociar = 0
    var llamadasProcesarPendiente = 0
    var llamadasInvalidarPorExpiracion = 0
    var llamadasMarcarPendiente = 0
    var llamadasLimpiarLocal = 0
    var ultimoTokenActualizado: String? = null
    var deberiaFallar = false
    var onDesasociar: (() -> Unit)? = null

    override suspend fun registrarDispositivoActual(forzar: Boolean): Result<Unit> {
        llamadasRegistrar++
        return if (deberiaFallar) {
            _estado.value = EstadoRegistroFcm.ERROR
            Result.failure(AppException("Error simulado al registrar dispositivo"))
        } else {
            _estado.value = EstadoRegistroFcm.REGISTRADO
            Result.success(Unit)
        }
    }

    override suspend fun actualizarTokenRenovado(nuevoToken: String): Result<Unit> {
        llamadasActualizarToken++
        ultimoTokenActualizado = nuevoToken
        return if (deberiaFallar) {
            _estado.value = EstadoRegistroFcm.ERROR
            Result.failure(AppException("Error simulado al actualizar token"))
        } else {
            _estado.value = EstadoRegistroFcm.REGISTRADO
            Result.success(Unit)
        }
    }

    override suspend fun desasociarDispositivoActual(): Result<Unit> {
        llamadasDesasociar++
        onDesasociar?.invoke()
        _estado.value = EstadoRegistroFcm.INACTIVO
        return if (deberiaFallar) {
            Result.failure(AppException("Error simulado al desasociar dispositivo"))
        } else {
            Result.success(Unit)
        }
    }

    override suspend fun procesarInvalidacionPendiente(): Result<Unit> {
        llamadasProcesarPendiente++
        return if (deberiaFallar) {
            Result.failure(AppException("Error simulado al procesar invalidación pendiente"))
        } else {
            Result.success(Unit)
        }
    }

    override suspend fun invalidarPorSesionExpirada(): Result<Unit> {
        llamadasInvalidarPorExpiracion++
        _estado.value = EstadoRegistroFcm.INACTIVO
        return Result.success(Unit)
    }

    override fun marcarInvalidacionPendiente() {
        llamadasMarcarPendiente++
        _estado.value = EstadoRegistroFcm.INACTIVO
    }

    override fun limpiarEstadoLocal() {
        llamadasLimpiarLocal++
        _estado.value = EstadoRegistroFcm.INACTIVO
    }
}
