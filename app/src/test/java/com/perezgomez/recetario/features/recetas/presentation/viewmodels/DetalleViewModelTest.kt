package com.perezgomez.recetario.features.recetas.presentation.viewmodels

import androidx.lifecycle.SavedStateHandle
import com.perezgomez.recetario.core.navigation.Rutas
import com.perezgomez.recetario.features.auth.domain.entities.RolUsuario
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
import com.perezgomez.recetario.features.recetas.presentation.screens.DetalleContenido
import com.perezgomez.recetario.util.FakeAuthRepository
import com.perezgomez.recetario.util.FakeFollowRepository
import com.perezgomez.recetario.util.FakeObservadorConectividad
import com.perezgomez.recetario.util.FakeRecetaRepository
import com.perezgomez.recetario.util.FakeRecetaTtsService
import com.perezgomez.recetario.util.FakeReconocedorVozEngine
import com.perezgomez.recetario.util.FakeVibradorEngine
import com.perezgomez.recetario.util.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetalleViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var recetaRepository: FakeRecetaRepository
    private lateinit var authRepository: FakeAuthRepository
    private lateinit var followRepository: FakeFollowRepository
    private lateinit var fakeTtsService: FakeRecetaTtsService
    private lateinit var fakeVozEngine: FakeReconocedorVozEngine
    private lateinit var fakeVibradorEngine: FakeVibradorEngine
    private lateinit var conectividad: FakeObservadorConectividad

    private val recetaGlobal = Receta(
        id = "receta-global-100",
        titulo = "Mole Poblano Global",
        descripcion = "Tradicional de la comunidad",
        categoria = "comida",
        tiempoMinutos = 90,
        porciones = 6,
        ingredientes = listOf(Ingrediente("Pollo", "1", "kg")),
        pasos = listOf("Cocer el pollo", "Preparar la pasta de mole"),
        autorId = "chef-sofia",
        autorNombre = "Chef Sofía",
    )

    private val recetaPropia = Receta(
        id = "receta-propia-200",
        titulo = "Tacos Propios",
        descripcion = "Creados por mí",
        categoria = "comida",
        tiempoMinutos = 20,
        porciones = 2,
        ingredientes = emptyList(),
        pasos = emptyList(),
        esPropia = true,
        autorId = "user-1",
        autorNombre = "Chef Ivan",
    )

    @Before
    fun setUp() {
        recetaRepository = FakeRecetaRepository()
        authRepository = FakeAuthRepository(Usuario("user-1", "Chef Ivan", "ivan@test.com"))
        followRepository = FakeFollowRepository()
        fakeTtsService = FakeRecetaTtsService()
        fakeVozEngine = FakeReconocedorVozEngine()
        fakeVibradorEngine = FakeVibradorEngine()
        conectividad = FakeObservadorConectividad(conectadoInicial = true)
        recetaRepository.recetas.add(recetaGlobal)
        recetaRepository.recetas.add(recetaPropia)
    }

    private fun crearViewModel(
        recetaId: String,
        auth: FakeAuthRepository = authRepository,
        red: FakeObservadorConectividad = conectividad,
        follow: FakeFollowRepository = followRepository,
        fcm: com.perezgomez.recetario.util.FakeDispositivoFcmRepository = com.perezgomez.recetario.util.FakeDispositivoFcmRepository(),
    ) = DetalleViewModel(
        observarDetalleUseCase = ObservarDetalleRecetaUseCase(recetaRepository),
        refrescarDetalleUseCase = RefrescarDetalleRecetaUseCase(recetaRepository),
        alternarLikeUseCase = AlternarLikeRecetaUseCase(recetaRepository),
        alternarFavoritoUseCase = AlternarFavoritoUseCase(recetaRepository, auth),
        eliminarRecetaPropiaUseCase = EliminarRecetaPropiaUseCase(recetaRepository, auth),
        observarEstadoSeguimientoUseCase = ObservarEstadoSeguimientoUseCase(follow, auth),
        refrescarEstadoSeguimientoUseCase = RefrescarEstadoSeguimientoUseCase(follow, auth),
        seguirCocineroUseCase = SeguirCocineroUseCase(follow, auth),
        dejarDeSeguirCocineroUseCase = DejarDeSeguirCocineroUseCase(follow, auth),
        obtenerSesionActualUseCase = ObtenerSesionActualUseCase(auth),
        cerrarSesionUseCase = CerrarSesionUseCase(auth),
        desasociarDispositivoFcmUseCase = com.perezgomez.recetario.core.notificaciones.domain.fcm.DesasociarDispositivoFcmUseCase(
            fcm,
            auth,
            com.perezgomez.recetario.util.FakeNotificadorSistema(),
        ),
        observarLecturaRecetaUseCase = com.perezgomez.recetario.core.hardware.tts.domain.usecase.ObservarLecturaRecetaUseCase(fakeTtsService),
        controlarLecturaRecetaUseCase = com.perezgomez.recetario.core.hardware.tts.domain.usecase.ControlarLecturaRecetaUseCase(fakeTtsService),
        observarEstadoVozUseCase = com.perezgomez.recetario.core.hardware.voz.domain.usecase.ObservarEstadoVozUseCase(fakeVozEngine),
        controlarReconocimientoVozUseCase = com.perezgomez.recetario.core.hardware.voz.domain.usecase.ControlarReconocimientoVozUseCase(fakeVozEngine),
        controlarVibracionUseCase = com.perezgomez.recetario.core.hardware.vibracion.domain.usecase.ControlarVibracionUseCase(fakeVibradorEngine),
        observarConectividadUseCase = com.perezgomez.recetario.core.domain.usecase.ObservarConectividadUseCase(red),
        savedStateHandle = SavedStateHandle(mapOf(Rutas.ARG_ID to recetaId)),
    )

    @Test
    fun recetaPropiaVerificada_esPropietarioVerificadoTrue() {
        val viewModel = crearViewModel("receta-propia-200")
        viewModel.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(viewModel.uiState.value.esPropietarioVerificado)
    }

    @Test
    fun recetaGlobalSinVerificar_esPropietarioVerificadoFalse() {
        val viewModel = crearViewModel("receta-global-100")
        viewModel.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertFalse(viewModel.uiState.value.esPropietarioVerificado)
    }

    @Test
    fun visitante_esPropietarioVerificadoFalse() {
        val authSinSesion = FakeAuthRepository(null)
        val viewModel = crearViewModel("receta-propia-200", auth = authSinSesion)
        viewModel.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertFalse(viewModel.uiState.value.esPropietarioVerificado)
    }

    @Test
    fun cargar_conExito_emiteContenidoListo() = runTest {
        val viewModel = crearViewModel("receta-global-100")

        viewModel.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.contenido is DetalleContenido.Listo)
        val contenido = state.contenido as DetalleContenido.Listo
        assertEquals("Mole Poblano Global", contenido.receta.titulo)
    }

    @Test
    fun recetaNoVerificada_bloqueaEliminacion() = runTest {
        val viewModel = crearViewModel("receta-global-100")

        viewModel.onEliminarClick()
        assertFalse(viewModel.uiState.value.confirmandoEliminar)

        viewModel.onConfirmarEliminar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(0, recetaRepository.llamadasEliminar)
        assertFalse(viewModel.uiState.value.eliminada)
    }

    @Test
    fun recetaPropiaVerificada_permiteEliminar() = runTest {
        val viewModel = crearViewModel("receta-propia-200")

        viewModel.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEliminarClick()
        assertTrue(viewModel.uiState.value.confirmandoEliminar)

        viewModel.onConfirmarEliminar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, recetaRepository.llamadasEliminar)
        assertTrue(viewModel.uiState.value.eliminada)
    }

    // ================= PRUEBAS DE TEXT-TO-SPEECH (ETAPA 4) =================

    @Test
    fun onReproducirTts_conRecetaCargada_iniciaLecturaEnTtsService() = runTest {
        val viewModel = crearViewModel("receta-global-100")
        viewModel.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onReproducirTts()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("receta-global-100", fakeTtsService.recetaReproducida?.id)
        assertEquals(EtapaLectura.INTRODUCCION, viewModel.uiState.value.ttsState.etapa)
        assertEquals(0, viewModel.uiState.value.ttsState.pasoActual)
        assertTrue(viewModel.uiState.value.ttsState.estaReproduciendo)
    }

    @Test
    fun onContinuarTts_avanzaPasoEnTtsService() = runTest {
        val viewModel = crearViewModel("receta-global-100")
        viewModel.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onReproducirTts()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        // Avanzar a paso 1
        viewModel.onContinuarTts()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, fakeTtsService.llamadasContinuar)
        assertEquals(EtapaLectura.PASO, viewModel.uiState.value.ttsState.etapa)
        assertEquals(1, viewModel.uiState.value.ttsState.pasoActual)
    }

    @Test
    fun onRepetirTts_invocaRepetirEnTtsService() = runTest {
        val viewModel = crearViewModel("receta-global-100")
        viewModel.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onRepetirTts()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, fakeTtsService.llamadasRepetir)
    }

    @Test
    fun visitante_puedeReproducirYEscucharRecetasSinAutenticacion() = runTest {
        val authSinSesion = FakeAuthRepository(null)
        val viewModel = crearViewModel("receta-global-100", auth = authSinSesion)
        viewModel.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        // El visitante debe poder invocar Reproducir sin requerir login
        viewModel.onReproducirTts()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("receta-global-100", fakeTtsService.recetaReproducida?.id)
        assertTrue(viewModel.uiState.value.ttsState.estaActivo)

        // El visitante puede avanzar con Continuar
        viewModel.onContinuarTts()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, fakeTtsService.llamadasContinuar)
        assertEquals(1, viewModel.uiState.value.ttsState.pasoActual)
    }

    @Test
    fun detenerLectura_invocaDetenerEnTtsServiceYDetieneLocucion() = runTest {
        val viewModel = crearViewModel("receta-global-100")
        viewModel.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onReproducirTts()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(viewModel.uiState.value.ttsState.estaReproduciendo)

        viewModel.detenerLectura()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, fakeTtsService.llamadasDetener)
        assertFalse(viewModel.uiState.value.ttsState.estaReproduciendo)
    }

    @Test
    fun eliminacionExitosa_detieneLecturaEnTtsService() = runTest {
        val viewModel = crearViewModel("receta-propia-200")
        viewModel.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onReproducirTts()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onConfirmarEliminar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(fakeTtsService.llamadasDetener >= 1)
        assertTrue(viewModel.uiState.value.eliminada)
    }

    @Test
    fun regresion_ultimoPaso_onContinuarTts_alcanzaFinalizado_yBloqueaContinuarPosterior() = runTest {
        val viewModel = crearViewModel("receta-global-100")
        viewModel.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onReproducirTts()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        // Avanzar a Paso 1
        viewModel.onContinuarTts()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.ttsState.pasoActual)

        // Avanzar a Paso 2 (último paso de recetaGlobal)
        viewModel.onContinuarTts()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.ttsState.pasoActual)
        assertEquals(2, viewModel.uiState.value.ttsState.totalPasos)
        assertTrue(viewModel.uiState.value.ttsState.puedeContinuar)

        // Pulsar Continuar desde el último paso debe alcanzar FINALIZADO
        viewModel.onContinuarTts()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(EtapaLectura.FINALIZADO, viewModel.uiState.value.ttsState.etapa)
        assertTrue(viewModel.uiState.value.ttsState.esFinalizado)
        assertFalse(viewModel.uiState.value.ttsState.puedeContinuar)
    }

    @Test
    fun detalle_likesYFavoritos_ySincronizacionExterna() = runTest {
        val vm = crearViewModel("receta-global-100")
        vm.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        vm.onToggleLike()
        vm.onToggleFavorito()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        val receta = (vm.uiState.value.contenido as DetalleContenido.Listo).receta
        assertEquals(1, receta.likesCount)
        assertTrue(receta.leDiLike)
        assertTrue(receta.esFavorito)

        // Cambio desde otra pantalla sincroniza el detalle vía flujo reactivo de Room
        recetaRepository.quitarFavorito("receta-global-100")
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertFalse((vm.uiState.value.contenido as DetalleContenido.Listo).receta.esFavorito)
    }

    // ================= PRUEBAS OFFLINE + TTS LOCAL (UNIDAD 4) =================

    @Test
    fun sinConexion_detalleDesdeCacheLocal_permiteLecturaTtsCompletaYRefrescaAlReconectar() = runTest {
        recetaRepository.sembrarCache(recetaGlobal)
        recetaRepository.deberiaFallar = true
        conectividad.establecerConectividad(false)

        val vm = crearViewModel("receta-global-100")
        vm.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        // Muestra detalle completo desde Room aun sin conexión
        assertTrue(vm.uiState.value.sinConexion)
        val listo = vm.uiState.value.contenido as DetalleContenido.Listo
        assertEquals("Mole Poblano Global", listo.receta.titulo)
        assertEquals(listOf(Ingrediente("Pollo", "1", "kg")), listo.receta.ingredientes)
        assertEquals(2, listo.receta.pasos.size)

        // TTS funciona completamente offline sobre la receta almacenada localmente
        vm.onReproducirTts()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertEquals("receta-global-100", fakeTtsService.recetaReproducida?.id)
        assertEquals(EtapaLectura.INTRODUCCION, vm.uiState.value.ttsState.etapa)

        vm.onContinuarTts()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(EtapaLectura.PASO, vm.uiState.value.ttsState.etapa)
        assertEquals(1, vm.uiState.value.ttsState.pasoActual)

        // Al recuperar conexión actualiza automáticamente desde la API
        recetaRepository.deberiaFallar = false
        val llamadasAntes = recetaRepository.llamadasObtener
        conectividad.establecerConectividad(true)
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertFalse(vm.uiState.value.sinConexion)
        assertEquals(llamadasAntes + 1, recetaRepository.llamadasObtener)
    }

    @Test
    fun sinConexion_ySinCacheLocal_muestraEstadoErrorConReintento() = runTest {
        recetaRepository.deberiaFallar = true
        conectividad.establecerConectividad(false)

        val vm = crearViewModel("receta-no-cacheada")
        vm.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(vm.uiState.value.contenido is DetalleContenido.Error)
    }

    // ================= PRUEBAS DE FOLLOW (UNIDAD 4 · INTEGRACIÓN REAL) =================

    @Test
    fun follow_cocineroAOtroAutor_seguirYDejarDeSeguirActualizaReactivamenteConConfirmacionReal() = runTest {
        val vm = crearViewModel("receta-global-100")
        vm.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(vm.uiState.value.followState.puedeSeguir)
        assertEquals("Chef Sofía", vm.uiState.value.followState.nombreAutor)
        assertFalse(vm.uiState.value.followState.siguiendo)
        assertFalse(vm.uiState.value.followState.esSimulado)
        assertTrue(followRepository.llamadasRefrescar >= 1)

        // Seguir (respuesta real confirmada por servidor)
        vm.onToggleSeguir()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, followRepository.llamadasSeguir)
        assertTrue(vm.uiState.value.followState.siguiendo)
        assertFalse(vm.uiState.value.followState.esSimulado)
        assertFalse(vm.uiState.value.followState.cargando)
        assertEquals("Siguiendo a Chef Sofía", vm.uiState.value.mensaje)

        // Dejar de seguir
        vm.onToggleSeguir()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, followRepository.llamadasDejarDeSeguir)
        assertFalse(vm.uiState.value.followState.siguiendo)
        assertFalse(vm.uiState.value.followState.cargando)
        assertEquals("Dejaste de seguir a Chef Sofía", vm.uiState.value.mensaje)
    }

    @Test
    fun follow_actualizacionExternaEnRepositorio_actualizaEstadoReactivamenteViaFlow() = runTest {
        val vm = crearViewModel("receta-global-100")
        vm.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertFalse(vm.uiState.value.followState.siguiendo)

        followRepository.seguir("chef-sofia")
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(vm.uiState.value.followState.siguiendo)

        followRepository.dejarDeSeguir("chef-sofia")
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertFalse(vm.uiState.value.followState.siguiendo)
    }

    @Test
    fun follow_recetaPropia_impideAutoseguimientoEnUiYDominio() = runTest {
        val vm = crearViewModel("receta-propia-200")
        vm.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertFalse(vm.uiState.value.followState.puedeSeguir)
        assertEquals("Chef Ivan", vm.uiState.value.followState.nombreAutor)

        vm.onToggleSeguir()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(0, followRepository.llamadasSeguir)
        assertFalse(vm.uiState.value.followState.siguiendo)
        assertEquals("No puedes seguirte a ti mismo.", vm.uiState.value.followState.error)
    }

    @Test
    fun follow_visitanteNoAutenticado_restringeAccionYNoRealizaNingunaSolicitudDeSeguimiento() = runTest {
        val authVisitante = FakeAuthRepository(null)
        val vm = crearViewModel("receta-global-100", auth = authVisitante)
        vm.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        // Al cargar y al reconectar, el visitante nunca debe consultar ni mutar seguimiento
        assertFalse(vm.uiState.value.followState.puedeSeguir)
        assertEquals(0, followRepository.llamadasRefrescar)
        conectividad.establecerConectividad(false)
        conectividad.establecerConectividad(true)
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(0, followRepository.llamadasRefrescar)

        vm.onToggleSeguir()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(0, followRepository.llamadasSeguir)
        assertEquals(0, followRepository.llamadasDejarDeSeguir)
        assertFalse(vm.uiState.value.followState.siguiendo)
        assertEquals("Inicia sesión para seguir a otros cocineros.", vm.uiState.value.followState.error)
    }

    @Test
    fun follow_exploradorAutenticado_puedeSeguirYDejarDeSeguirOtroAutor() = runTest {
        val authExplorador = FakeAuthRepository(
            Usuario("exp-1", "Explorador Luis", "luis@test.com", RolUsuario.EXPLORADOR),
        )
        val vm = crearViewModel("receta-global-100", auth = authExplorador)
        vm.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(vm.uiState.value.followState.puedeSeguir)
        assertTrue(followRepository.llamadasRefrescar >= 1)

        vm.onToggleSeguir()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(vm.uiState.value.followState.siguiendo)
        assertEquals(1, followRepository.llamadasSeguir)

        vm.onToggleSeguir()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertFalse(vm.uiState.value.followState.siguiendo)
        assertEquals(1, followRepository.llamadasDejarDeSeguir)
    }

    @Test
    fun follow_errorEnRepositorio_muestraErrorYMantieneEstadoConsistente() = runTest {
        followRepository.deberiaFallar = true
        val vm = crearViewModel("receta-global-100")
        vm.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        vm.onToggleSeguir()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertFalse(vm.uiState.value.followState.siguiendo)
        assertFalse(vm.uiState.value.followState.cargando)
        assertEquals("Error simulado al actualizar seguimiento", vm.uiState.value.followState.error)
        assertEquals("Error simulado al actualizar seguimiento", vm.uiState.value.mensaje)
    }

    @Test
    fun cargar_cuandoResponde401_cierraSesionLocalYMarcaSesionExpirada() = runTest {
        recetaRepository.simularUnauthorized = true
        val vm = crearViewModel("receta-propia-200")

        vm.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(vm.uiState.value.sesionExpirada)
        assertFalse(vm.uiState.value.estaAutenticado)
        assertFalse(authRepository.haySesion())
    }

    @Test
    fun eliminar_cuandoResponde403_conservaSesionYMuestraMensajeDePermisos() = runTest {
        val vm = crearViewModel("receta-propia-200")
        vm.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        recetaRepository.simularForbidden = true
        vm.onEliminarClick()
        vm.onConfirmarEliminar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertFalse(vm.uiState.value.sesionExpirada)
        assertTrue(authRepository.haySesion())
        assertEquals("No tienes permisos para realizar esta acción.", vm.uiState.value.mensaje)
    }

    @Test
    fun explorador_noPuedeEditarNiEliminarRecetaAunqueLlegueEsPropiaTrue() = runTest {
        val authExplorador = FakeAuthRepository(
            Usuario("user-1", "Explorador Luis", "luis@test.com", RolUsuario.EXPLORADOR),
        )
        val vm = crearViewModel("receta-propia-200", auth = authExplorador)
        vm.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertFalse(vm.uiState.value.esPropietarioVerificado)
        vm.onEliminarClick()
        assertFalse(vm.uiState.value.confirmandoEliminar)
        vm.onConfirmarEliminar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(0, recetaRepository.llamadasEliminar)
    }

    @Test
    fun error401EnDetalle_revocaTokenFcmYNoRetieneJwt() = runTest {
        val fcm = com.perezgomez.recetario.util.FakeDispositivoFcmRepository()
        val vm = crearViewModel("receta-propia-200", fcm = fcm)
        vm.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        recetaRepository.simularUnauthorized = true
        vm.onEliminarClick()
        vm.onConfirmarEliminar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(vm.uiState.value.sesionExpirada)
        assertFalse(authRepository.haySesion())
        assertEquals(1, fcm.llamadasMarcarPendiente)
        assertEquals(1, fcm.llamadasInvalidarPorExpiracion)
    }
}
