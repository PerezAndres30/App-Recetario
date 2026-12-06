package com.perezgomez.recetario.features.auth.presentation.viewmodels

import com.perezgomez.recetario.core.domain.error.AppException
import com.perezgomez.recetario.core.domain.error.UnauthorizedException
import com.perezgomez.recetario.core.domain.usecase.ObservarConectividadUseCase
import com.perezgomez.recetario.core.hardware.tts.domain.usecase.ControlarLecturaRecetaUseCase
import com.perezgomez.recetario.core.navigation.Rutas
import com.perezgomez.recetario.core.notificaciones.domain.InicializarCanalesNotificacionUseCase
import com.perezgomez.recetario.core.notificaciones.domain.fcm.DesasociarDispositivoFcmUseCase
import com.perezgomez.recetario.core.notificaciones.domain.fcm.GestionarDestinoNotificacionUseCase
import com.perezgomez.recetario.core.notificaciones.domain.fcm.NotificacionNavBus
import com.perezgomez.recetario.core.notificaciones.domain.fcm.ObservarEstadoFcmUseCase
import com.perezgomez.recetario.core.notificaciones.domain.fcm.ProcesarInvalidacionFcmPendienteUseCase
import com.perezgomez.recetario.core.notificaciones.domain.fcm.RegistrarDispositivoFcmUseCase
import com.perezgomez.recetario.core.notificaciones.presentation.FcmSesionViewModel
import com.perezgomez.recetario.features.auth.domain.entities.RolUsuario
import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import com.perezgomez.recetario.features.auth.domain.usecases.CerrarSesionUseCase
import com.perezgomez.recetario.features.auth.domain.usecases.IniciarSesionUseCase
import com.perezgomez.recetario.features.auth.domain.usecases.ObtenerSesionActualUseCase
import com.perezgomez.recetario.features.auth.domain.usecases.SincronizarPerfilUseCase
import com.perezgomez.recetario.util.FakeDispositivoFcmRepository
import com.perezgomez.recetario.util.FakeNotificadorSistema
import com.perezgomez.recetario.util.FakeObservadorConectividad
import com.perezgomez.recetario.util.FakeRecetaTtsService
import com.perezgomez.recetario.util.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private class ControllableLoginAuthRepository(
    var usuarioEnExito: Usuario = Usuario("u-chef", "Chef Ana", "ana@example.com", RolUsuario.COCINERO),
    var errorSimulado: Throwable? = null,
    var deferred: CompletableDeferred<Result<Usuario>>? = null,
) : AuthRepository {
    var llamadasLogin = 0
    var ultimoCorreo: String? = null
    var ultimoPassword: String? = null
    private var usuarioActualSesion: Usuario? = null

    override fun haySesion(): Boolean = usuarioActualSesion != null

    override fun usuarioActual(): Usuario? = usuarioActualSesion

    override suspend fun iniciarSesion(correo: String, password: String): Result<Usuario> {
        llamadasLogin++
        ultimoCorreo = correo
        ultimoPassword = password
        deferred?.let { espera ->
            val res = espera.await()
            res.onSuccess { usuarioActualSesion = it }
            return res
        }
        errorSimulado?.let { return Result.failure(it) }
        usuarioActualSesion = usuarioEnExito
        return Result.success(usuarioEnExito)
    }

    override suspend fun registrar(
        nombre: String,
        correo: String,
        password: String,
        rol: RolUsuario,
    ): Result<Usuario> = Result.success(usuarioEnExito)

    override suspend fun sincronizarPerfil(): Result<Usuario> =
        usuarioActualSesion?.let { Result.success(it) } ?: Result.failure(UnauthorizedException("Sin sesión"))

    override fun cerrarSesion() {
        usuarioActualSesion = null
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun crearSesionViewModel(auth: AuthRepository): FcmSesionViewModel {
        val fcm = FakeDispositivoFcmRepository()
        val notificador = FakeNotificadorSistema()
        return FcmSesionViewModel(
            registrarDispositivoFcmUseCase = RegistrarDispositivoFcmUseCase(fcm, auth),
            desasociarDispositivoFcmUseCase = DesasociarDispositivoFcmUseCase(fcm, auth, notificador),
            procesarInvalidacionFcmPendienteUseCase = ProcesarInvalidacionFcmPendienteUseCase(fcm),
            sincronizarPerfilUseCase = SincronizarPerfilUseCase(auth),
            obtenerSesionActualUseCase = ObtenerSesionActualUseCase(auth),
            cerrarSesionUseCase = CerrarSesionUseCase(auth),
            inicializarCanalesNotificacionUseCase = InicializarCanalesNotificacionUseCase(notificador),
            gestionarDestinoNotificacionUseCase = GestionarDestinoNotificacionUseCase(NotificacionNavBus()),
            observarConectividadUseCase = ObservarConectividadUseCase(FakeObservadorConectividad()),
            controlarLecturaRecetaUseCase = ControlarLecturaRecetaUseCase(FakeRecetaTtsService()),
            observarEstadoFcmUseCase = ObservarEstadoFcmUseCase(fcm),
        )
    }

    @Test
    fun validacionesDeCampos_rechazaVaciosYCorreoInvalido_yLimpiaAlEditar() {
        val auth = ControllableLoginAuthRepository()
        val vm = LoginViewModel(IniciarSesionUseCase(auth))

        // Campos vacíos -> no invoca repositorio
        vm.onIniciarSesion()
        assertNotNull(vm.uiState.value.correoError)
        assertNotNull(vm.uiState.value.passwordError)
        assertEquals(0, auth.llamadasLogin)

        // Correo con formato inválido
        vm.onCorreoChange("correo-sin-arroba")
        vm.onPasswordChange("ClaveSegura123")
        assertNull(vm.uiState.value.correoError)
        assertNull(vm.uiState.value.passwordError)

        vm.onIniciarSesion()
        assertEquals("Escribe un correo válido", vm.uiState.value.correoError)
        assertNull(vm.uiState.value.passwordError)
        assertEquals(0, auth.llamadasLogin)
    }

    @Test
    fun inicioDeSesionExitoso_cocineroYExplorador_actualizanEstadoYDestinoDeNavegacion() = runTest {
        // 1) Rol COCINERO -> autenticado = true y destino HOME (Mis recetas)
        val authCocinero = ControllableLoginAuthRepository(
            usuarioEnExito = Usuario("u-chef", "Chef Sofía", "sofia@example.com", RolUsuario.COCINERO),
        )
        val vmCocinero = LoginViewModel(IniciarSesionUseCase(authCocinero))
        val sesionCocinero = crearSesionViewModel(authCocinero)

        vmCocinero.onCorreoChange("  sofia@example.com  ")
        vmCocinero.onPasswordChange("ClaveSegura123")
        vmCocinero.onIniciarSesion()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(vmCocinero.uiState.value.autenticado)
        assertFalse(vmCocinero.uiState.value.cargando)
        assertNull(vmCocinero.uiState.value.error)
        assertEquals("sofia@example.com", authCocinero.ultimoCorreo)
        assertEquals(Rutas.HOME, sesionCocinero.resolverDestinoTrasAutenticacion())

        // 2) Rol EXPLORADOR -> autenticado = true y destino EXPLORAR
        val authExplorador = ControllableLoginAuthRepository(
            usuarioEnExito = Usuario("u-exp", "Luis Explorador", "luis@example.com", RolUsuario.EXPLORADOR),
        )
        val vmExplorador = LoginViewModel(IniciarSesionUseCase(authExplorador))
        val sesionExplorador = crearSesionViewModel(authExplorador)

        vmExplorador.onCorreoChange("luis@example.com")
        vmExplorador.onPasswordChange("ClaveSegura123")
        vmExplorador.onIniciarSesion()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(vmExplorador.uiState.value.autenticado)
        assertFalse(vmExplorador.uiState.value.cargando)
        assertEquals(Rutas.EXPLORAR, sesionExplorador.resolverDestinoTrasAutenticacion())
    }

    @Test
    fun credencialesIncorrectas_muestraErrorYNoAutentica() = runTest {
        val auth = ControllableLoginAuthRepository(
            errorSimulado = UnauthorizedException("Correo o contraseña incorrectos."),
        )
        val vm = LoginViewModel(IniciarSesionUseCase(auth))

        vm.onCorreoChange("ana@example.com")
        vm.onPasswordChange("Incorrecta123")
        vm.onIniciarSesion()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertFalse(vm.uiState.value.autenticado)
        assertFalse(vm.uiState.value.cargando)
        assertEquals("Correo o contraseña incorrectos.", vm.uiState.value.error)
    }

    @Test
    fun errorDeRedYErrorDeServidor_exponenMensajesSinRomperEstado() = runTest {
        // Error de red
        val authRed = ControllableLoginAuthRepository(
            errorSimulado = AppException("Sin conexión a internet. Revisa tu red e inténtalo de nuevo."),
        )
        val vmRed = LoginViewModel(IniciarSesionUseCase(authRed))
        vmRed.onCorreoChange("ana@example.com")
        vmRed.onPasswordChange("ClaveSegura123")
        vmRed.onIniciarSesion()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertFalse(vmRed.uiState.value.autenticado)
        assertFalse(vmRed.uiState.value.cargando)
        assertTrue(vmRed.uiState.value.error!!.contains("Sin conexión"))

        // Error 500 del servidor
        val auth500 = ControllableLoginAuthRepository(
            errorSimulado = AppException("Error del servidor. Inténtalo más tarde."),
        )
        val vm500 = LoginViewModel(IniciarSesionUseCase(auth500))
        vm500.onCorreoChange("ana@example.com")
        vm500.onPasswordChange("ClaveSegura123")
        vm500.onIniciarSesion()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertFalse(vm500.uiState.value.autenticado)
        assertEquals("Error del servidor. Inténtalo más tarde.", vm500.uiState.value.error)
    }

    @Test
    fun estadoDeCarga_evitaDobleEnvioYRestableceAlFinalizar() = runTest {
        val espera = CompletableDeferred<Result<Usuario>>()
        val usuario = Usuario("u-1", "Chef Ana", "ana@example.com", RolUsuario.COCINERO)
        val auth = ControllableLoginAuthRepository(usuarioEnExito = usuario, deferred = espera)
        val vm = LoginViewModel(IniciarSesionUseCase(auth))

        vm.onCorreoChange("ana@example.com")
        vm.onPasswordChange("ClaveSegura123")
        vm.onIniciarSesion()
        mainDispatcherRule.testDispatcher.scheduler.runCurrent()

        assertTrue(vm.uiState.value.cargando)
        assertFalse(vm.uiState.value.autenticado)

        // Segundo clic mientras carga debe ignorarse
        vm.onIniciarSesion()
        mainDispatcherRule.testDispatcher.scheduler.runCurrent()
        assertEquals(1, auth.llamadasLogin)

        espera.complete(Result.success(usuario))
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertFalse(vm.uiState.value.cargando)
        assertTrue(vm.uiState.value.autenticado)
    }
}
