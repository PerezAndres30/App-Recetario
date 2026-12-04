package com.perezgomez.recetario.features.recetas.presentation.viewmodels

import androidx.lifecycle.SavedStateHandle
import com.perezgomez.recetario.core.hardware.voz.domain.ComandoVoz
import com.perezgomez.recetario.core.navigation.Rutas
import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.auth.domain.usecases.CerrarSesionUseCase
import com.perezgomez.recetario.features.auth.domain.usecases.ObtenerSesionActualUseCase
import com.perezgomez.recetario.features.follow.domain.usecases.DejarDeSeguirCocineroUseCase
import com.perezgomez.recetario.features.follow.domain.usecases.ObservarEstadoSeguimientoUseCase
import com.perezgomez.recetario.features.follow.domain.usecases.RefrescarEstadoSeguimientoUseCase
import com.perezgomez.recetario.features.follow.domain.usecases.SeguirCocineroUseCase
import com.perezgomez.recetario.features.recetas.domain.entities.Ingrediente
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.features.recetas.domain.tts.EtapaLectura
import com.perezgomez.recetario.features.recetas.domain.usecases.AlternarFavoritoUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.AlternarLikeRecetaUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.EliminarRecetaPropiaUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.ObservarDetalleRecetaUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.RefrescarDetalleRecetaUseCase
import com.perezgomez.recetario.util.FakeAuthRepository
import com.perezgomez.recetario.util.FakeFollowRepository
import com.perezgomez.recetario.util.FakeObservadorConectividad
import com.perezgomez.recetario.util.FakeRecetaRepository
import com.perezgomez.recetario.util.FakeRecetaTtsService
import com.perezgomez.recetario.util.FakeReconocedorVozEngine
import com.perezgomez.recetario.util.FakeVibradorEngine
import com.perezgomez.recetario.util.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetalleHardwareTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var recetaRepository: FakeRecetaRepository
    private lateinit var authRepository: FakeAuthRepository
    private lateinit var followRepository: FakeFollowRepository
    private lateinit var fakeTtsService: FakeRecetaTtsService
    private lateinit var fakeVozEngine: FakeReconocedorVozEngine
    private lateinit var fakeVibradorEngine: FakeVibradorEngine
    private lateinit var conectividad: FakeObservadorConectividad

    private val receta = Receta(
        id = "receta-1",
        titulo = "Sopa de Tortilla",
        descripcion = "Clásica",
        categoria = "comida",
        tiempoMinutos = 1,
        porciones = 2,
        ingredientes = listOf(Ingrediente("Tortilla", "4", "piezas")),
        pasos = listOf("Freír tiras", "Servir con caldo"),
    )

    @Before
    fun setUp() {
        recetaRepository = FakeRecetaRepository().apply { recetas.add(receta) }
        authRepository = FakeAuthRepository(Usuario("user-1", "Chef Ivan", "ivan@test.com"))
        followRepository = FakeFollowRepository()
        fakeTtsService = FakeRecetaTtsService()
        fakeVozEngine = FakeReconocedorVozEngine()
        fakeVibradorEngine = FakeVibradorEngine(disponible = true)
        conectividad = FakeObservadorConectividad(conectadoInicial = true)
    }

    private fun crearViewModel() = DetalleViewModel(
        observarDetalleUseCase = ObservarDetalleRecetaUseCase(recetaRepository),
        refrescarDetalleUseCase = RefrescarDetalleRecetaUseCase(recetaRepository),
        alternarLikeUseCase = AlternarLikeRecetaUseCase(recetaRepository),
        alternarFavoritoUseCase = AlternarFavoritoUseCase(recetaRepository, authRepository),
        eliminarRecetaPropiaUseCase = EliminarRecetaPropiaUseCase(recetaRepository, authRepository),
        observarEstadoSeguimientoUseCase = ObservarEstadoSeguimientoUseCase(followRepository, authRepository),
        refrescarEstadoSeguimientoUseCase = RefrescarEstadoSeguimientoUseCase(followRepository, authRepository),
        seguirCocineroUseCase = SeguirCocineroUseCase(followRepository, authRepository),
        dejarDeSeguirCocineroUseCase = DejarDeSeguirCocineroUseCase(followRepository, authRepository),
        obtenerSesionActualUseCase = ObtenerSesionActualUseCase(authRepository),
        cerrarSesionUseCase = CerrarSesionUseCase(authRepository),
        desasociarDispositivoFcmUseCase = com.perezgomez.recetario.core.notificaciones.domain.fcm.DesasociarDispositivoFcmUseCase(
            com.perezgomez.recetario.util.FakeDispositivoFcmRepository(),
            authRepository,
            com.perezgomez.recetario.util.FakeNotificadorSistema(),
        ),
        observarLecturaRecetaUseCase = com.perezgomez.recetario.core.hardware.tts.domain.usecase.ObservarLecturaRecetaUseCase(fakeTtsService),
        controlarLecturaRecetaUseCase = com.perezgomez.recetario.core.hardware.tts.domain.usecase.ControlarLecturaRecetaUseCase(fakeTtsService),
        observarEstadoVozUseCase = com.perezgomez.recetario.core.hardware.voz.domain.usecase.ObservarEstadoVozUseCase(fakeVozEngine),
        controlarReconocimientoVozUseCase = com.perezgomez.recetario.core.hardware.voz.domain.usecase.ControlarReconocimientoVozUseCase(fakeVozEngine),
        controlarVibracionUseCase = com.perezgomez.recetario.core.hardware.vibracion.domain.usecase.ControlarVibracionUseCase(fakeVibradorEngine),
        observarConectividadUseCase = com.perezgomez.recetario.core.domain.usecase.ObservarConectividadUseCase(conectividad),
        savedStateHandle = SavedStateHandle(mapOf(Rutas.ARG_ID to receta.id)),
    )

    @Test
    fun comandoVozContinuarYRepetir_controlaTts() {
        val viewModel = crearViewModel()
        viewModel.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onReproducirTts()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(EtapaLectura.INTRODUCCION, viewModel.uiState.value.ttsState.etapa)

        fakeVozEngine.simularComando(ComandoVoz.CONTINUAR)
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(EtapaLectura.PASO, viewModel.uiState.value.ttsState.etapa)
        assertEquals(1, viewModel.uiState.value.ttsState.pasoActual)

        fakeVozEngine.simularComando(ComandoVoz.REPETIR)
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.ttsState.pasoActual)
    }

    @Test
    fun permisoVozDenegadoPermanente_activaRequiereAjustes() {
        val viewModel = crearViewModel()
        viewModel.onPermisoVozDenegado(permanente = true)
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(viewModel.uiState.value.vozState.permisoDenegado)
        assertTrue(viewModel.uiState.value.vozState.requiereAjustes)
        assertFalse(viewModel.uiState.value.vozState.escuchando)
    }

    @Test
    fun temporizadorCocina_alFinalizar_emiteVibracionYAvisoVisual() {
        val viewModel = crearViewModel()
        viewModel.iniciarTemporizador(minutos = 1)
        assertTrue(viewModel.uiState.value.temporizadorState.corriendo)

        mainDispatcherRule.testDispatcher.scheduler.advanceTimeBy(61_000L)
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertFalse(viewModel.uiState.value.temporizadorState.corriendo)
        assertTrue(viewModel.uiState.value.temporizadorState.finalizado)
        assertEquals(0, viewModel.uiState.value.temporizadorState.segundosRestantes)
        assertEquals(1, fakeVibradorEngine.vibracionesEmitidas)
    }
}
