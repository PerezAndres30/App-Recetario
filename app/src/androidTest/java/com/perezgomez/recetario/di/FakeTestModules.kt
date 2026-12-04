package com.perezgomez.recetario.di

import com.perezgomez.recetario.core.di.ConnectivityModule
import com.perezgomez.recetario.core.domain.error.AppException
import com.perezgomez.recetario.core.network.ObservadorConectividad
import com.perezgomez.recetario.core.network.TokenProvider
import com.perezgomez.recetario.core.network.VisitorTokenProvider
import com.perezgomez.recetario.core.notificaciones.di.FcmModule
import com.perezgomez.recetario.core.notificaciones.domain.fcm.DispositivoFcmRepository
import com.perezgomez.recetario.core.notificaciones.domain.fcm.EstadoRegistroFcm
import com.perezgomez.recetario.core.notificaciones.domain.fcm.FcmTokenProvider
import com.perezgomez.recetario.core.notificaciones.domain.fcm.FcmTokenStorage
import com.perezgomez.recetario.features.auth.di.AuthRepositoryModule
import com.perezgomez.recetario.features.auth.domain.entities.RolUsuario
import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import com.perezgomez.recetario.features.auth.domain.repositories.SessionStorage
import com.perezgomez.recetario.features.auth.domain.repositories.VisitorStorage
import com.perezgomez.recetario.features.contacto.data.repositories.RemoteContactoRepository
import com.perezgomez.recetario.features.contacto.di.ContactoModule
import com.perezgomez.recetario.features.contacto.domain.entities.CanalesContacto
import com.perezgomez.recetario.features.contacto.domain.entities.SolicitudContacto
import com.perezgomez.recetario.features.contacto.domain.repositories.ContactoRepository
import com.perezgomez.recetario.features.follow.di.FollowModule
import com.perezgomez.recetario.features.follow.domain.entities.CocineroSeguido
import com.perezgomez.recetario.features.follow.domain.entities.EstadoSeguimiento
import com.perezgomez.recetario.features.follow.domain.repositories.FollowRepository
import com.perezgomez.recetario.features.recetas.di.RecetasRepositoryModule
import com.perezgomez.recetario.features.recetas.domain.entities.CambioImagen
import com.perezgomez.recetario.features.recetas.domain.entities.EventoSocialReceta
import com.perezgomez.recetario.features.recetas.domain.entities.ImagenSubida
import com.perezgomez.recetario.features.recetas.domain.entities.Ingrediente
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.features.recetas.domain.entities.ResultadoLike
import com.perezgomez.recetario.features.recetas.domain.imagen.ImagenLista
import com.perezgomez.recetario.features.recetas.domain.imagen.ProcesadorImagen
import com.perezgomez.recetario.features.recetas.domain.repositories.ImagenRepository
import com.perezgomez.recetario.features.recetas.domain.repositories.RecetaRepository
import com.perezgomez.recetario.features.recetas.domain.tts.RecetaTtsService
import com.perezgomez.recetario.features.recetas.domain.tts.RecetaTtsServiceImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Repositorios simulados exclusivamente para pruebas instrumentadas en src/androidTest.
 * Evita cualquier petición externa a AWS mientras conserva real el motor AndroidTtsEngine
 * y el servicio RecetaTtsServiceImpl.
 */
