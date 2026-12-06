package com.perezgomez.recetario.core.notificaciones.data.fcm

import com.perezgomez.recetario.core.domain.error.UnauthorizedException
import com.perezgomez.recetario.core.network.ApiCaller
import com.perezgomez.recetario.core.network.AuthInterceptor
import com.perezgomez.recetario.core.notificaciones.domain.fcm.EstadoRegistroFcm
import com.perezgomez.recetario.features.auth.domain.entities.RolUsuario
import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.util.FakeFcmTokenProvider
import com.perezgomez.recetario.util.FakeFcmTokenStorage
import com.perezgomez.recetario.util.FakeSessionStorage
import com.perezgomez.recetario.util.FakeVisitorStorage
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * Pruebas unitarias de contrato HTTP (Retrofit 3 + OkHttp + Kotlinx Serialization + AuthInterceptor)
 * para `RemoteDispositivoFcmRepository` contra los endpoints oficiales de `Api_Recetario/main`:
 * - `POST /devices`
 * - `DELETE /devices`
 */
class RemoteDispositivoFcmRepositoryTest {

    private data class PeticionRegistrada(
        val metodo: String,
        val path: String,
        val queryToken: String?,
        val authHeader: String?,
        val body: String,
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private lateinit var sessionStorage: FakeSessionStorage
    private lateinit var visitorStorage: FakeVisitorStorage
    private lateinit var tokenProvider: FakeFcmTokenProvider
    private lateinit var tokenStorage: FakeFcmTokenStorage
    private lateinit var repository: RemoteDispositivoFcmRepository
    private val peticiones = CopyOnWriteArrayList<PeticionRegistrada>()

    private var codigoPost = 200
    private var codigoDelete = 200
    private var fallosTransitoriosRestantes = 0
    private var lanzarIoException = false

    @Before
    fun setUp() {
        peticiones.clear()
        codigoPost = 200
        codigoDelete = 200
        fallosTransitoriosRestantes = 0
        lanzarIoException = false

        sessionStorage = FakeSessionStorage()
        visitorStorage = FakeVisitorStorage()
        tokenProvider = FakeFcmTokenProvider("fcm-token-inicial-abcdef123456")
        tokenStorage = FakeFcmTokenStorage()

        val mockInterceptor = Interceptor { chain ->
            val req = chain.request()
            val bodyStr = req.body?.let { body ->
                val buffer = Buffer()
                body.writeTo(buffer)
                buffer.readUtf8()
            }.orEmpty()
            peticiones.add(
                PeticionRegistrada(
                    metodo = req.method,
                    path = req.url.encodedPath,
                    queryToken = req.url.queryParameter("token"),
                    authHeader = req.header("Authorization"),
                    body = bodyStr,
                ),
            )

            if (lanzarIoException) {
                throw IOException("Sin conexión simulada")
            }

            if (fallosTransitoriosRestantes > 0) {
                fallosTransitoriosRestantes--
                return@Interceptor respuesta(req, 503, """{"error":"Servicio temporalmente no disponible"}""")
            }

            when {
                req.method == "POST" && req.url.encodedPath == "/devices" ->
                    if (codigoPost == 200) {
                        respuesta(req, 200, """{"ok":true}""")
                    } else {
                        respuesta(req, codigoPost, """{"error":"Error $codigoPost"}""")
                    }

                req.method == "DELETE" && req.url.encodedPath == "/devices" ->
                    if (codigoDelete == 200) {
                        respuesta(req, 200, """{"ok":true,"eliminados":1}""")
                    } else {
                        respuesta(req, codigoDelete, """{"error":"Error $codigoDelete"}""")
                    }

                else -> respuesta(req, 404, """{"error":"Not Found"}""")
            }
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(sessionStorage, visitorStorage))
            .addInterceptor(mockInterceptor)
            .build()

        val api = Retrofit.Builder()
            .baseUrl("http://localhost/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json; charset=UTF-8".toMediaType()))
            .build()
            .create(DispositivoFcmApiService::class.java)

        repository = RemoteDispositivoFcmRepository(
            api = api,
            tokenProvider = tokenProvider,
            storage = tokenStorage,
            sessionStorage = sessionStorage,
            apiCaller = ApiCaller(json),
            maxReintentos = 2,
            esperaReintentoMs = 0L,
        )
    }

    private fun respuesta(request: okhttp3.Request, code: Int, body: String): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("HTTP $code")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()

