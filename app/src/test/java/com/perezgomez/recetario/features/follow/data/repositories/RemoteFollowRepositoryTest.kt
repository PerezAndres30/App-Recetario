package com.perezgomez.recetario.features.follow.data.repositories

import com.perezgomez.recetario.core.domain.error.UnauthorizedException
import com.perezgomez.recetario.core.network.ApiCaller
import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.follow.data.datasources.remote.CocineroSeguidoDto
import com.perezgomez.recetario.features.follow.data.datasources.remote.EstadoSeguimientoDto
import com.perezgomez.recetario.features.follow.data.datasources.remote.FollowApiService
import com.perezgomez.recetario.features.follow.data.datasources.remote.SeguidosResponseDto
import com.perezgomez.recetario.features.recetas.data.datasources.local.toEntity
import com.perezgomez.recetario.features.recetas.data.datasources.local.toEstadoUsuarioEntity
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.util.FakeRecetaDao
import com.perezgomez.recetario.util.FakeSeguimientoDao
import com.perezgomez.recetario.util.FakeSessionStorage
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

private class FakeFollowApiService : FollowApiService {
    var simularOffline = false
    var simular401 = false
    val seguidosServidor = mutableSetOf<String>()
    var seguidoresCount = 4

    private fun lanzarSiFalla() {
        if (simularOffline) throw IOException("Sin internet")
        if (simular401) {
            val body = """{"error":"Token expirado"}""".toResponseBody("application/json".toMediaType())
            throw HttpException(Response.error<EstadoSeguimientoDto>(401, body))
        }
    }

    override suspend fun seguir(autorId: String): EstadoSeguimientoDto {
        lanzarSiFalla()
        seguidosServidor.add(autorId)
        return EstadoSeguimientoDto(autorId = autorId, siguiendo = true)
    }

    override suspend fun dejarDeSeguir(autorId: String): EstadoSeguimientoDto {
        lanzarSiFalla()
        seguidosServidor.remove(autorId)
        return EstadoSeguimientoDto(autorId = autorId, siguiendo = false)
    }

    override suspend fun consultarSeguimiento(autorId: String): EstadoSeguimientoDto {
        lanzarSiFalla()
        return EstadoSeguimientoDto(
            autorId = autorId,
            siguiendo = autorId in seguidosServidor,
            seguidores = seguidoresCount,
        )
    }

    override suspend fun listarSeguidos(): SeguidosResponseDto {
        lanzarSiFalla()
        return SeguidosResponseDto(
            seguidos = seguidosServidor.map {
                CocineroSeguidoDto(autorId = it, autorNombre = "Chef $it", siguiendoDesde = "2026-12-03T10:00:00Z")
            },
        )
    }
}

class RemoteFollowRepositoryTest {

    private lateinit var api: FakeFollowApiService
    private lateinit var seguimientoDao: FakeSeguimientoDao
    private lateinit var recetaDao: FakeRecetaDao
    private lateinit var session: FakeSessionStorage
    private lateinit var repository: RemoteFollowRepository

    @Before
    fun setUp() {
        api = FakeFollowApiService()
        seguimientoDao = FakeSeguimientoDao()
        recetaDao = FakeRecetaDao()
        session = FakeSessionStorage(
            tokenActual = "jwt-ana",
            usuarioActual = Usuario("user-ana", "Ana", "ana@example.com"),
        )
        repository = RemoteFollowRepository(
            api = api,
            seguimientoDao = seguimientoDao,
            recetaDao = recetaDao,
            sessionStorage = session,
            apiCaller = ApiCaller(Json { ignoreUnknownKeys = true }),
        )
    }