@Singleton
class InMemorySessionStorage @Inject constructor() : SessionStorage {
    var tokenActual: String? = null
    var usuarioActual: Usuario? = null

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

@Singleton
class InMemoryVisitorStorage @Inject constructor() : VisitorStorage {
    var activeToken: String? = "visitor-test.firma"
    override fun guardarIdentidadVisitante(visitorId: String, visitorToken: String) {
        activeToken = visitorToken
    }
    override fun visitorTokenSync(): String? = activeToken
    override fun visitorIdSync(): String? = "visitor-test"
    override fun tokenParaLogin(correo: String): String? = activeToken
    override fun tokenParaRegistro(): String? = activeToken
    override fun registrarMigracionPendiente(userId: String, correo: String, token: String) = Unit
    override fun completarORetirarTokenUsado(tokenUsado: String, userId: String?, limpiarPendienteDeCuenta: Boolean) = Unit
    override fun rotarIdentidadVisitante() { activeToken = "visitor-rotated.firma" }
    override fun hayMigracionPendiente(): Boolean = false
}

@Singleton
class FakeAndroidAuthRepository @Inject constructor(
    private val session: InMemorySessionStorage,
) : AuthRepository {

    var ultimoRolRegistrado: RolUsuario? = null

    fun establecerSesion(usuario: Usuario?) {
        if (usuario == null) {
            session.limpiar()
        } else {
            session.guardarSesion("token-test-instrumentado", usuario)
        }
    }

    override suspend fun registrar(
        nombre: String,
        correo: String,
        password: String,
        rol: RolUsuario,
    ): Result<Usuario> {
        ultimoRolRegistrado = rol
        val nuevo = Usuario(id = "user-reg-1", nombre = nombre, correo = correo, rol = rol)
        session.guardarSesion("token-test-reg", nuevo)
        return Result.success(nuevo)
    }

    override suspend fun iniciarSesion(correo: String, password: String): Result<Usuario> {
        val usuario = Usuario(id = "user-login-1", nombre = "Chef Carlos", correo = correo)
        session.guardarSesion("token-test-login", usuario)
        return Result.success(usuario)
    }

    override suspend fun sincronizarPerfil(): Result<Usuario> {
        val actual = session.usuario()
            ?: return Result.failure(IllegalStateException("Sin sesión"))
        return Result.success(actual)
    }

    override fun haySesion(): Boolean = !session.token().isNullOrBlank()

    override fun usuarioActual(): Usuario? = session.usuario()

    override fun cerrarSesion() = session.limpiar()
}

@Singleton
class FakeAndroidObservadorConectividad @Inject constructor() : ObservadorConectividad {
    private val _estaConectado = MutableStateFlow(true)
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

@Singleton
class FakeAndroidRecetaRepository @Inject constructor() : RecetaRepository {

    val recetas = mutableListOf<Receta>()
    var simularOffline: Boolean = false
    private val _cache = MutableStateFlow<List<Receta>>(emptyList())
    private val _eventosSociales = MutableSharedFlow<EventoSocialReceta>(extraBufferCapacity = 32)
    override val eventosSociales: Flow<EventoSocialReceta> = _eventosSociales.asSharedFlow()
    private var contadorId = 100

    private fun publicarCache() {
        _cache.value = recetas.toList()
    }

    override fun observarCatalogo(): Flow<List<Receta>> = _cache.asStateFlow()

    override fun observarMisRecetas(): Flow<List<Receta>> =
        _cache.map { lista -> lista.filter { it.esPropia } }

    override fun observarFavoritos(): Flow<List<Receta>> =
        _cache.map { lista -> lista.filter { it.esFavorito } }

    override fun observarReceta(id: String): Flow<Receta?> =
        _cache.map { lista -> lista.find { it.id == id } }

    fun reiniciarDatosDePrueba() {
        recetas.clear()
        simularOffline = false
        contadorId = 100

        val comunitaria = Receta(
            id = "receta-comunitaria-1",
            titulo = "Mole Poblano Comunitario",
            descripcion = "Receta compartida por la comunidad sin autoría del usuario actual.",
            categoria = "comida",
            tiempoMinutos = 60,
            porciones = 6,
            ingredientes = listOf(
                Ingrediente("Pollo", "1", "kg"),
                Ingrediente("Pasta de mole", "250", "g"),
            ),
            pasos = listOf(
                "Cocer el pollo en agua con cebolla y sal.",
                "Disolver la pasta de mole en el caldo caliente.",
            ),
            favorita = false,
            creadaEn = "2026-11-20T10:00:00Z",
            esPropia = false,
            autorId = "chef-sofia",
            autorNombre = "Chef Sofía",
        )

        val propia = Receta(
            id = "receta-propia-1",
            titulo = "Chilaquiles Rojos Caseros",
            descripcion = "Platillo tradicional mexicano con totopos crujientes en salsa roja.",
            categoria = "desayuno",
            tiempoMinutos = 25,
            porciones = 2,
            ingredientes = listOf(
                Ingrediente("Totopos de maíz", "250", "g"),
                Ingrediente("Jitomates maduros", "4", "piezas"),
                Ingrediente("Queso fresco", "100", "g"),
            ),
            pasos = listOf(
                "Hervir los jitomates hasta que la piel se desprenda.",
                "Licuar la salsa y sofreír durante cinco minutos.",
                "Bañar los totopos y servir con queso fresco.",
            ),
            favorita = true,
            creadaEn = "2026-11-24T09:00:00Z",
            esPropia = true,
            autorId = "user-1",
            autorNombre = "Chef Carlos",
        )

        recetas.addAll(listOf(comunitaria, propia))
        publicarCache()
    }