    @Test
    fun registrarDispositivo_enviaPostDevicesConJwtYPlataformaAndroid_yDeduplicaMismoParUsuarioToken() = runTest {
        sessionStorage.guardarSesion("jwt-u1", Usuario("u1", "Chef Ana", "ana@test.com", RolUsuario.COCINERO))

        assertTrue(repository.registrarDispositivoActual().isSuccess)
        assertEquals(EstadoRegistroFcm.REGISTRADO, repository.estadoSincronizacion.value)
        assertEquals(1, peticiones.size)

        val req = peticiones.single()
        assertEquals("POST", req.metodo)
        assertEquals("/devices", req.path)
        assertEquals("Bearer jwt-u1", req.authHeader)
        val bodyJson = json.parseToJsonElement(req.body).jsonObject
        assertEquals("fcm-token-inicial-abcdef123456", bodyJson["token"]?.jsonPrimitive?.content)
        assertEquals("ANDROID", bodyJson["plataforma"]?.jsonPrimitive?.content)

        // Segunda llamada con mismo usuario y mismo token -> deduplicada (0 peticiones adicionales)
        assertTrue(repository.registrarDispositivoActual().isSuccess)
        assertEquals(1, peticiones.size)
    }

    @Test
    fun cambiarDeCuenta_desasociaAntesDeCerrarSesionYRegistraEnNuevaCuentaSinMezclarUsuarios() = runTest {
        // Cuenta 1 (COCINERO)
        sessionStorage.guardarSesion("jwt-u1", Usuario("u1", "Chef Ana", "ana@test.com", RolUsuario.COCINERO))
        assertTrue(repository.registrarDispositivoActual().isSuccess)
        assertEquals("u1", tokenStorage.usuarioAsociado())

        // Antes de cerrar sesión: DELETE /devices?token=... lleva el JWT de u1
        assertTrue(repository.desasociarDispositivoActual().isSuccess)
        val reqDelete = peticiones.last()
        assertEquals("DELETE", reqDelete.metodo)
        assertEquals("/devices", reqDelete.path)
        assertEquals("fcm-token-inicial-abcdef123456", reqDelete.queryToken)
        assertEquals("Bearer jwt-u1", reqDelete.authHeader)
        assertNull(tokenStorage.usuarioAsociado())
        assertNull(tokenStorage.tokenRegistrado())

        // Cuenta 2 (EXPLORADOR) inicia sesión con el mismo dispositivo -> vuelve a registrar para u2
        sessionStorage.guardarSesion("jwt-u2", Usuario("u2", "Explorador Luis", "luis@test.com", RolUsuario.EXPLORADOR))
        assertTrue(repository.registrarDispositivoActual().isSuccess)
        assertEquals("u2", tokenStorage.usuarioAsociado())
        val reqPostU2 = peticiones.last()
        assertEquals("POST", reqPostU2.metodo)
        assertEquals("Bearer jwt-u2", reqPostU2.authHeader)
    }

    @Test
    fun renovacionOnNewToken_registraNuevoTokenYDesasociaElAnterior() = runTest {
        sessionStorage.guardarSesion("jwt-u1", Usuario("u1", "Chef Ana", "ana@test.com"))
        assertTrue(repository.registrarDispositivoActual().isSuccess)
        peticiones.clear()

        val nuevoToken = "fcm-token-renovado-9876543210"
        assertTrue(repository.actualizarTokenRenovado(nuevoToken).isSuccess)

        assertEquals(2, peticiones.size)
        assertEquals("POST", peticiones[0].metodo)
        assertTrue(peticiones[0].body.contains(nuevoToken))
        assertEquals("DELETE", peticiones[1].metodo)
        assertEquals("fcm-token-inicial-abcdef123456", peticiones[1].queryToken)
        assertEquals(nuevoToken, tokenStorage.tokenRegistrado())
    }

    @Test
    fun visitanteNoAutenticado_noInvocaPostDevicesYMarcaRestringidoVisitante() = runTest {
        sessionStorage.limpiar()

        assertTrue(repository.registrarDispositivoActual().isSuccess)
        assertEquals(EstadoRegistroFcm.RESTRINGIDO_VISITANTE, repository.estadoSincronizacion.value)
        assertTrue(peticiones.isEmpty())

        // Si llega onNewToken estando como visitante, solo guarda localmente sin llamar a la API
        assertTrue(repository.actualizarTokenRenovado("fcm-token-visitante-0000011111").isSuccess)
        assertEquals("fcm-token-visitante-0000011111", tokenStorage.ultimoTokenConocido())
        assertTrue(peticiones.isEmpty())
    }

