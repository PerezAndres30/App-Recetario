package com.perezgomez.recetario.core.hardware

import com.perezgomez.recetario.core.domain.usecase.ObservarConectividadUseCase
import com.perezgomez.recetario.core.hardware.tts.domain.usecase.ControlarLecturaRecetaUseCase
import com.perezgomez.recetario.core.hardware.tts.domain.usecase.ObservarLecturaRecetaUseCase
import com.perezgomez.recetario.core.hardware.vibracion.domain.usecase.ControlarVibracionUseCase
import com.perezgomez.recetario.core.hardware.voz.domain.ComandoVoz
import com.perezgomez.recetario.core.hardware.voz.domain.EstadoVoz
import com.perezgomez.recetario.core.hardware.voz.domain.usecase.ControlarReconocimientoVozUseCase
import com.perezgomez.recetario.core.hardware.voz.domain.usecase.ObservarEstadoVozUseCase
import com.perezgomez.recetario.core.navigation.Rutas
import com.perezgomez.recetario.core.notificaciones.domain.InicializarCanalesNotificacionUseCase
import com.perezgomez.recetario.core.notificaciones.domain.ProgramadorNotificacionesPeriodicas
import com.perezgomez.recetario.core.notificaciones.domain.ProgramarNotificacionesUseCase
import com.perezgomez.recetario.core.notificaciones.domain.fcm.DesasociarDispositivoFcmUseCase
import com.perezgomez.recetario.core.notificaciones.domain.fcm.DestinoNotificacion
import com.perezgomez.recetario.core.notificaciones.domain.fcm.GestionarDestinoNotificacionUseCase
import com.perezgomez.recetario.core.notificaciones.domain.fcm.NotificacionNavBus
import com.perezgomez.recetario.core.notificaciones.domain.fcm.ObservarEstadoFcmUseCase
import com.perezgomez.recetario.core.notificaciones.domain.fcm.ProcesarInvalidacionFcmPendienteUseCase
import com.perezgomez.recetario.core.notificaciones.domain.fcm.RegistrarDispositivoFcmUseCase
import com.perezgomez.recetario.core.notificaciones.presentation.FcmSesionViewModel
import com.perezgomez.recetario.features.auth.domain.entities.RolUsuario
import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.auth.domain.usecases.CerrarSesionUseCase
import com.perezgomez.recetario.features.auth.domain.usecases.ObtenerSesionActualUseCase
import com.perezgomez.recetario.features.auth.domain.usecases.SincronizarPerfilUseCase
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.features.recetas.domain.tts.EtapaLectura
import com.perezgomez.recetario.features.recetas.presentation.screens.toUiState
import com.perezgomez.recetario.util.FakeAuthRepository
import com.perezgomez.recetario.util.FakeDispositivoFcmRepository
import com.perezgomez.recetario.util.FakeNotificadorSistema
import com.perezgomez.recetario.util.FakeObservadorConectividad
import com.perezgomez.recetario.util.FakeRecetaTtsService
import com.perezgomez.recetario.util.FakeReconocedorVozEngine
import com.perezgomez.recetario.util.FakeVibradorEngine
import com.perezgomez.recetario.util.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HardwareAndArchitectureUseCasesTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun casosDeUsoTts_controlanLecturaYObservanEstadoYLiberan() {
        val tts = FakeRecetaTtsService()
        val observar = ObservarLecturaRecetaUseCase(tts)
        val controlar = ControlarLecturaRecetaUseCase(tts)
        val receta = Receta(
            id = "r1",
            titulo = "Pozole",
            categoria = "comida",
            tiempoMinutos = 60,
            porciones = 4,
            ingredientes = emptyList(),
            pasos = listOf("Cocer maíz", "Servir caliente"),
        )

        controlar.reproducir(receta)
        assertEquals(EtapaLectura.INTRODUCCION, observar().value.etapa)
        controlar.continuar()
        assertEquals(1, observar().value.pasoActual)
        controlar.repetir()
        assertEquals(1, tts.llamadasRepetir)
        controlar.detener()
        assertFalse(observar().value.estaReproduciendo)
        controlar.liberar()
        assertEquals(1, tts.llamadasLiberar)
    }

    @Test
    fun casosDeUsoVoz_gestionanEscuchaPermisosMapeoUiYLiberacion() {
        val voz = FakeReconocedorVozEngine(disponibleInicial = true)
        val observar = ObservarEstadoVozUseCase(voz)
        val controlar = ControlarReconocimientoVozUseCase(voz)
        var comandoRecibido: ComandoVoz? = null

        assertTrue(controlar.esDisponible())
        controlar.registrarListener { comandoRecibido = it }
        controlar.iniciarEscucha()
        assertTrue(observar().value.escuchando)

        voz.simularComando(ComandoVoz.CONTINUAR)
        assertEquals(ComandoVoz.CONTINUAR, comandoRecibido)

        controlar.registrarPermisoDenegado(permanente = true)
        val ui = observar().value.toUiState()
        assertTrue(ui.permisoDenegado)
        assertTrue(ui.requiereAjustes)

        controlar.limpiarError()
        assertNull(observar().value.error)

        controlar.liberar()
        assertTrue(voz.liberado)
        assertEquals(EstadoVoz(disponible = true, permisoDenegado = true, requiereAjustes = true).toUiState().requiereAjustes, true)
    }

    @Test
    fun casosDeUsoVibracionYConectividadYNotificaciones_deleganEnAbstraccionesDeDominio() = runTest {
        val vibrador = FakeVibradorEngine(disponible = true)
        val controlarVibracion = ControlarVibracionUseCase(vibrador)
        assertTrue(controlarVibracion.tieneVibrador())
        controlarVibracion.vibrarAlertaTemporizador()
        assertEquals(1, vibrador.vibracionesEmitidas)
        controlarVibracion.cancelar()
        assertTrue(vibrador.cancelado)

        val red = FakeObservadorConectividad(conectadoInicial = false)
        val observarRed = ObservarConectividadUseCase(red)
        var reconexiones = 0
        val job = launch {
            observarRed.reconexion.first()
            reconexiones++
        }
        advanceUntilIdle()
        assertFalse(observarRed.estaConectado.value)
        red.establecerConectividad(true)
        advanceUntilIdle()
        assertTrue(observarRed.estaConectado.value)
        assertEquals(1, reconexiones)
        job.cancel()

        var programado = false
        val programarUseCase = ProgramarNotificacionesUseCase(
            object : ProgramadorNotificacionesPeriodicas {
                override fun programar() { programado = true }
            },
        )
        programarUseCase()
        assertTrue(programado)

        val bus = NotificacionNavBus()
        val gestionarDestino = GestionarDestinoNotificacionUseCase(bus)
        assertTrue(gestionarDestino.publicarDesdeExtras("rec-9", "NUEVA_RECETA"))
        assertEquals(DestinoNotificacion.DetalleReceta("rec-9"), gestionarDestino.destinoPendiente.value)
        gestionarDestino.consumir(DestinoNotificacion.DetalleReceta("rec-9"))
        assertNull(gestionarDestino.destinoPendiente.value)
    }

    @Test
    fun fcmSesionViewModel_resuelveNavegacionInicialPorRolYLiberaTtsSinAuthRepositoryEnUi() {
        val tts = FakeRecetaTtsService()
        val fcm = FakeDispositivoFcmRepository()
        val notificador = FakeNotificadorSistema()

        fun crearVm(usuario: Usuario?): FcmSesionViewModel {
            val auth = FakeAuthRepository(usuario)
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
                controlarLecturaRecetaUseCase = ControlarLecturaRecetaUseCase(tts),
                observarEstadoFcmUseCase = ObservarEstadoFcmUseCase(fcm),
            )
        }

        assertEquals(Rutas.BIENVENIDA, crearVm(null).resolverDestinoInicial())
        assertEquals(
            Rutas.EXPLORAR,
            crearVm(Usuario("u-e", "Luis", "l@test.com", RolUsuario.EXPLORADOR)).resolverDestinoInicial(),
        )
        val vmCocinero = crearVm(Usuario("u-c", "Ana", "a@test.com", RolUsuario.COCINERO))
        assertEquals(Rutas.HOME, vmCocinero.resolverDestinoInicial())

        vmCocinero.liberarRecursosTts()
        assertEquals(1, tts.llamadasLiberar)
    }
}