    override suspend fun listar(soloMias: Boolean): Result<List<Receta>> {
        if (simularOffline) return Result.failure(IllegalStateException("Sin conexión con el servidor."))
        publicarCache()
        return Result.success(if (soloMias) recetas.filter { it.esPropia } else recetas.toList())
    }

    override suspend fun obtener(id: String): Result<Receta> {
        if (simularOffline) return Result.failure(IllegalStateException("Sin conexión con el servidor."))
        val encontrada = recetas.find { it.id == id }
        return if (encontrada != null) {
            publicarCache()
            Result.success(encontrada)
        } else {
            Result.failure(IllegalStateException("Receta no encontrada"))
        }
    }

    override suspend fun crear(receta: Receta): Result<Receta> {
        if (simularOffline) return Result.failure(IllegalStateException("Sin conexión con el servidor."))
        val nuevoId = "receta-creada-${++contadorId}"
        val creada = receta.copy(
            id = nuevoId,
            creadaEn = "2026-11-26T18:00:00Z",
            esPropia = true,
        )
        recetas.add(creada)
        publicarCache()
        return Result.success(creada)
    }

    override suspend fun actualizar(receta: Receta, imagen: CambioImagen): Result<Receta> {
        if (simularOffline) return Result.failure(IllegalStateException("Sin conexión con el servidor."))
        val indice = recetas.indexOfFirst { it.id == receta.id }
        val actual = if (indice >= 0) recetas[indice] else null
        val resultado = when (imagen) {
            CambioImagen.Mantener -> receta.copy(
                esPropia = actual?.esPropia ?: true,
                imagenUrl = actual?.imagenUrl,
                imagenPublicId = actual?.imagenPublicId,
            )
            CambioImagen.Quitar -> receta.copy(
                esPropia = actual?.esPropia ?: true,
                imagenUrl = null,
                imagenPublicId = null,
            )
            is CambioImagen.Establecer -> receta.copy(
                esPropia = actual?.esPropia ?: true,
                imagenUrl = imagen.url,
                imagenPublicId = imagen.publicId,
            )
        }
        if (indice >= 0) {
            recetas[indice] = resultado
            publicarCache()
        }
        return Result.success(resultado)
    }

    override suspend fun eliminar(id: String): Result<Unit> {
        if (simularOffline) return Result.failure(IllegalStateException("Sin conexión con el servidor."))
        recetas.removeAll { it.id == id }
        publicarCache()
        _eventosSociales.tryEmit(EventoSocialReceta.RecetaEliminada(id))
        return Result.success(Unit)
    }

    override suspend fun listarFavoritos(): Result<List<Receta>> {
        if (simularOffline) return Result.failure(IllegalStateException("Sin conexión con el servidor."))
        publicarCache()
        return Result.success(recetas.filter { it.esFavorito })
    }

    override suspend fun darLike(recetaId: String): Result<ResultadoLike> {
        if (simularOffline) return Result.failure(IllegalStateException("Sin conexión con el servidor."))
        val i = recetas.indexOfFirst { it.id == recetaId }
        if (i < 0) return Result.failure(IllegalStateException("Receta no encontrada"))
        val actual = recetas[i]
        val actualizada = if (actual.leDiLike) actual else actual.copy(likesCount = actual.likesCount + 1, leDiLike = true)
        recetas[i] = actualizada
        publicarCache()
        val res = ResultadoLike(recetaId, actualizada.likesCount, actualizada.leDiLike)
        _eventosSociales.tryEmit(EventoSocialReceta.LikeActualizado(recetaId, res.likesCount, res.leDiLike))
        return Result.success(res)
    }