    @Test
    fun seguirYDejarDeSeguir_actualizaRoomConsistenteEntreTodasLasRecetasDelMismoAutor() = runTest {
        val r1 = Receta(id = "r-1", titulo = "Mole", categoria = "comida", tiempoMinutos = 60, porciones = 4, ingredientes = emptyList(), pasos = emptyList(), autorId = "chef-sofia", autorNombre = "Chef Sofía")
        val r2 = Receta(id = "r-2", titulo = "Chiles", categoria = "comida", tiempoMinutos = 40, porciones = 4, ingredientes = emptyList(), pasos = emptyList(), autorId = "chef-sofia", autorNombre = "Chef Sofía")
        recetaDao.guardarRecetaIndividual(r1.toEntity(true), r1.toEstadoUsuarioEntity("USER#user-ana"))
        recetaDao.guardarRecetaIndividual(r2.toEntity(true), r2.toEstadoUsuarioEntity("USER#user-ana"))

        val resSeguir = repository.seguir("chef-sofia")
        assertTrue(resSeguir.isSuccess)
        assertFalse(resSeguir.getOrThrow().esSimulado)
        assertTrue(repository.observarEstadoSeguimiento("chef-sofia").first().siguiendo)
        assertEquals(true, recetaDao.obtenerPorId("r-1", "USER#user-ana")?.siguiendoAutor)
        assertEquals(true, recetaDao.obtenerPorId("r-2", "USER#user-ana")?.siguiendoAutor)

        val resDejar = repository.dejarDeSeguir("chef-sofia")
        assertTrue(resDejar.isSuccess)
        assertFalse(repository.observarEstadoSeguimiento("chef-sofia").first().siguiendo)
        assertEquals(false, recetaDao.obtenerPorId("r-1", "USER#user-ana")?.siguiendoAutor)
        assertEquals(false, recetaDao.obtenerPorId("r-2", "USER#user-ana")?.siguiendoAutor)
    }

    @Test
    fun sinConexion_noGuardaOperacionNoConfirmadaEnRoom() = runTest {
        api.simularOffline = true

        val res = repository.seguir("chef-sofia")

        assertTrue(res.isFailure)
        assertFalse(repository.observarEstadoSeguimiento("chef-sofia").first().siguiendo)
    }

    @Test
    fun refrescarEstadoYSincronizarSeguidos_actualizanRoomConVerdadDelServidor() = runTest {
        api.seguidosServidor.add("chef-sofia")
        api.seguidoresCount = 9

        val refrescado = repository.refrescarEstadoSeguimiento("chef-sofia").getOrThrow()
        assertTrue(refrescado.siguiendo)
        assertEquals(9, refrescado.seguidores)
        assertEquals(9, repository.observarEstadoSeguimiento("chef-sofia").first().seguidores)

        api.seguidosServidor.add("chef-diego")
        val seguidos = repository.sincronizarSeguidos().getOrThrow()
        assertEquals(2, seguidos.size)
        assertEquals(2, repository.observarSeguidos().first().size)
    }

    @Test
    fun aislamientoPorUsuario_visitanteYOtraCuentaNoVenSeguidosDeAna() = runTest {
        repository.seguir("chef-sofia")
        assertTrue(repository.observarEstadoSeguimiento("chef-sofia").first().siguiendo)

        // Otra cuenta
        session.guardarSesion("jwt-luis", Usuario("user-luis", "Luis", "luis@example.com"))
        assertFalse(repository.observarEstadoSeguimiento("chef-sofia").first().siguiendo)
        assertTrue(repository.observarSeguidos().first().isEmpty())

        // Visitante sin JWT
        session.limpiar()
        assertFalse(repository.observarEstadoSeguimiento("chef-sofia").first().siguiendo)
        assertTrue(repository.seguir("chef-sofia").isFailure)
    }

    @Test
    fun autoseguimientoY401_seManejanSinCorromperRoom() = runTest {
        val auto = repository.seguir("user-ana")
        assertTrue(auto.isFailure)
        assertTrue(auto.exceptionOrNull()?.message?.contains("ti mismo") == true)

        api.simular401 = true
        val exp = repository.seguir("chef-sofia")
        assertTrue(exp.isFailure)
        assertTrue(exp.exceptionOrNull() is UnauthorizedException)
        assertFalse(repository.observarEstadoSeguimiento("chef-sofia").first().siguiendo)
    }

