package com.perezgomez.recetario.features.auth.data.repositories

import com.perezgomez.recetario.core.domain.error.UnauthorizedException
import com.perezgomez.recetario.core.network.ApiCaller
import com.perezgomez.recetario.features.auth.data.datasources.remote.api.AuthApiService
import com.perezgomez.recetario.features.auth.data.datasources.remote.models.LoginRequestDto
import com.perezgomez.recetario.features.auth.data.datasources.remote.models.RegistroRequestDto
import com.perezgomez.recetario.features.auth.data.datasources.remote.models.SesionDto
import com.perezgomez.recetario.features.auth.data.datasources.remote.models.UsuarioDto
import com.perezgomez.recetario.features.auth.data.datasources.remote.models.VisitanteSesionDto
import com.perezgomez.recetario.features.auth.domain.entities.RolUsuario
import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.auth.domain.repositories.SessionStorage
import com.perezgomez.recetario.util.FakeVisitorStorage
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

private class InMemoryTestSessionStorage(
    var tokenVal: String? = "jwt-valido",
    var userVal: Usuario? = Usuario("u-1", "Carlos", "carlos@example.com", RolUsuario.COCINERO),
) : SessionStorage {
    override fun guardarSesion(token: String, usuario: Usuario) {
        tokenVal = token
        userVal = usuario
    }
    override fun token(): String? = tokenVal
    override fun usuario(): Usuario? = userVal
    override fun limpiar() {
        tokenVal = null
        userVal = null
    }
}

class SincronizarPerfilContractTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val apiCaller = ApiCaller(json)

    private fun stubApi(onPerfil: suspend () -> UsuarioDto): AuthApiService = object : AuthApiService {
        override suspend fun crearSesionVisitante() = VisitanteSesionDto("v-1", "vt-1")
        override suspend fun registrar(body: RegistroRequestDto, visitorToken: String?) =
            SesionDto("jwt", UsuarioDto("u-1", body.nombre, body.correo, "COCINERO"))
        override suspend fun iniciarSesion(body: LoginRequestDto, visitorToken: String?) =
            SesionDto("jwt", UsuarioDto("u-1", "Ana", body.correo, "COCINERO"))
        override suspend fun obtenerPerfil(): UsuarioDto = onPerfil()
    }

    @Test
    fun sincronizarPerfil_actualizaRolYNombreDesdeContratoMain() = runTest {
        val session = InMemoryTestSessionStorage()
        val repo = AuthRepositoryImpl(
            api = stubApi {
                json.decodeFromString(
                    """{"id":"u-1","nombre":"Carlos Actualizado","correo":"carlos@example.com","rol":"EXPLORADOR"}""",
                )
            },
            session = session,
            visitorStorage = FakeVisitorStorage(),
            apiCaller = apiCaller,
        )

        val res = repo.sincronizarPerfil()

        assertTrue(res.isSuccess)
        val perfil = res.getOrThrow()
        assertEquals("Carlos Actualizado", perfil.nombre)
        assertEquals(RolUsuario.EXPLORADOR, perfil.rol)
        assertFalse(perfil.rol.puedeGestionarRecetas)
        assertEquals(RolUsuario.EXPLORADOR, session.usuario()?.rol)
    }

    @Test
    fun sincronizarPerfil_resisteNombreYCorreoNulosDeRamaFeatureBackend() = runTest {
        val session = InMemoryTestSessionStorage()
        val repo = AuthRepositoryImpl(
            api = stubApi {
                json.decodeFromString(
                    """{"id":"v-99","rol":"visitante","nombre":null,"correo":null}""",
                )
            },
            session = session,
            visitorStorage = FakeVisitorStorage(),
            apiCaller = apiCaller,
        )

        val res = repo.sincronizarPerfil()

        assertTrue(res.isSuccess)
        assertEquals("", res.getOrThrow().nombre)
        assertEquals("", res.getOrThrow().correo)
        assertEquals(RolUsuario.EXPLORADOR, res.getOrThrow().rol)
    }

    @Test
    fun sincronizarPerfil_cuandoResponde401_propagaUnauthorizedException() = runTest {
        val body = """{"error":"Token expirado"}""".toResponseBody("application/json".toMediaType())
        val repo = AuthRepositoryImpl(
            api = stubApi { throw HttpException(Response.error<UsuarioDto>(401, body)) },
            session = InMemoryTestSessionStorage(),
            visitorStorage = FakeVisitorStorage(),
            apiCaller = apiCaller,
        )

        val res = repo.sincronizarPerfil()

        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull() is UnauthorizedException)
    }
}