    @Test
    fun errorTransitorioDeRed_reintentaAutomaticamenteYRecupera_401NoReintenta() = runTest {
        sessionStorage.guardarSesion("jwt-u1", Usuario("u1", "Chef Ana", "ana@test.com"))
        fallosTransitoriosRestantes = 2

        val resultadoRecuperado = repository.registrarDispositivoActual()
        assertTrue(resultadoRecuperado.isSuccess)
        assertEquals(3, peticiones.size) // 2 fallos 503 + 1 éxito 200
        assertEquals(EstadoRegistroFcm.REGISTRADO, repository.estadoSincronizacion.value)

        // 401 Unauthorized NO debe reintentarse y limpia la asociación local
        peticiones.clear()
        codigoPost = 401
        val res401 = repository.registrarDispositivoActual(forzar = true)
        assertTrue(res401.isFailure)
        assertTrue(res401.exceptionOrNull() is UnauthorizedException)
        assertEquals(1, peticiones.size)
        assertNull(tokenStorage.tokenRegistrado())
        assertEquals(EstadoRegistroFcm.ERROR, repository.estadoSincronizacion.value)
    }

    @Test
    fun desasociarSinConexion_retornaFalloPeroLimpiaAsociacionLocalParaSiguienteCuenta() = runTest {
        sessionStorage.guardarSesion("jwt-u1", Usuario("u1", "Chef Ana", "ana@test.com"))
        assertTrue(repository.registrarDispositivoActual().isSuccess)
        assertEquals("u1", tokenStorage.usuarioAsociado())

        lanzarIoException = true
        tokenProvider.deberiaFallarEliminar = true
        val res = repository.desasociarDispositivoActual()
        assertTrue(res.isFailure)
        assertNull(tokenStorage.usuarioAsociado())
        assertNull(tokenStorage.tokenRegistrado())
        assertTrue(tokenStorage.invalidacionPendiente())
        assertEquals(EstadoRegistroFcm.INACTIVO, repository.estadoSincronizacion.value)
    }

    @Test
    fun falloDeleteDevicesConRed_invocaDeleteTokenYCompletaRevocacionSinMarcaPendiente() = runTest {
        sessionStorage.guardarSesion("jwt-u1", Usuario("u1", "Chef Ana", "ana@test.com"))
        assertTrue(repository.registrarDispositivoActual().isSuccess)
        peticiones.clear()

        codigoDelete = 500
        val res = repository.desasociarDispositivoActual()

        assertTrue(res.isFailure)
        assertEquals(1, tokenProvider.llamadasEliminar)
        assertFalse(tokenStorage.invalidacionPendiente())
        assertNull(tokenStorage.tokenRegistrado())
        assertNull(tokenStorage.ultimoTokenConocido())
    }

    @Test
    fun cierreDeSesionOffline_procesaInvalidacionPendienteAlReconectarSinSesionYSinConservarJwt() = runTest {
        sessionStorage.guardarSesion("jwt-u1", Usuario("u1", "Chef Ana", "ana@test.com"))
        assertTrue(repository.registrarDispositivoActual().isSuccess)
        peticiones.clear()

        // 1) Logout completamente offline: DELETE /devices y deleteToken() fallan
        lanzarIoException = true
        tokenProvider.deberiaFallarEliminar = true
        assertTrue(repository.desasociarDispositivoActual().isFailure)
        // Sesión y JWT se borran inmediatamente (nunca se retiene JWT)
        sessionStorage.limpiar()
        assertTrue(tokenStorage.invalidacionPendiente())
        assertEquals(1, tokenProvider.llamadasEliminar)

        // 2) Al recuperar conexión estando como visitante (sin JWT), se revoca el token localmente sin HTTP
        peticiones.clear()
        lanzarIoException = false
        tokenProvider.deberiaFallarEliminar = false
        assertTrue(repository.procesarInvalidacionPendiente().isSuccess)
        assertEquals(2, tokenProvider.llamadasEliminar)
        assertFalse(tokenStorage.invalidacionPendiente())
        assertTrue(peticiones.isEmpty())
    }