    @Test
    fun sincronizarSeguidos_limpiaSiguiendoAutorObsoletoEnRecetasCuandoUsuarioDejaDeSeguir() = runTest {
        val rSofia1 = Receta(id = "r-sofia-1", titulo = "Mole", categoria = "comida", tiempoMinutos = 60, porciones = 4, ingredientes = emptyList(), pasos = emptyList(), autorId = "chef-sofia", autorNombre = "Chef Sofía", siguiendoAutor = true)
        val rSofia2 = Receta(id = "r-sofia-2", titulo = "Pozole", categoria = "comida", tiempoMinutos = 90, porciones = 6, ingredientes = emptyList(), pasos = emptyList(), autorId = "chef-sofia", autorNombre = "Chef Sofía", siguiendoAutor = true)
        val rDiego = Receta(id = "r-diego-1", titulo = "Ceviche", categoria = "comida", tiempoMinutos = 25, porciones = 2, ingredientes = emptyList(), pasos = emptyList(), autorId = "chef-diego", autorNombre = "Chef Diego", siguiendoAutor = true)
        recetaDao.guardarRecetaIndividual(rSofia1.toEntity(true), rSofia1.toEstadoUsuarioEntity("USER#user-ana"))
        recetaDao.guardarRecetaIndividual(rSofia2.toEntity(true), rSofia2.toEstadoUsuarioEntity("USER#user-ana"))
        recetaDao.guardarRecetaIndividual(rDiego.toEntity(true), rDiego.toEstadoUsuarioEntity("USER#user-ana"))

        // Inicialmente sigue a ambos cocineros
        api.seguidosServidor.addAll(listOf("chef-sofia", "chef-diego"))
        assertTrue(repository.sincronizarSeguidos().isSuccess)
        assertEquals(true, recetaDao.obtenerPorId("r-sofia-1", "USER#user-ana")?.siguiendoAutor)
        assertEquals(true, recetaDao.obtenerPorId("r-sofia-2", "USER#user-ana")?.siguiendoAutor)
        assertEquals(true, recetaDao.obtenerPorId("r-diego-1", "USER#user-ana")?.siguiendoAutor)

        // En el servidor dejó de seguir a chef-sofia -> la sincronización debe limpiar sus recetas en Room
        api.seguidosServidor.remove("chef-sofia")
        assertTrue(repository.sincronizarSeguidos().isSuccess)

        assertFalse(repository.observarEstadoSeguimiento("chef-sofia").first().siguiendo)
        assertTrue(repository.observarEstadoSeguimiento("chef-diego").first().siguiendo)
        assertEquals(false, recetaDao.obtenerPorId("r-sofia-1", "USER#user-ana")?.siguiendoAutor)
        assertEquals(false, recetaDao.obtenerPorId("r-sofia-2", "USER#user-ana")?.siguiendoAutor)
        assertEquals(true, recetaDao.obtenerPorId("r-diego-1", "USER#user-ana")?.siguiendoAutor)
    }

    @Test
    fun mutacionEnVuelo_siCierraSesionAntesDeResponder_noPersisteSeguimientoObsoletoEnRoom() = runTest {
        val apiConCierre = object : FollowApiService {
            override suspend fun seguir(autorId: String): EstadoSeguimientoDto {
                session.limpiar()
                return EstadoSeguimientoDto(autorId = autorId, siguiendo = true)
            }
            override suspend fun dejarDeSeguir(autorId: String) = EstadoSeguimientoDto(autorId, false)
            override suspend fun consultarSeguimiento(autorId: String) = EstadoSeguimientoDto(autorId, false)
            override suspend fun listarSeguidos() = SeguidosResponseDto(emptyList())
        }
        val repoConCierre = RemoteFollowRepository(
            api = apiConCierre,
            seguimientoDao = seguimientoDao,
            recetaDao = recetaDao,
            sessionStorage = session,
            apiCaller = ApiCaller(Json { ignoreUnknownKeys = true }),
        )

        assertTrue(repoConCierre.seguir("chef-sofia").isSuccess)
        // Como la sesión se cerró en vuelo, no debe quedar persistido para user-ana
        assertEquals(null, seguimientoDao.obtenerSeguimiento("USER#user-ana", "chef-sofia"))
    }
}
