package com.perezgomez.recetario.features.contacto.data.repositories

import com.perezgomez.recetario.core.domain.error.UnauthorizedException
import com.perezgomez.recetario.core.network.ApiCaller
import com.perezgomez.recetario.features.contacto.data.datasources.remote.ContactoApiService
import com.perezgomez.recetario.features.contacto.data.datasources.remote.ContactoRequestDto
import com.perezgomez.recetario.features.contacto.data.datasources.remote.ContactoResponseDto
import com.perezgomez.recetario.features.contacto.domain.entities.SolicitudContacto
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class RemoteContactoRepositoryTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val apiCaller = ApiCaller(json)

    @Test
    fun enviarMensaje_enviaPayloadExactoAlContratoPostContact() = runTest {
        var capturado: ContactoRequestDto? = null
        val api = object : ContactoApiService {
            override suspend fun enviarMensaje(body: ContactoRequestDto): ContactoResponseDto {
                capturado = body
                return ContactoResponseDto(
                    ok = true,
                    id = "contacto-uuid-1",
                    mensaje = "Mensaje recibido correctamente",
                )
            }
        }
        val repo = RemoteContactoRepository(api, apiCaller)

        val resultado = repo.enviarMensaje(
            SolicitudContacto(
                nombre = "Ivanna",
                correo = "ivanna@example.com",
                asunto = "Soporte U4",
                mensaje = "Prueba de contrato real POST /contact.",
            ),
        )

        assertTrue(resultado.isSuccess)
        assertEquals("Ivanna", capturado?.nombre)
        assertEquals("ivanna@example.com", capturado?.correo)
        assertEquals("Soporte U4", capturado?.asunto)
        assertEquals("Prueba de contrato real POST /contact.", capturado?.mensaje)
    }

    @Test
    fun enviarMensaje_cuandoServidorResponde404O401_devuelveFailureSinSimularExito() = runTest {
        val body401 = """{"error":"Token inválido"}""".toResponseBody("application/json".toMediaType())
        val api = object : ContactoApiService {
            override suspend fun enviarMensaje(body: ContactoRequestDto): ContactoResponseDto {
                throw HttpException(Response.error<ContactoResponseDto>(401, body401))
            }
        }
        val repo = RemoteContactoRepository(api, apiCaller)

        val resultado = repo.enviarMensaje(
            SolicitudContacto("Ana", "ana@example.com", "Duda", "Mensaje suficientemente largo."),
        )

        assertTrue(resultado.isFailure)
        assertTrue(resultado.exceptionOrNull() is UnauthorizedException)
    }

    @Test
    fun obtenerCanalesContacto_devuelveLosTresCanalesOficialesConfigurados() {
        val api = object : ContactoApiService {
            override suspend fun enviarMensaje(body: ContactoRequestDto) = ContactoResponseDto()
        }
        val canales = RemoteContactoRepository(api, apiCaller).obtenerCanalesContacto()

        assertEquals("alexperez071130@gmail.com", canales.correoSoporte)
        assertEquals("+529625996018", canales.telefonoSoporte)
        assertEquals("+529681176457", canales.whatsappSoporte)
    }
}
