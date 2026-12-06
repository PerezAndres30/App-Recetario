package com.perezgomez.recetario.features.contacto.presentation.viewmodels

import com.perezgomez.recetario.core.domain.error.AppException
import com.perezgomez.recetario.features.auth.domain.entities.RolUsuario
import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.auth.domain.usecases.ObtenerSesionActualUseCase
import com.perezgomez.recetario.features.contacto.data.repositories.RemoteContactoRepository
import com.perezgomez.recetario.features.contacto.domain.entities.AccionIntentContacto
import com.perezgomez.recetario.features.contacto.domain.entities.CanalContactoDirecto
import com.perezgomez.recetario.features.contacto.domain.entities.CanalesContacto
import com.perezgomez.recetario.features.contacto.domain.entities.SolicitudContacto
import com.perezgomez.recetario.features.contacto.domain.repositories.ContactoRepository
import com.perezgomez.recetario.features.contacto.domain.usecases.EnviarMensajeContactoUseCase
import com.perezgomez.recetario.features.contacto.domain.usecases.ObtenerCanalesContactoUseCase
import com.perezgomez.recetario.features.contacto.domain.usecases.PrepararAccionContactoDirectoUseCase
import com.perezgomez.recetario.features.contacto.domain.usecases.ValidarFormularioContactoUseCase
import com.perezgomez.recetario.util.FakeAuthRepository
import com.perezgomez.recetario.util.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ContactoViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun fakeContactoSinCanales(): ContactoRepository = object : ContactoRepository {
        override fun obtenerCanalesContacto(): CanalesContacto = CanalesContacto(null, null, null)
        override suspend fun enviarMensaje(solicitud: SolicitudContacto): Result<Unit> =
            Result.failure(AppException("El servicio de contacto está pendiente de despliegue en el servidor."))
    }

    private fun crearViewModel(
        usuario: Usuario? = null,
        repo: ContactoRepository = fakeContactoSinCanales(),
    ): ContactoViewModel {
        val validador = ValidarFormularioContactoUseCase()
        return ContactoViewModel(
            obtenerSesionActualUseCase = ObtenerSesionActualUseCase(FakeAuthRepository(usuario)),
            obtenerCanalesContactoUseCase = ObtenerCanalesContactoUseCase(repo),
            validarFormularioContactoUseCase = validador,
            enviarMensajeContactoUseCase = EnviarMensajeContactoUseCase(validador, repo),
            prepararAccionContactoDirectoUseCase = PrepararAccionContactoDirectoUseCase(repo),
        )
    }

    @Test
    fun visitante_iniciaConCamposVaciosYCanalesPendientes() {
        val vm = crearViewModel(usuario = null)
        val state = vm.uiState.value

        assertFalse(state.estaAutenticado)
        assertNull(state.rolUsuario)
        assertEquals("", state.nombre)
        assertEquals("", state.correo)
        assertNull(state.correoSoporte)
        assertNull(state.telefonoSoporte)
        assertNull(state.whatsappSoporte)
    }

    @Test
    fun cocineroYExploradorAutenticados_precarganDatosYReflejanSuRolExacto() {
        val vmCoc = crearViewModel(usuario = Usuario("u-1", "Chef Sofía", "sofia@example.com", RolUsuario.COCINERO))
        val stateCoc = vmCoc.uiState.value
        assertTrue(stateCoc.estaAutenticado)
        assertEquals(RolUsuario.COCINERO, stateCoc.rolUsuario)
        assertEquals("Chef Sofía", stateCoc.nombre)
        assertEquals("sofia@example.com", stateCoc.correo)

        val vmExp = crearViewModel(usuario = Usuario("u-2", "Explorador Luis", "luis@example.com", RolUsuario.EXPLORADOR))
        val stateExp = vmExp.uiState.value
        assertTrue(stateExp.estaAutenticado)
        assertEquals(RolUsuario.EXPLORADOR, stateExp.rolUsuario)
        assertEquals("Explorador Luis", stateExp.nombre)
    }

    @Test
    fun onEnviar_conCamposInvalidos_muestraErroresYAlEditarSeLimpian() {
        val vm = crearViewModel()

        vm.onEnviar()
        assertTrue(vm.uiState.value.errores.hayErrores())
        assertNotNull(vm.uiState.value.errores.nombre)

        vm.onNombreChange("Carlos")
        assertNull(vm.uiState.value.errores.nombre)
    }

    @Test
    fun onEnviar_conPendingRemoteRepository_informaPendienteSinSimularExito() = runTest {
        val vm = crearViewModel()
        vm.onNombreChange("Carlos Gómez")
        vm.onCorreoChange("carlos@example.com")
        vm.onAsuntoChange("Sugerencia")
        vm.onMensajeChange("Excelente aplicación de recetas, me gustaría sugerir filtros.")

        vm.onEnviar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.enviando)
        assertTrue(state.esErrorAviso)
        assertNotNull(state.avisoFormulario)
        assertTrue(state.avisoFormulario!!.contains("pendiente"))
    }

    @Test
    fun canalDirecto_pendiente_muestraSnackbarYSinIntent() {
        val vm = crearViewModel()

        vm.onCanalDirectoClick(CanalContactoDirecto.WHATSAPP)

        val state = vm.uiState.value
        assertNull(state.accionIntentPendiente)
        assertNotNull(state.mensajeSnackbar)
        assertTrue(state.mensajeSnackbar!!.contains("WhatsApp"))
    }

    @Test
    fun canalDirecto_configurado_disponibleParaVisitanteExploradorYCocinero_yManejaErrorSinApp() {
        val repoOficial = object : ContactoRepository {
            override fun obtenerCanalesContacto() = RemoteContactoRepository.CANALES_OFICIALES
            override suspend fun enviarMensaje(solicitud: SolicitudContacto) = Result.success(Unit)
        }
        val usuarios = listOf(
            null,
            Usuario("u-exp", "Explorador Luis", "luis@example.com", RolUsuario.EXPLORADOR),
            Usuario("u-coc", "Chef Sofía", "sofia@example.com", RolUsuario.COCINERO),
        )

        usuarios.forEach { usuario ->
            val vm = crearViewModel(usuario = usuario, repo = repoOficial)
            val inicial = vm.uiState.value
            assertEquals("alexperez071130@gmail.com", inicial.correoSoporte)
            assertEquals("+529625996018", inicial.telefonoSoporte)
            assertEquals("+529681176457", inicial.whatsappSoporte)

            vm.onAsuntoChange("Ayuda")
            vm.onMensajeChange("Necesito soporte con una receta.")

            vm.onCanalDirectoClick(CanalContactoDirecto.CORREO)
            val correo = vm.uiState.value.accionIntentPendiente as AccionIntentContacto.Correo
            assertEquals("alexperez071130@gmail.com", correo.destinatario)
            vm.onAccionIntentConsumida()
            assertNull(vm.uiState.value.accionIntentPendiente)

            vm.onCanalDirectoClick(CanalContactoDirecto.TELEFONO)
            val tel = vm.uiState.value.accionIntentPendiente as AccionIntentContacto.Telefono
            assertEquals("+529625996018", tel.numero)
            vm.onAccionIntentConsumida()

            vm.onCanalDirectoClick(CanalContactoDirecto.WHATSAPP)
            val wa = vm.uiState.value.accionIntentPendiente as AccionIntentContacto.WhatsApp
            assertEquals("529681176457", wa.numeroE164SinMas)
            vm.onAccionIntentConsumida()

            // Simula ausencia de app compatible al lanzar el Intent
            vm.onErrorAlAbrirCanal("No se encontró una aplicación de correo electrónico en este dispositivo.")
            assertNull(vm.uiState.value.accionIntentPendiente)
            assertEquals(
                "No se encontró una aplicación de correo electrónico en este dispositivo.",
                vm.uiState.value.mensajeSnackbar,
            )
            vm.onMensajeSnackbarMostrado()
            assertNull(vm.uiState.value.mensajeSnackbar)
        }
    }
}
