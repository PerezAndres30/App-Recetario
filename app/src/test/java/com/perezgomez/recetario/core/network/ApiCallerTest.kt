package com.perezgomez.recetario.core.network

import com.perezgomez.recetario.core.domain.error.ForbiddenException
import com.perezgomez.recetario.core.domain.error.UnauthorizedException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class ApiCallerTest {

    private val apiCaller = ApiCaller(Json { ignoreUnknownKeys = true })

    private fun httpException(code: Int, bodyJson: String? = null): HttpException {
        val body = (bodyJson ?: "").toResponseBody("application/json".toMediaType())
        return HttpException(Response.error<String>(code, body))
    }

    @Test
    fun http401_devuelveUnauthorizedExceptionConMensajeApiOPorDefecto() = runTest {
        val conMensaje = apiCaller.call<String> {
            throw httpException(401, """{"error":"Token expirado"}""")
        }
        val err1 = conMensaje.exceptionOrNull()
        assertTrue(err1 is UnauthorizedException)
        assertEquals("Token expirado", err1?.message)

        val porDefecto = apiCaller.call<String> {
            throw httpException(401)
        }
        val err2 = porDefecto.exceptionOrNull()
        assertTrue(err2 is UnauthorizedException)
        assertEquals("Tu sesión expiró. Inicia sesión de nuevo.", err2?.message)
    }

    @Test
    fun http403_devuelveForbiddenExceptionSinCerrarSesion() = runTest {
        val conMensaje = apiCaller.call<String> {
            throw httpException(403, """{"error":"Solo el autor puede editar esta receta."}""")
        }
        val err1 = conMensaje.exceptionOrNull()
        assertTrue(err1 is ForbiddenException)
        assertEquals("Solo el autor puede editar esta receta.", err1?.message)

        val porDefecto = apiCaller.call<String> {
            throw httpException(403)
        }
        val err2 = porDefecto.exceptionOrNull()
        assertTrue(err2 is ForbiddenException)
        assertEquals("No tienes permisos para realizar esta acción.", err2?.message)
    }
}