    override suspend fun quitarLike(recetaId: String): Result<ResultadoLike> {
        if (simularOffline) return Result.failure(IllegalStateException("Sin conexión con el servidor."))
        val i = recetas.indexOfFirst { it.id == recetaId }
        if (i < 0) return Result.failure(IllegalStateException("Receta no encontrada"))
        val actual = recetas[i]
        val actualizada = if (!actual.leDiLike) actual else actual.copy(likesCount = (actual.likesCount - 1).coerceAtLeast(0), leDiLike = false)
        recetas[i] = actualizada
        publicarCache()
        val res = ResultadoLike(recetaId, actualizada.likesCount, actualizada.leDiLike)
        _eventosSociales.tryEmit(EventoSocialReceta.LikeActualizado(recetaId, res.likesCount, res.leDiLike))
        return Result.success(res)
    }

    override suspend fun guardarFavorito(recetaId: String): Result<Boolean> {
        if (simularOffline) return Result.failure(IllegalStateException("Sin conexión con el servidor."))
        val i = recetas.indexOfFirst { it.id == recetaId }
        if (i < 0) return Result.failure(IllegalStateException("Receta no encontrada"))
        recetas[i] = recetas[i].copy(esFavorito = true)
        publicarCache()
        _eventosSociales.tryEmit(EventoSocialReceta.FavoritoActualizado(recetaId, true))
        return Result.success(true)
    }

    override suspend fun quitarFavorito(recetaId: String): Result<Boolean> {
        if (simularOffline) return Result.failure(IllegalStateException("Sin conexión con el servidor."))
        val i = recetas.indexOfFirst { it.id == recetaId }
        if (i < 0) return Result.failure(IllegalStateException("Receta no encontrada"))
        recetas[i] = recetas[i].copy(esFavorito = false)
        publicarCache()
        _eventosSociales.tryEmit(EventoSocialReceta.FavoritoActualizado(recetaId, false))
        return Result.success(false)
    }
}

@Singleton
class FakeAndroidImagenRepository @Inject constructor() : ImagenRepository {
    override suspend fun subir(recetaId: String, rutaArchivo: String): Result<ImagenSubida> =
        Result.success(
            ImagenSubida(
                url = "https://res.cloudinary.com/demo/image/upload/v1/recetario/recetas/$recetaId.jpg",
                publicId = "recetario/recetas/$recetaId",
            ),
        )
}

@Singleton
class FakeAndroidProcesadorImagen @Inject constructor() : ProcesadorImagen {
    override suspend fun preparar(origen: String): Result<ImagenLista> =
        Result.success(ImagenLista(ruta = "/cache/fotos/simulada.jpg", bytes = 150_000L))