    @Test
    fun jwtExpirado401_invalidaTokenLocalSinLlamarDeleteDevices() = runTest {
        sessionStorage.guardarSesion("jwt-expirado", Usuario("u1", "Chef Ana", "ana@test.com"))
        assertTrue(repository.registrarDispositivoActual().isSuccess)
        peticiones.clear()

        // Al expirar el JWT se limpia sesión y se invoca invalidarPorSesionExpirada()
        sessionStorage.limpiar()
        assertTrue(repository.invalidarPorSesionExpirada().isSuccess)

        assertTrue(peticiones.isEmpty())
        assertEquals(1, tokenProvider.llamadasEliminar)
        assertFalse(tokenStorage.invalidacionPendiente())
        assertNull(tokenStorage.tokenRegistrado())
    }

    @Test
    fun cambioDeCuentaSinDesasociacionPrevia_rotaTokenAntesDeRegistrarNuevaCuenta() = runTest {
        // Cuenta 1 registrada con token T1
        sessionStorage.guardarSesion("jwt-u1", Usuario("u1", "Chef Ana", "ana@test.com"))
        assertTrue(repository.registrarDispositivoActual().isSuccess)
        assertEquals("u1", tokenStorage.usuarioAsociado())
        peticiones.clear()

        // Cuenta 2 inicia sesión sin haberse podido ejecutar DELETE /devices de u1
        tokenProvider.tokenTrasEliminar = "fcm-token-rotado-para-u2-99999"
        sessionStorage.guardarSesion("jwt-u2", Usuario("u2", "Explorador Luis", "luis@test.com", RolUsuario.EXPLORADOR))
        assertTrue(repository.registrarDispositivoActual().isSuccess)

        // Debe haber revocado T1 antes de registrar el nuevo token T2 para u2
        assertEquals(1, tokenProvider.llamadasEliminar)
        assertEquals("u2", tokenStorage.usuarioAsociado())
        assertEquals("fcm-token-rotado-para-u2-99999", tokenStorage.tokenRegistrado())
        assertEquals(1, peticiones.size)
        assertEquals("POST", peticiones[0].metodo)
        assertEquals("Bearer jwt-u2", peticiones[0].authHeader)
        assertTrue(peticiones[0].body.contains("fcm-token-rotado-para-u2-99999"))
    }

    @Test
    fun desasociarConTokenDesconocido_noEnviaDeleteDevicesSinQueryYRevocaLocalmente() = runTest {
        sessionStorage.guardarSesion("jwt-u1", Usuario("u1", "Chef Ana", "ana@test.com"))
        tokenProvider.deberiaFallar = true

        assertTrue(repository.desasociarDispositivoActual().isSuccess)

        // Nunca debe enviar DELETE /devices sin ?token= para no borrar otros dispositivos del usuario
        assertTrue(peticiones.isEmpty())
        assertEquals(1, tokenProvider.llamadasEliminar)
        assertFalse(tokenStorage.invalidacionPendiente())
    }

    @Test
    fun condicionDeCarrera_cierreDeSesionDuranteRegistroEnVuelo_noMarcaRegistradoYRevoca() = runTest {
        sessionStorage.guardarSesion("jwt-u1", Usuario("u1", "Chef Ana", "ana@test.com"))

        // Simulamos un proveedor/red donde el cierre de sesión limpia la sesión mientras POST /devices corre
        val interceptorConCarrera = Interceptor { chain ->
            val req = chain.request()
            // Justo antes de devolver 200 OK de POST /devices, el usuario cierra sesión
            sessionStorage.limpiar()
            repository.limpiarEstadoLocal()
            respuesta(req, 200, """{"ok":true}""")
        }
        val clientCarrera = OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(sessionStorage, visitorStorage))
            .addInterceptor(interceptorConCarrera)
            .build()
        val apiCarrera = Retrofit.Builder()
            .baseUrl("http://localhost/")
            .client(clientCarrera)
            .addConverterFactory(json.asConverterFactory("application/json; charset=UTF-8".toMediaType()))
            .build()
            .create(DispositivoFcmApiService::class.java)
        repository = RemoteDispositivoFcmRepository(
            api = apiCarrera,
            tokenProvider = tokenProvider,
            storage = tokenStorage,
            sessionStorage = sessionStorage,
            apiCaller = ApiCaller(json),
            maxReintentos = 0,
            esperaReintentoMs = 0L,
        )

        val res = repository.registrarDispositivoActual()
        assertTrue(res.isFailure)
        assertNull(tokenStorage.tokenRegistrado())
        assertNull(tokenStorage.usuarioAsociado())
        assertEquals(1, tokenProvider.llamadasEliminar)
    }
}
