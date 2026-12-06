package com.perezgomez.recetario.features.auth.presentation.viewmodels

import com.perezgomez.recetario.core.network.ApiCaller
import com.perezgomez.recetario.features.auth.data.datasources.remote.api.AuthApiService
import com.perezgomez.recetario.features.auth.data.repositories.AuthRepositoryImpl
import com.perezgomez.recetario.features.auth.domain.entities.RolUsuario
import com.perezgomez.recetario.features.auth.domain.usecases.RegistrarUsuarioUseCase
import com.perezgomez.recetario.util.FakeAuthRepository
import com.perezgomez.recetario.util.FakeSessionStorage
import com.perezgomez.recetario.util.FakeVisitorStorage
import com.perezgomez.recetario.util.MainDispatcherRule
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

@OptIn(ExperimentalCoroutinesApi::class)
class RegisterRoleAndPermissionsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun registerViewModel_sinSeleccionarRol_exigeSeleccionExplicitaYNoRegistra() = runTest {
        val authRepo = FakeAuthRepository(null)
        val vm = RegisterViewModel(RegistrarUsuarioUseCase(authRepo))

        vm.onNombreChange("Ana Sofía")
        vm.onCorreoChange("ana@example.com")
        vm.onPasswordChange("ClaveSegura123")
        vm.onConfirmacionChange("ClaveSegura123")

        assertNull(vm.uiState.value.rolSeleccionado)
        vm.onRegistrar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("Selecciona tu tipo de cuenta para continuar", vm.uiState.value.rolError)
        assertEquals(0, authRepo.llamadasRegistrar)
        assertFalse(vm.uiState.value.registrado)
    }

    @Test
    fun registerViewModel_conRolExploradorYCocinero_enviaRolElegido() = runTest {
        val authRepoExp = FakeAuthRepository(null)
        val vmExp = RegisterViewModel(RegistrarUsuarioUseCase(authRepoExp))
        vmExp.onNombreChange("Luis Explorador")
        vmExp.onCorreoChange("luis@example.com")
        vmExp.onPasswordChange("ClaveSegura123")
        vmExp.onConfirmacionChange("ClaveSegura123")
        vmExp.onRolSelected(RolUsuario.EXPLORADOR)
        assertNull(vmExp.uiState.value.rolError)

        vmExp.onRegistrar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(vmExp.uiState.value.registrado)
        assertEquals(RolUsuario.EXPLORADOR, authRepoExp.ultimoRolRegistrado)

        val authRepoCoc = FakeAuthRepository(null)
        val vmCoc = RegisterViewModel(RegistrarUsuarioUseCase(authRepoCoc))
        vmCoc.onNombreChange("Chef Sofía")
        vmCoc.onCorreoChange("sofia@example.com")
        vmCoc.onPasswordChange("ClaveSegura123")
        vmCoc.onConfirmacionChange("ClaveSegura123")
        vmCoc.onRolSelected(RolUsuario.COCINERO)

        vmCoc.onRegistrar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(vmCoc.uiState.value.registrado)
        assertEquals(RolUsuario.COCINERO, authRepoCoc.ultimoRolRegistrado)
    }

    @Test
    fun postRegister_serializaCampoRolExactoYConservaRolDelServidorComoFuenteDeVerdad() = runTest {
        val cuerposEnviados = CopyOnWriteArrayList<String>()
        var rolRespuestaServidor = "EXPLORADOR"

        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val bodyStr = req.body?.let { body ->
                val buffer = Buffer()
                body.writeTo(buffer)
                buffer.readUtf8()
            }.orEmpty()
            cuerposEnviados.add(bodyStr)

            val jsonResp = """
                {
                  "token": "jwt-nuevo-123",
                  "usuario": {
                    "id": "u-server-1",
                    "nombre": "Usuario Prueba",
                    "correo": "prueba@example.com",
                    "rol": "$rolRespuestaServidor"
                  }
                }
            """.trimIndent()
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(201)
                .message("Created")
                .body(jsonResp.toResponseBody("application/json".toMediaType()))
                .build()
        }

        val api = Retrofit.Builder()
            .baseUrl("http://localhost/")
            .client(OkHttpClient.Builder().addInterceptor(interceptor).build())
            .addConverterFactory(json.asConverterFactory("application/json; charset=UTF-8".toMediaType()))
            .build()
            .create(AuthApiService::class.java)

        val sessionStorage = FakeSessionStorage(tokenActual = null, usuarioActual = null)
        val repo = AuthRepositoryImpl(api, sessionStorage, FakeVisitorStorage(), ApiCaller(json))

        // 1) Registro como EXPLORADOR -> JSON incluye "rol":"EXPLORADOR"
        rolRespuestaServidor = "EXPLORADOR"
        val resExp = repo.registrar("Luis", "luis@example.com", "ClaveSegura123", RolUsuario.EXPLORADOR).getOrThrow()
        assertEquals(RolUsuario.EXPLORADOR, resExp.rol)
        assertEquals(RolUsuario.EXPLORADOR, sessionStorage.usuario()?.rol)
        val bodyExp = json.parseToJsonElement(cuerposEnviados[0]).jsonObject
        assertEquals("EXPLORADOR", bodyExp["rol"]?.jsonPrimitive?.content)

        // 2) Registro como COCINERO -> JSON incluye "rol":"COCINERO"
        rolRespuestaServidor = "COCINERO"
        val resCoc = repo.registrar("Sofía", "sofia@example.com", "ClaveSegura123", RolUsuario.COCINERO).getOrThrow()
        assertEquals(RolUsuario.COCINERO, resCoc.rol)
        assertEquals(RolUsuario.COCINERO, sessionStorage.usuario()?.rol)
        val bodyCoc = json.parseToJsonElement(cuerposEnviados[1]).jsonObject
        assertEquals("COCINERO", bodyCoc["rol"]?.jsonPrimitive?.content)

        // 3) Si el servidor responde otro rol, se conserva el rol devuelto por el servidor como fuente de verdad
        rolRespuestaServidor = "EXPLORADOR"
        val resAutoritativo = repo.registrar("Carlos", "carlos@example.com", "ClaveSegura123", RolUsuario.COCINERO).getOrThrow()
        assertEquals(RolUsuario.EXPLORADOR, resAutoritativo.rol)
        assertEquals(RolUsuario.EXPLORADOR, sessionStorage.usuario()?.rol)
        assertNotNull(sessionStorage.token())
    }
}
