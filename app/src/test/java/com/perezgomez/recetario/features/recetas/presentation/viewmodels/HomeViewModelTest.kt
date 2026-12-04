package com.perezgomez.recetario.features.recetas.presentation.viewmodels

import com.perezgomez.recetario.core.notificaciones.domain.fcm.DesasociarDispositivoFcmUseCase
import com.perezgomez.recetario.features.auth.domain.entities.RolUsuario
import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.auth.domain.usecases.CerrarSesionUseCase
import com.perezgomez.recetario.features.auth.domain.usecases.ObtenerSesionActualUseCase
import com.perezgomez.recetario.features.recetas.domain.entities.Ingrediente
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.features.recetas.domain.usecases.AlternarFavoritoUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.AlternarLikeRecetaUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.EliminarRecetaPropiaUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.GetMisRecetasUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.ObservarCatalogoRecetasUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.ObservarMisRecetasUseCase
import com.perezgomez.recetario.features.recetas.domain.usecases.RefrescarCatalogoRecetasUseCase
import com.perezgomez.recetario.features.recetas.presentation.screens.ListaUi
import com.perezgomez.recetario.features.recetas.presentation.screens.ModoHome
import com.perezgomez.recetario.util.FakeAuthRepository
import com.perezgomez.recetario.util.FakeDispositivoFcmRepository
import com.perezgomez.recetario.util.FakeObservadorConectividad
import com.perezgomez.recetario.util.FakeRecetaRepository
import com.perezgomez.recetario.util.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var recetaRepository: FakeRecetaRepository
    private lateinit var authRepository: FakeAuthRepository
    private lateinit var fcmRepository: FakeDispositivoFcmRepository
    private lateinit var conectividad: FakeObservadorConectividad
    private lateinit var viewModel: HomeViewModel

    private val recetaGlobal = Receta(
        id = "receta-comunitaria-1",
        titulo = "Guacamole Comunitario",
        descripcion = "Tradicional de la comunidad",
        categoria = "comida",
        tiempoMinutos = 15,
        porciones = 4,
        ingredientes = emptyList(),
        pasos = emptyList(),
    )

    private val recetaPropia = Receta(
        id = "receta-propia-1",
        titulo = "Ensalada del Chef",
        descripcion = "Creada por el usuario actual",
        categoria = "comida",
        tiempoMinutos = 10,
        porciones = 2,
        ingredientes = emptyList(),
        pasos = emptyList(),
        esPropia = true,
    )

    @Before
    fun setUp() {
        recetaRepository = FakeRecetaRepository()
        authRepository = FakeAuthRepository(Usuario("user-1", "Carlos", "carlos@test.com"))
        fcmRepository = FakeDispositivoFcmRepository()
        conectividad = FakeObservadorConectividad(conectadoInicial = true)
        viewModel = crearViewModel(authRepository)
    }

    private fun crearViewModel(
        auth: FakeAuthRepository,
        red: FakeObservadorConectividad = conectividad,
        fcm: FakeDispositivoFcmRepository = fcmRepository,
    ) = HomeViewModel(
        observarCatalogoUseCase = ObservarCatalogoRecetasUseCase(recetaRepository),
        refrescarCatalogoUseCase = RefrescarCatalogoRecetasUseCase(recetaRepository),
        observarMisRecetasUseCase = ObservarMisRecetasUseCase(recetaRepository, auth),
        getMisRecetasUseCase = GetMisRecetasUseCase(recetaRepository, auth),
        eliminarRecetaPropiaUseCase = EliminarRecetaPropiaUseCase(recetaRepository, auth),
        alternarLikeUseCase = AlternarLikeRecetaUseCase(recetaRepository),
        alternarFavoritoUseCase = AlternarFavoritoUseCase(recetaRepository, auth),
        obtenerSesionActualUseCase = ObtenerSesionActualUseCase(auth),
        cerrarSesionUseCase = CerrarSesionUseCase(auth),
        desasociarDispositivoFcmUseCase = DesasociarDispositivoFcmUseCase(
            fcm,
            auth,
            com.perezgomez.recetario.util.FakeNotificadorSistema(),
        ),
        observarConectividadUseCase = com.perezgomez.recetario.core.domain.usecase.ObservarConectividadUseCase(red),
    )

    @Test
    fun estadoInicial_conSesion_modoMisRecetasYAutenticado() {
        val state = viewModel.uiState.value
        assertEquals("Carlos", state.nombreUsuario)
        assertTrue(state.estaAutenticado)
        assertEquals(ModoHome.MIS_RECETAS, state.modo)
    }

    @Test
    fun estadoInicial_sinSesion_modoExplorar() {
        val authSinSesion = FakeAuthRepository(null)
        val vmVisitante = crearViewModel(authSinSesion)

        val state = vmVisitante.uiState.value
        assertEquals("", state.nombreUsuario)
        assertFalse(state.estaAutenticado)
        assertEquals(ModoHome.EXPLORAR, state.modo)
    }

    @Test
    fun modoExplorar_muestraCatalogoGlobalCompleto() = runTest {
        recetaRepository.recetas.add(recetaGlobal)
        viewModel.configurarModo(ModoHome.EXPLORAR)
        viewModel.cargar()

        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.lista is ListaUi.Contenido)
        val contenido = state.lista as ListaUi.Contenido
        assertEquals(1, contenido.recetas.size)
        assertEquals("Guacamole Comunitario", contenido.recetas[0].titulo)
    }

    @Test
    fun modoMisRecetas_sinRecetasPropias_noMuestraRecetasComunitariasYListaEsVacia() = runTest {
        // En la base de datos hay recetas comunitarias
        recetaRepository.recetas.add(recetaGlobal)
        // Pero ninguna ha sido verificada como propia del usuario
        viewModel.configurarModo(ModoHome.MIS_RECETAS)
        viewModel.cargar()

        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        // Mis recetas no debe mostrar la receta global como si fuera propia
        val state = viewModel.uiState.value
        assertTrue(state.lista is ListaUi.Vacia)
    }

    @Test
    fun modoMisRecetas_conRecetaPropiaVerificada_muestraUnicamenteLaRecetaPropia() = runTest {
        recetaRepository.recetas.add(recetaGlobal)
        recetaRepository.recetas.add(recetaPropia)

        viewModel.configurarModo(ModoHome.MIS_RECETAS)
        viewModel.cargar()

        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(true, recetaRepository.ultimoSoloMias)
        val state = viewModel.uiState.value
        assertTrue(state.lista is ListaUi.Contenido)
        val contenido = state.lista as ListaUi.Contenido
        assertEquals(1, contenido.recetas.size)
        assertEquals("Ensalada del Chef", contenido.recetas[0].titulo)
    }

    @Test
    fun eliminacion_enRecetaNoPropia_esRechazada() {
        recetaRepository.recetas.add(recetaGlobal)
        viewModel.configurarModo(ModoHome.EXPLORAR)
        viewModel.cargar()

        viewModel.onEliminarClick(recetaGlobal)
        assertNull(viewModel.uiState.value.recetaAEliminar)

        viewModel.onConfirmarEliminar()
        assertEquals(0, recetaRepository.llamadasEliminar)
    }

    @Test
    fun eliminacion_enRecetaPropiaVerificada_esExitosa() = runTest {
        recetaRepository.recetas.add(recetaPropia)

        viewModel.configurarModo(ModoHome.MIS_RECETAS)
        viewModel.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEliminarClick(recetaPropia)
        assertEquals(recetaPropia, viewModel.uiState.value.recetaAEliminar)

        viewModel.onConfirmarEliminar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, recetaRepository.llamadasEliminar)
        assertNull(viewModel.uiState.value.recetaAEliminar)
        assertEquals("Receta eliminada", viewModel.uiState.value.mensaje)
    }

    @Test
    fun onCerrarSesion_limpiaSesionYCambiaAModoExplorar() = runTest {
        viewModel.onCerrarSesion()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.sesionCerrada)
        assertFalse(state.estaAutenticado)
        assertEquals(ModoHome.EXPLORAR, state.modo)
        assertFalse(authRepository.haySesion())
    }

    @Test
    fun onToggleLike_visitante_previeneDoblesTapsYRestauraEnError() = runTest {
        val authVisitante = FakeAuthRepository(null)
        val vm = crearViewModel(authVisitante)
        recetaRepository.recetas.add(recetaGlobal)
        vm.configurarModo(ModoHome.EXPLORAR)
        vm.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        recetaRepository.retardoSocialMs = 50L
        vm.onToggleLike(recetaGlobal.id)
        vm.onToggleLike(recetaGlobal.id) // pulsación duplicada mientras está en proceso
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, recetaRepository.llamadasDarLike)
        val lista = vm.uiState.value.lista as ListaUi.Contenido
        assertEquals(1, lista.recetas[0].likesCount)
        assertTrue(lista.recetas[0].leDiLike)

        // Falla de red al quitar like: restaura estado confirmado
        recetaRepository.retardoSocialMs = 0L
        recetaRepository.deberiaFallar = true
        vm.onToggleLike(recetaGlobal.id)
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        val trasError = vm.uiState.value.lista as ListaUi.Contenido
        assertEquals(1, trasError.recetas[0].likesCount)
        assertTrue(trasError.recetas[0].leDiLike)
        assertEquals("Error simulado en repositorio", vm.uiState.value.mensaje)
    }

    @Test
    fun onToggleFavorito_visitanteBloqueado_registradoSincronizaY401LimpiaSesion() = runTest {
        recetaRepository.recetas.add(recetaGlobal)
        val vmVisitante = crearViewModel(FakeAuthRepository(null))
        vmVisitante.configurarModo(ModoHome.EXPLORAR)
        vmVisitante.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        vmVisitante.onToggleFavorito(recetaGlobal.id)
        assertEquals("Inicia sesión para guardar recetas en favoritos.", vmVisitante.uiState.value.mensaje)
        assertEquals(0, recetaRepository.llamadasGuardarFavorito)

        viewModel.configurarModo(ModoHome.EXPLORAR)
        viewModel.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onToggleFavorito(recetaGlobal.id)
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertTrue((viewModel.uiState.value.lista as ListaUi.Contenido).recetas[0].esFavorito)

        // Simular token expirado 401
        recetaRepository.simularUnauthorized = true
        viewModel.onToggleFavorito(recetaGlobal.id)
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(viewModel.uiState.value.sesionExpirada)
        assertFalse(viewModel.uiState.value.estaAutenticado)
        assertFalse(authRepository.haySesion())
    }

    // ================= PRUEBAS OFFLINE-FIRST Y RECONEXIÓN (UNIDAD 4) =================

    @Test
    fun sinConexionConCachePrevia_muestraRecetasCacheadasYActualizaAlReconectar() = runTest {
        val recetaCache = recetaGlobal.copy(
            ingredientes = listOf(Ingrediente("Aguacate", "2", "piezas")),
            pasos = listOf("Machacar el aguacate con limón."),
        )
        recetaRepository.sembrarCache(recetaCache)
        recetaRepository.deberiaFallar = true
        conectividad.establecerConectividad(false)

        val vm = crearViewModel(authRepository)
        vm.configurarModo(ModoHome.EXPLORAR)
        vm.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        // Aunque la red falló, las recetas previamente cacheadas siguen disponibles
        val estadoOffline = vm.uiState.value
        assertTrue(estadoOffline.sinConexion)
        assertTrue(estadoOffline.lista is ListaUi.Contenido)
        assertEquals(listOf("Guacamole Comunitario"), (estadoOffline.lista as ListaUi.Contenido).recetas.map { it.titulo })
        assertEquals("Error simulado en repositorio", estadoOffline.mensaje)

        // Al recuperar internet se dispara la actualización automática de la caché
        recetaRepository.deberiaFallar = false
        recetaRepository.recetas.add(recetaCache.copy(titulo = "Guacamole Actualizado"))
        val llamadasAntes = recetaRepository.llamadasListar
        conectividad.establecerConectividad(true)
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertFalse(vm.uiState.value.sinConexion)
        assertEquals(llamadasAntes + 1, recetaRepository.llamadasListar)
        val actualizado = vm.uiState.value.lista as ListaUi.Contenido
        assertEquals("Guacamole Actualizado", actualizado.recetas[0].titulo)
    }

    @Test
    fun sinConexionConCacheVacia_muestraErrorYReintentoRecuperaContenido() = runTest {
        recetaRepository.deberiaFallar = true
        conectividad.establecerConectividad(false)

        viewModel.configurarModo(ModoHome.EXPLORAR)
        viewModel.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(viewModel.uiState.value.lista is ListaUi.Error)

        // Reintento cuando vuelve la red
        recetaRepository.deberiaFallar = false
        recetaRepository.recetas.add(recetaGlobal)
        viewModel.cargar()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        val contenido = viewModel.uiState.value.lista as ListaUi.Contenido
        assertEquals(1, contenido.recetas.size)
    }

    @Test
    fun onCerrarSesion_desasociaDispositivoFcmAntesDeLimpiarJwt() = runTest {
        var sesionActivaAlDesasociar = false
        fcmRepository.onDesasociar = {
            sesionActivaAlDesasociar = authRepository.haySesion()
        }

        viewModel.onCerrarSesion()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, fcmRepository.llamadasDesasociar)
        assertTrue(sesionActivaAlDesasociar)
        assertFalse(authRepository.haySesion())
        assertTrue(viewModel.uiState.value.sesionCerrada)
    }

    @Test
    fun exploradorAutenticado_iniciaEnModoExplorarYNoPuedeGestionarNiEntrarAMisRecetas() {
        val authExplorador = FakeAuthRepository(
            Usuario("exp-1", "Explorador Luis", "luis@test.com", RolUsuario.EXPLORADOR),
        )
        val vmExp = crearViewModel(authExplorador)

        assertTrue(vmExp.uiState.value.estaAutenticado)
        assertFalse(vmExp.uiState.value.puedeGestionarRecetas)
        assertEquals(ModoHome.EXPLORAR, vmExp.uiState.value.modo)

        // Aunque se solicite MIS_RECETAS, el rol EXPLORADOR se mantiene en EXPLORAR
        vmExp.configurarModo(ModoHome.MIS_RECETAS)
        assertEquals(ModoHome.EXPLORAR, vmExp.uiState.value.modo)
        assertFalse(vmExp.uiState.value.puedeGestionarRecetas)
    }
}