    override fun descartar(ruta: String) = Unit
}

@Singleton
class FakeAndroidFollowRepository @Inject constructor(
    private val session: InMemorySessionStorage,
) : FollowRepository {
    private val seguidosPorUsuario = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    var simularError: Boolean = false
    var mensajeError: String = "No se pudo actualizar el seguimiento en este momento."
    var llamadasRefrescar: Int = 0
    var llamadasSeguir: Int = 0
    var llamadasDejarDeSeguir: Int = 0

    fun reiniciar() {
        seguidosPorUsuario.value = emptyMap()
        simularError = false
        llamadasRefrescar = 0
        llamadasSeguir = 0
        llamadasDejarDeSeguir = 0
    }

    override fun observarEstadoSeguimiento(cocineroId: String): Flow<EstadoSeguimiento> {
        val userId = session.usuario()?.id?.takeIf { !session.token().isNullOrBlank() }
            ?: return flowOf(EstadoSeguimiento(cocineroId = cocineroId, siguiendo = false, esSimulado = false))
        return seguidosPorUsuario.map { mapa ->
            EstadoSeguimiento(
                cocineroId = cocineroId,
                siguiendo = mapa[userId]?.contains(cocineroId) == true,
                esSimulado = false,
            )
        }
    }

    override fun observarSeguidos(): Flow<List<CocineroSeguido>> {
        val userId = session.usuario()?.id?.takeIf { !session.token().isNullOrBlank() }
            ?: return flowOf(emptyList())
        return seguidosPorUsuario.map { mapa ->
            mapa[userId].orEmpty().map { CocineroSeguido(autorId = it) }
        }
    }

    override suspend fun refrescarEstadoSeguimiento(cocineroId: String): Result<EstadoSeguimiento> {
        llamadasRefrescar++
        if (simularError) return Result.failure(AppException(mensajeError))
        val userId = session.usuario()?.id?.takeIf { !session.token().isNullOrBlank() }
            ?: return Result.failure(AppException("Inicia sesión para seguir a otros cocineros."))
        return Result.success(
            EstadoSeguimiento(
                cocineroId = cocineroId,
                siguiendo = seguidosPorUsuario.value[userId]?.contains(cocineroId) == true,
                esSimulado = false,
            ),
        )
    }

    override suspend fun sincronizarSeguidos(): Result<List<CocineroSeguido>> {
        if (simularError) return Result.failure(AppException(mensajeError))
        val userId = session.usuario()?.id?.takeIf { !session.token().isNullOrBlank() }
            ?: return Result.failure(AppException("Inicia sesión para seguir a otros cocineros."))
        return Result.success(seguidosPorUsuario.value[userId].orEmpty().map { CocineroSeguido(autorId = it) })
    }

    override suspend fun seguir(cocineroId: String): Result<EstadoSeguimiento> {
        llamadasSeguir++
        return actualizar(cocineroId, true)
    }

    override suspend fun dejarDeSeguir(cocineroId: String): Result<EstadoSeguimiento> {
        llamadasDejarDeSeguir++
        return actualizar(cocineroId, false)
    }

    private fun actualizar(cocineroId: String, seguir: Boolean): Result<EstadoSeguimiento> {
        if (simularError) return Result.failure(AppException(mensajeError))
        val userId = session.usuario()?.id?.takeIf { !session.token().isNullOrBlank() }
            ?: return Result.failure(AppException("Inicia sesión para seguir a otros cocineros."))
        if (userId == cocineroId) return Result.failure(AppException("No puedes seguirte a ti mismo."))
        seguidosPorUsuario.update { mapa ->
            val actuales = mapa[userId].orEmpty()
            mapa + (userId to if (seguir) actuales + cocineroId else actuales - cocineroId)
        }
        return Result.success(EstadoSeguimiento(cocineroId = cocineroId, siguiendo = seguir, esSimulado = false))
    }
}

@Singleton
class FakeAndroidContactoRepository @Inject constructor() : ContactoRepository {
    val solicitudesEnviadas = mutableListOf<SolicitudContacto>()
    var simularError: Boolean = false
    var mensajeError: String = "No se encontró el endpoint de contacto en el servidor."

    fun reiniciar() {
        solicitudesEnviadas.clear()
        simularError = false
    }

    override fun obtenerCanalesContacto(): CanalesContacto = RemoteContactoRepository.CANALES_OFICIALES

    override suspend fun enviarMensaje(solicitud: SolicitudContacto): Result<Unit> {
        if (simularError) return Result.failure(AppException(mensajeError))
        solicitudesEnviadas.add(solicitud)
        return Result.success(Unit)
    }
}

@Singleton
class FakeAndroidFcmTokenProvider @Inject constructor() : FcmTokenProvider {
    var token: String = "fcm-token-emulador-1234567890"
    var llamadasEliminar: Int = 0
    override suspend fun obtenerTokenActual(): Result<String> = Result.success(token)
    override suspend fun eliminarTokenLocal(): Result<Unit> {
        llamadasEliminar++
        return Result.success(Unit)
    }
}

@Singleton
class FakeAndroidFcmTokenStorage @Inject constructor() : FcmTokenStorage {
    var registrado: String? = null
    var usuario: String? = null
    var ultimoConocido: String? = null
    var pendienteInvalidacion: Boolean = false

