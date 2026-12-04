package com.perezgomez.recetario.features.contacto.domain.usecases

import com.perezgomez.recetario.core.domain.error.AppException
import com.perezgomez.recetario.features.contacto.data.repositories.RemoteContactoRepository
import com.perezgomez.recetario.features.contacto.domain.entities.AccionIntentContacto
import com.perezgomez.recetario.features.contacto.domain.entities.CanalContactoDirecto
import com.perezgomez.recetario.features.contacto.domain.entities.CanalesContacto
import com.perezgomez.recetario.features.contacto.domain.entities.SolicitudContacto
import com.perezgomez.recetario.features.contacto.domain.repositories.ContactoRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeContactoRepository(
    var canales: CanalesContacto = CanalesContacto(),
    var resultadoEnvio: Result<Unit> = Result.success(Unit),
) : ContactoRepository {
    val solicitudesRecibidas = mutableListOf<SolicitudContacto>()

    override fun obtenerCanalesContacto(): CanalesContacto = canales

    override suspend fun enviarMensaje(solicitud: SolicitudContacto): Result<Unit> {
        solicitudesRecibidas.add(solicitud)
        return resultadoEnvio
    }
}

class ContactoUseCasesTest {

    private val validador = ValidarFormularioContactoUseCase()

    @Test
    fun validarFormulario_camposVacios_reportaTodosLosErrores() {
        val errores = validador(nombre = "", correo = "", asunto = "", mensaje = "")

        assertTrue(errores.hayErrores())
        assertNotNull(errores.nombre)
        assertNotNull(errores.correo)
        assertNotNull(errores.asunto)
        assertNotNull(errores.mensaje)
    }

    @Test
    fun validarFormulario_correoInvalidoYTextosCortos_reportaErroresEspecificos() {
        val errores = validador(
            nombre = "A",
            correo = "correo-sin-arroba",
            asunto = "Hi",
            mensaje = "Corto",
        )

        assertTrue(errores.hayErrores())
        assertTrue(errores.nombre!!.contains("al menos 2"))
        assertEquals("Escribe un correo válido", errores.correo)
        assertTrue(errores.asunto!!.contains("al menos 3"))
        assertTrue(errores.mensaje!!.contains("al menos 10"))
    }

    @Test
    fun validarFormulario_datosValidos_noReportaErrores() {
        val errores = validador(
            nombre = "Ana Pérez",
            correo = "ana@example.com",
            asunto = "Consulta sobre recetas",
            mensaje = "Me gustaría sugerir una nueva categoría de cocina tradicional.",
        )

        assertFalse(errores.hayErrores())
        assertNull(errores.nombre)
        assertNull(errores.correo)
        assertNull(errores.asunto)
        assertNull(errores.mensaje)
    }

    @Test
    fun enviarMensaje_cuandoServidorNoDisponible_propagaFalloSinSimularExito() = runTest {
        val repoFallo = FakeContactoRepository(
            resultadoEnvio = Result.failure(AppException("Servicio de contacto pendiente de despliegue.")),
        )
        val useCase = EnviarMensajeContactoUseCase(validador, repoFallo)

        val resultado = useCase(
            SolicitudContacto(
                nombre = "Ana Pérez",
                correo = "ana@example.com",
                asunto = "Duda técnica",
                mensaje = "Quisiera reportar una mejora en la vista de detalles.",
            ),
        )

        assertTrue(resultado.isFailure)
        assertTrue(resultado.exceptionOrNull()?.message?.contains("pendiente") == true)
    }

    @Test
    fun enviarMensaje_conDatosInvalidos_noInvocaRepositorio() = runTest {
        val repo = FakeContactoRepository()
        val useCase = EnviarMensajeContactoUseCase(validador, repo)

        val resultado = useCase(SolicitudContacto("", "invalido", "", ""))

        assertTrue(resultado.isFailure)
        assertTrue(repo.solicitudesRecibidas.isEmpty())
    }

    @Test
    fun enviarMensaje_conRepoRemotoExitoso_enviaCamposLimpios() = runTest {
        val repo = FakeContactoRepository()
        val useCase = EnviarMensajeContactoUseCase(validador, repo)

        val resultado = useCase(
            SolicitudContacto(
                nombre = "  Ana Pérez  ",
                correo = "  ana@example.com  ",
                asunto = "  Soporte  ",
                mensaje = "  Este es un mensaje suficientemente largo y válido.  ",
            ),
        )

        assertTrue(resultado.isSuccess)
        assertEquals(1, repo.solicitudesRecibidas.size)
        assertEquals("Ana Pérez", repo.solicitudesRecibidas[0].nombre)
        assertEquals("ana@example.com", repo.solicitudesRecibidas[0].correo)
    }

    @Test
    fun prepararAccionDirecta_sinDatosOficiales_fallaSinInventarDestinos() {
        val useCase = PrepararAccionContactoDirectoUseCase(
            FakeContactoRepository(canales = CanalesContacto(null, null, null)),
        )

        assertTrue(useCase(CanalContactoDirecto.CORREO).isFailure)
        assertTrue(useCase(CanalContactoDirecto.TELEFONO).isFailure)
        assertTrue(useCase(CanalContactoDirecto.WHATSAPP).isFailure)
    }

    @Test
    fun prepararAccionDirecta_conCanalesConfigurados_construyeAccionesParaLosTresCanales() {
        val repo = FakeContactoRepository(canales = RemoteContactoRepository.CANALES_OFICIALES)
        val useCase = PrepararAccionContactoDirectoUseCase(repo)

        val correo = useCase(CanalContactoDirecto.CORREO, "Ayuda", "Detalle").getOrThrow()
        assertEquals(
            AccionIntentContacto.Correo("alexperez071130@gmail.com", "Ayuda", "Detalle"),
            correo,
        )

        val telefono = useCase(CanalContactoDirecto.TELEFONO).getOrThrow()
        assertEquals(AccionIntentContacto.Telefono("+529625996018"), telefono)

        val whatsapp = useCase(CanalContactoDirecto.WHATSAPP, "Duda", "Hola").getOrThrow()
        assertEquals(
            AccionIntentContacto.WhatsApp("529681176457", "Duda: Hola"),
            whatsapp,
        )
    }
}
