package com.perezgomez.recetario.features.recetas.data.repositories

import com.perezgomez.recetario.core.network.ApiCaller
import com.perezgomez.recetario.features.auth.data.datasources.remote.api.AuthApiService
import com.perezgomez.recetario.features.auth.data.datasources.remote.models.LoginRequestDto
import com.perezgomez.recetario.features.auth.data.datasources.remote.models.RegistroRequestDto
import com.perezgomez.recetario.features.auth.data.datasources.remote.models.SesionDto
import com.perezgomez.recetario.features.auth.data.datasources.remote.models.UsuarioDto
import com.perezgomez.recetario.features.auth.data.datasources.remote.models.VisitanteSesionDto
import com.perezgomez.recetario.features.auth.data.repositories.VisitorIdentityManager
import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.recetas.data.datasources.remote.api.RecetaApiService
import com.perezgomez.recetario.features.recetas.data.datasources.remote.mapper.toRequestDto
import com.perezgomez.recetario.features.recetas.data.datasources.remote.models.FavoritoRespuestaDto
import com.perezgomez.recetario.features.recetas.data.datasources.remote.models.FirmaImagenDto
import com.perezgomez.recetario.features.recetas.data.datasources.remote.models.IngredienteDto
import com.perezgomez.recetario.features.recetas.data.datasources.remote.models.LikeRespuestaDto
import com.perezgomez.recetario.features.recetas.data.datasources.remote.models.RecetaDto
import com.perezgomez.recetario.features.recetas.data.datasources.remote.models.RecetaRequestDto
import com.perezgomez.recetario.features.recetas.data.datasources.remote.models.RecetasResponseDto
import com.perezgomez.recetario.features.recetas.domain.entities.CambioImagen
import com.perezgomez.recetario.features.recetas.domain.entities.Ingrediente
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.util.FakeRecetaDao
import com.perezgomez.recetario.util.FakeSeguimientoDao
import com.perezgomez.recetario.util.FakeSessionStorage
import com.perezgomez.recetario.util.FakeVisitorStorage
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RecetaRepositoryImplTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private lateinit var fakeApi: FakeRecetaApiService
    private lateinit var fakeDao: FakeRecetaDao
    private lateinit var fakeSeguimientoDao: FakeSeguimientoDao
    private lateinit var sessionStorage: FakeSessionStorage
    private lateinit var visitorStorage: FakeVisitorStorage
    private lateinit var repository: RecetaRepositoryImpl

    private val receta = Receta(
        id = "receta-1",
        titulo = "Sopa",
        categoria = "comida",
        tiempoMinutos = 10,
        porciones = 2,
        ingredientes = emptyList(),
        pasos = listOf("Hervir"),
    )

    @Before
    fun setUp() {
        fakeApi = FakeRecetaApiService()
        fakeDao = FakeRecetaDao()
        fakeSeguimientoDao = FakeSeguimientoDao()
        sessionStorage = FakeSessionStorage()
        visitorStorage = FakeVisitorStorage()
        val apiCaller = ApiCaller(json)
        val visitorManager = VisitorIdentityManager(FakeAuthApiService(), visitorStorage, apiCaller)
        repository = RecetaRepositoryImpl(
            api = fakeApi,
            recetaDao = fakeDao,
            seguimientoDao = fakeSeguimientoDao,
            sessionStorage = sessionStorage,
            visitorIdentityManager = visitorManager,
            apiCaller = apiCaller,
        )
    }

    private fun dto(
        id: String,
        esPropia: Boolean = false,
        esFavorito: Boolean = false,
        likesCount: Int = 0,
        leDiLike: Boolean = false,
        imagenUrl: String? = null,
        ingredientes: List<IngredienteDto> = listOf(IngredienteDto("Tomate", "3", "piezas")),
        pasos: List<String> = listOf("Picar tomate", "Cocinar a fuego lento"),
        actualizadaEn: String = "2026-12-01T10:00:00Z",
        autorId: String? = null,
        autorNombre: String? = null,
        siguiendoAutor: Boolean = false,
    ) = RecetaDto(
        recetaId = id,
        titulo = "R $id",
        descripcion = "Descripción de $id",
        categoria = "comida",
        tiempoMinutos = 25,
        porciones = 4,
        ingredientes = ingredientes,
        pasos = pasos,
        esPropia = esPropia,
        esFavorito = esFavorito,
        likesCount = likesCount,
        leDiLike = leDiLike,
        imagenUrl = imagenUrl,
        actualizadaEn = actualizadaEn,
        autorId = autorId,
        autorNombre = autorNombre,
        siguiendoAutor = siguiendoAutor,
    )

    @Test
    fun listar_publico_noPideSoloMiasYGuardaEnCacheLocal() = runTest {
        fakeApi.recetas += dto("a", esPropia = false)
        repository.listar(soloMias = false)

        assertEquals(null, fakeApi.ultimoMias)
        val cacheadas = repository.observarCatalogo().first()
        assertEquals(listOf("a"), cacheadas.map { it.id })
        assertEquals(listOf(Ingrediente("Tomate", "3", "piezas")), cacheadas[0].ingredientes)
        assertEquals(listOf("Picar tomate", "Cocinar a fuego lento"), cacheadas[0].pasos)
    }

    @Test
    fun listar_soloMias_pideMiasTrueYConservaEsPropiaDeLaApi() = runTest {
        fakeApi.recetas += dto("a", esPropia = true)
        fakeApi.recetas += dto("b", esPropia = false)

        val resultado = repository.listar(soloMias = true).getOrThrow()

        assertEquals(true, fakeApi.ultimoMias)
        assertEquals(listOf("a"), resultado.map { it.id })
        assertTrue(resultado[0].esPropia)
        assertEquals(listOf("a"), repository.observarMisRecetas().first().map { it.id })
    }

    @Test
    fun obtener_mapeaImagenYPropiedadYPersisteDetalleCompleto() = runTest {
        fakeApi.recetas += dto(
            id = "a",
            esPropia = true,
            imagenUrl = "https://res.cloudinary.com/x/image/upload/recetario/recetas/a.jpg",
        )

        val r = repository.obtener("a").getOrThrow()

        assertTrue(r.esPropia)
        assertEquals("https://res.cloudinary.com/x/image/upload/recetario/recetas/a.jpg", r.imagenUrl)

        val local = repository.observarReceta("a").first()
        assertNotNull(local)
        assertEquals("R a", local?.titulo)
        assertEquals(1, local?.ingredientes?.size)
        assertEquals(2, local?.pasos?.size)
    }

    @Test
    fun recetaSinFoto_imagenUrlEsNull() = runTest {
        fakeApi.recetas += dto("a", esPropia = false)
        assertEquals(null, repository.obtener("a").getOrThrow().imagenUrl)
    }

    @Test
    fun eliminar_llamaALaApiYEliminaDeCacheLocal() = runTest {
        fakeApi.recetas += dto("a", esPropia = true)
        repository.listar(soloMias = false).getOrThrow()
        assertNotNull(repository.observarReceta("a").first())

        assertTrue(repository.eliminar("a").isSuccess)
        assertFalse(fakeApi.recetas.any { it.recetaId == "a" })
        assertNull(repository.observarReceta("a").first())
    }

    @Test
    fun sinConexion_conservaCachePreviaEnExplorarMisRecetasFavoritosYDetalle() = runTest {
        fakeApi.recetas += dto("pub-1", esPropia = false, esFavorito = true, likesCount = 7)
        fakeApi.recetas += dto("mia-1", esPropia = true, esFavorito = false, likesCount = 2)

        repository.listar(soloMias = false).getOrThrow()
        repository.listar(soloMias = true).getOrThrow()
        repository.listarFavoritos().getOrThrow()

        // Simular desconexión total de internet
        fakeApi.fallarConRed = true

        assertTrue(repository.listar(soloMias = false).isFailure)
        assertTrue(repository.listar(soloMias = true).isFailure)
        assertTrue(repository.listarFavoritos().isFailure)
        assertTrue(repository.obtener("pub-1").isFailure)

        // La caché Room debe seguir intacta y disponible para lectura offline y TTS
        assertEquals(2, repository.observarCatalogo().first().size)
        assertEquals(listOf("mia-1"), repository.observarMisRecetas().first().map { it.id })
        assertEquals(listOf("pub-1"), repository.observarFavoritos().first().map { it.id })
        val detalleOffline = repository.observarReceta("pub-1").first()
        assertNotNull(detalleOffline)
        assertEquals(listOf("Picar tomate", "Cocinar a fuego lento"), detalleOffline?.pasos)
    }

    @Test
    fun separacionPrivadaPorUsuario_noFiltraFavoritosNiRecetasPropiasEntreCuentasYVisitante() = runTest {
        // Usuario 1 sincroniza su propia receta y un favorito privado
        sessionStorage.guardarSesion("jwt-u1", Usuario("u1", "Ana", "ana@test.com"))
        fakeApi.recetas += dto("r1", esPropia = true, esFavorito = true, leDiLike = true, likesCount = 5)
        repository.listar(soloMias = false).getOrThrow()
        repository.listar(soloMias = true).getOrThrow()
        repository.listarFavoritos().getOrThrow()

        assertEquals(listOf("r1"), repository.observarMisRecetas().first().map { it.id })
        assertEquals(listOf("r1"), repository.observarFavoritos().first().map { it.id })

        // Cambia a Usuario 2: no debe ver ni recetas propias ni favoritos ni like de Usuario 1
        sessionStorage.guardarSesion("jwt-u2", Usuario("u2", "Luis", "luis@test.com"))
        assertTrue(repository.observarMisRecetas().first().isEmpty())
        assertTrue(repository.observarFavoritos().first().isEmpty())
        val vistaU2 = repository.observarCatalogo().first().first()
        assertFalse(vistaU2.esPropia)
        assertFalse(vistaU2.esFavorito)
        assertFalse(vistaU2.leDiLike)
        assertEquals(5, vistaU2.likesCount)

        // Cambia a Visitante (sin sesión): ve el catálogo público pero cero datos privados
        sessionStorage.limpiar()
        assertTrue(repository.observarMisRecetas().first().isEmpty())
        assertTrue(repository.observarFavoritos().first().isEmpty())
        val vistaVisitante = repository.observarCatalogo().first().first()
        assertFalse(vistaVisitante.esPropia)
        assertFalse(vistaVisitante.esFavorito)
        assertFalse(vistaVisitante.leDiLike)

        // Si Usuario 1 vuelve a iniciar sesión sin red, su partición privada sigue aislada e intacta
        sessionStorage.guardarSesion("jwt-u1", Usuario("u1", "Ana", "ana@test.com"))
        assertEquals(listOf("r1"), repository.observarMisRecetas().first().map { it.id })
        assertEquals(listOf("r1"), repository.observarFavoritos().first().map { it.id })
    }

    @Test
    fun mutacionesConfirmadasActualizanRoom_yFallosDeRedNoModificanCacheLocal() = runTest {
        fakeApi.recetas += dto("r1", esPropia = true, esFavorito = false, likesCount = 1, leDiLike = false)
        repository.listar(soloMias = false).getOrThrow()

        // Confirmado: dar like y guardar favorito actualizan Room
        assertTrue(repository.darLike("r1").isSuccess)
        assertTrue(repository.guardarFavorito("r1").isSuccess)
        val confirmada = repository.observarReceta("r1").first()!!
        assertEquals(2, confirmada.likesCount)
        assertTrue(confirmada.leDiLike)
        assertTrue(confirmada.esFavorito)
        assertEquals(listOf("r1"), repository.observarFavoritos().first().map { it.id })

        // Error de red: quitar favorito o eliminar NO alteran Room (sin Outbox ni mutación local falsa)
        fakeApi.fallarConRed = true
        assertTrue(repository.quitarFavorito("r1").isFailure)
        assertTrue(repository.eliminar("r1").isFailure)
        val trasFallo = repository.observarReceta("r1").first()!!
        assertTrue(trasFallo.esFavorito)
        assertEquals(listOf("r1"), repository.observarFavoritos().first().map { it.id })
    }

    @Test
    fun listarYObtener_mapeanAutorIdAutorNombreYSiguiendoAutorYSincronizanSeguimientosEnRoom() = runTest {
        sessionStorage.guardarSesion("jwt-u1", Usuario("u1", "Ana", "ana@test.com"))
        fakeApi.recetas += dto(
            id = "r-sofia-1",
            autorId = "chef-sofia",
            autorNombre = "Chef Sofía",
            siguiendoAutor = true,
        )
        fakeApi.recetas += dto(
            id = "r-sofia-2",
            autorId = "chef-sofia",
            autorNombre = "Chef Sofía",
            siguiendoAutor = false,
        )
        fakeApi.recetas += dto(
            id = "r-luis-1",
            autorId = "chef-luis",
            autorNombre = "Chef Luis",
            siguiendoAutor = false,
        )

        repository.listar(soloMias = false).getOrThrow()

        // El DTO se mapea completo y el estado confirmado se espeja en SeguimientoDao
        val segSofia = fakeSeguimientoDao.obtenerSeguimiento("USER#u1", "chef-sofia")
        assertNotNull(segSofia)
        assertEquals("Chef Sofía", segSofia?.autorNombre)
        assertNull(fakeSeguimientoDao.obtenerSeguimiento("USER#u1", "chef-luis"))

        val catalogo = repository.observarCatalogo().first().associateBy { it.id }
        assertEquals("chef-sofia", catalogo["r-sofia-1"]?.autorId)
        assertEquals("Chef Sofía", catalogo["r-sofia-1"]?.autorNombre)
        assertTrue(catalogo["r-sofia-1"]?.siguiendoAutor == true)
        assertFalse(catalogo["r-luis-1"]?.siguiendoAutor == true)

        // Si cambia a Visitante (sin sesión), siguiendoAutor queda en false y no se crea entrada para ANON
        sessionStorage.limpiar()
        repository.listar(soloMias = false).getOrThrow()
        assertNull(fakeSeguimientoDao.obtenerSeguimiento("ANON", "chef-sofia"))
        assertFalse(repository.observarReceta("r-sofia-1").first()?.siguiendoAutor == true)
    }

    // ---- la API distingue "omitido", null y texto en imagenUrl/imagenPublicId ----

    private fun cuerpo(imagen: CambioImagen): JsonObject =
        json.encodeToJsonElement(RecetaRequestDto.serializer(), receta.toRequestDto(imagen)).jsonObject

    @Test
    fun cuerpoMantener_noIncluyeLosCamposDeImagen() {
        val c = cuerpo(CambioImagen.Mantener)
        assertFalse(c.containsKey("imagenUrl"))
        assertFalse(c.containsKey("imagenPublicId"))
    }

    @Test
    fun cuerpoQuitar_enviaAmbosCamposEnNull() {
        val c = cuerpo(CambioImagen.Quitar)
        assertEquals(JsonNull, c["imagenUrl"])
        assertEquals(JsonNull, c["imagenPublicId"])
    }

    @Test
    fun cuerpoEstablecer_enviaUrlYPublicId() {
        val c = cuerpo(CambioImagen.Establecer("https://x/y.jpg", "recetario/recetas/receta-1"))
        assertEquals(JsonPrimitive("https://x/y.jpg"), c["imagenUrl"])
        assertEquals(JsonPrimitive("recetario/recetas/receta-1"), c["imagenPublicId"])
    }

    @Test
    fun toRequestDto_sinFavorita_omiteCampoParaNoSobrescribirHistorico() {
        val obj = json.encodeToJsonElement(
            RecetaRequestDto.serializer(),
            receta.copy(favorita = true).toRequestDto(incluirFavorita = false),
        ).jsonObject
        assertFalse(obj.containsKey("favorita"))
    }

    private class FakeRecetaApiService : RecetaApiService {
        val recetas = mutableListOf<RecetaDto>()
        var ultimoMias: Boolean? = null
        var fallarConRed: Boolean = false

        private fun comprobarRed() {
            if (fallarConRed) throw IOException("Sin conexión")
        }

        override suspend fun listar(mias: Boolean?): RecetasResponseDto {
            comprobarRed()
            ultimoMias = mias
            return RecetasResponseDto(recetas = if (mias == true) recetas.filter { it.esPropia } else recetas)
        }

        override suspend fun obtener(id: String): RecetaDto {
            comprobarRed()
            return recetas.first { it.recetaId == id }
        }

        override suspend fun crear(body: RecetaRequestDto): RecetaDto {
            comprobarRed()
            val d = RecetaDto(recetaId = "receta-${recetas.size + 1}", titulo = body.titulo, esPropia = true)
            recetas.add(d)
            return d
        }

        override suspend fun actualizar(id: String, body: RecetaRequestDto): RecetaDto {
            comprobarRed()
            return recetas.first { it.recetaId == id }
        }

        override suspend fun firmarImagen(id: String): FirmaImagenDto {
            comprobarRed()
            return FirmaImagenDto(
                uploadUrl = "https://api.cloudinary.com/v1_1/demo/image/upload",
                cloudName = "demo",
                apiKey = "k",
                timestamp = 1L,
                signature = "s",
                publicId = "recetario/recetas/$id",
                allowedFormats = "jpg,png,webp",
                overwrite = true,
                invalidate = true,
            )
        }

        override suspend fun eliminar(id: String) {
            comprobarRed()
            recetas.removeAll { it.recetaId == id }
        }

        override suspend fun darLike(id: String): LikeRespuestaDto {
            comprobarRed()
            val idx = recetas.indexOfFirst { it.recetaId == id }
            val actual = recetas[idx]
            val nuevo = actual.copy(likesCount = actual.likesCount + 1, leDiLike = true)
            recetas[idx] = nuevo
            return LikeRespuestaDto(recetaId = id, likesCount = nuevo.likesCount, leDiLike = true)
        }

        override suspend fun quitarLike(id: String): LikeRespuestaDto {
            comprobarRed()
            val idx = recetas.indexOfFirst { it.recetaId == id }
            val actual = recetas[idx]
            val nuevo = actual.copy(likesCount = (actual.likesCount - 1).coerceAtLeast(0), leDiLike = false)
            recetas[idx] = nuevo
            return LikeRespuestaDto(recetaId = id, likesCount = nuevo.likesCount, leDiLike = false)
        }

        override suspend fun listarFavoritos(): RecetasResponseDto {
            comprobarRed()
            return RecetasResponseDto(recetas = recetas.filter { it.esFavorito })
        }

        override suspend fun guardarFavorito(id: String): FavoritoRespuestaDto {
            comprobarRed()
            return FavoritoRespuestaDto(recetaId = id, esFavorito = true)
        }

        override suspend fun quitarFavorito(id: String): FavoritoRespuestaDto {
            comprobarRed()
            return FavoritoRespuestaDto(recetaId = id, esFavorito = false)
        }
    }

    private class FakeAuthApiService : AuthApiService {
        override suspend fun crearSesionVisitante() =
            VisitanteSesionDto(visitorId = "v-1", visitorToken = "v-1.sig")

        override suspend fun registrar(body: RegistroRequestDto, visitorToken: String?) =
            SesionDto("t", UsuarioDto("u", body.nombre, body.correo))

        override suspend fun iniciarSesion(body: LoginRequestDto, visitorToken: String?) =
            SesionDto("t", UsuarioDto("u", "Chef", body.correo))

        override suspend fun obtenerPerfil() =
            UsuarioDto("u", "Chef", "chef@test.com", "COCINERO")
    }
}