    fun reiniciar() {
        registrado = null
        usuario = null
        ultimoConocido = null
        pendienteInvalidacion = false
    }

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

@Singleton
class FakeAndroidDispositivoFcmRepository @Inject constructor(
    private val session: InMemorySessionStorage,
) : DispositivoFcmRepository {
    private val _estado = MutableStateFlow(EstadoRegistroFcm.INACTIVO)
    override val estadoSincronizacion: StateFlow<EstadoRegistroFcm> = _estado.asStateFlow()

    var llamadasRegistrar: Int = 0
    var llamadasActualizarToken: Int = 0
    var llamadasDesasociar: Int = 0
    var llamadasProcesarPendiente: Int = 0
    var llamadasInvalidarPorExpiracion: Int = 0
    var llamadasMarcarPendiente: Int = 0

    fun reiniciar() {
        llamadasRegistrar = 0
        llamadasActualizarToken = 0
        llamadasDesasociar = 0
        llamadasProcesarPendiente = 0
        llamadasInvalidarPorExpiracion = 0
        llamadasMarcarPendiente = 0
        _estado.value = EstadoRegistroFcm.INACTIVO
    }

    override suspend fun registrarDispositivoActual(forzar: Boolean): Result<Unit> {
        if (session.token().isNullOrBlank()) {
            _estado.value = EstadoRegistroFcm.RESTRINGIDO_VISITANTE
            return Result.success(Unit)
        }
        llamadasRegistrar++
        _estado.value = EstadoRegistroFcm.REGISTRADO
        return Result.success(Unit)
    }

    override suspend fun actualizarTokenRenovado(nuevoToken: String): Result<Unit> {
        llamadasActualizarToken++
        _estado.value = if (session.token().isNullOrBlank()) {
            EstadoRegistroFcm.RESTRINGIDO_VISITANTE
        } else {
            EstadoRegistroFcm.REGISTRADO
        }
        return Result.success(Unit)
    }

    override suspend fun desasociarDispositivoActual(): Result<Unit> {
        llamadasDesasociar++
        _estado.value = EstadoRegistroFcm.INACTIVO
        return Result.success(Unit)
    }

    override suspend fun procesarInvalidacionPendiente(): Result<Unit> {
        llamadasProcesarPendiente++
        return Result.success(Unit)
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
        _estado.value = EstadoRegistroFcm.INACTIVO
    }
}

@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [
        AuthRepositoryModule::class,
        RecetasRepositoryModule::class,
        ConnectivityModule::class,
        FollowModule::class,
        ContactoModule::class,
        FcmModule::class,
    ],
)
abstract class FakeTestRepositoriesModule {

    @Binds
    @Singleton
    abstract fun bindFcmTokenProvider(impl: FakeAndroidFcmTokenProvider): FcmTokenProvider

    @Binds
    @Singleton
    abstract fun bindFcmTokenStorage(impl: FakeAndroidFcmTokenStorage): FcmTokenStorage

    @Binds
    @Singleton
    abstract fun bindDispositivoFcmRepository(impl: FakeAndroidDispositivoFcmRepository): DispositivoFcmRepository

    @Binds
    @Singleton
    abstract fun bindContactoRepository(impl: FakeAndroidContactoRepository): ContactoRepository

    @Binds
    @Singleton
    abstract fun bindFollowRepository(impl: FakeAndroidFollowRepository): FollowRepository

    @Binds
    @Singleton
    abstract fun bindObservadorConectividad(impl: FakeAndroidObservadorConectividad): ObservadorConectividad

    @Binds
    @Singleton
    abstract fun bindTokenProvider(impl: InMemorySessionStorage): TokenProvider

    @Binds
    @Singleton
    abstract fun bindSessionStorage(impl: InMemorySessionStorage): SessionStorage

    @Binds
    @Singleton
    abstract fun bindVisitorTokenProvider(impl: InMemoryVisitorStorage): VisitorTokenProvider

    @Binds
    @Singleton
    abstract fun bindVisitorStorage(impl: InMemoryVisitorStorage): VisitorStorage

    @Binds
    @Singleton
    abstract fun bindAuthRepository(impl: FakeAndroidAuthRepository): AuthRepository

    @Binds
    @Singleton
    abstract fun bindRecetaRepository(impl: FakeAndroidRecetaRepository): RecetaRepository

    @Binds
    @Singleton
    abstract fun bindImagenRepository(impl: FakeAndroidImagenRepository): ImagenRepository

    @Binds
    @Singleton
    abstract fun bindProcesadorImagen(impl: FakeAndroidProcesadorImagen): ProcesadorImagen

    // Se conserva la implementación real RecetaTtsServiceImpl junto con AndroidTtsEngine (core/hardware/tts/di/TtsModule).
    @Binds
    @Singleton
    abstract fun bindRecetaTtsService(impl: RecetaTtsServiceImpl): RecetaTtsService
}
