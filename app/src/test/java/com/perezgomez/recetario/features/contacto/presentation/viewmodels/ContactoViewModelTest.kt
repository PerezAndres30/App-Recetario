package com.perezgomez.recetario.features.contacto.presentation.viewmodels

import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.auth.domain.usecases.ObtenerSesionActualUseCase
import com.perezgomez.recetario.features.contacto.data.repositories.PendingRemoteContactoRepository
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

    private fun crearViewModel(
        usuario: Usuario? = null,
        repo: ContactoRepository = PendingRemoteContactoRepository(),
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
        assertEquals("", state.nombre)
        assertEquals("", state.correo)
        assertNull(state.correoSoporte)
        assertNull(state.telefonoSoporte)
        assertNull(state.whatsappSoporte)
    }

    @Test
    fun cocineroAutenticado_precargaNombreYCorreo() {
        val vm = crearViewModel(usuario = Usuario("u-1", "Chef Sofía", "sofia@example.com"))
        val state = vm.uiState.value

        assertTrue(state.estaAutenticado)
        assertEquals("Chef Sofía", state.nombre)
        assertEquals("sofia@example.com", state.correo)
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
    fun canalDirecto_configurado_emiteAccionIntentYPermiteConsumirla() {
        val repoConDatos = object : ContactoRepository {
            override fun obtenerCanalesContacto() = CanalesContacto(
                correoSoporte = "soporte@ejemplo.org",
                telefonoSoporte = "+52 961 111 2222",
                whatsappSoporte = "+52 961 111 2222",
            )

            override suspend fun enviarMensaje(solicitud: SolicitudContacto) = Result.success(Unit)
        }
        val vm = crearViewModel(repo = repoConDatos)
        vm.onAsuntoChange("Ayuda")
        vm.onMensajeChange("Necesito soporte con una receta.")

        vm.onCanalDirectoClick(CanalContactoDirecto.CORREO)
        assertTrue(vm.uiState.value.accionIntentPendiente is AccionIntentContacto.Correo)
        vm.onAccionIntentConsumida()
        assertNull(vm.uiState.value.accionIntentPendiente)

        vm.onCanalDirectoClick(CanalContactoDirecto.TELEFONO)
        assertTrue(vm.uiState.value.accionIntentPendiente is AccionIntentContacto.Telefono)
        vm.onAccionIntentConsumida()

        vm.onCanalDirectoClick(CanalContactoDirecto.WHATSAPP)
        assertTrue(vm.uiState.value.accionIntentPendiente is AccionIntentContacto.WhatsApp)
    }
}
