package com.perezgomez.recetario.core.notificaciones.domain.fcm

import com.perezgomez.recetario.core.notificaciones.domain.LikeNuevo
import com.perezgomez.recetario.core.notificaciones.domain.NotificacionesPrefs
import com.perezgomez.recetario.core.notificaciones.domain.NotificadorSistema
import com.perezgomez.recetario.core.notificaciones.presentation.FcmSesionViewModel
import com.perezgomez.recetario.features.auth.domain.entities.RolUsuario
import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.auth.domain.usecases.CerrarSesionUseCase
import com.perezgomez.recetario.features.auth.domain.usecases.ObtenerSesionActualUseCase
import com.perezgomez.recetario.features.auth.domain.usecases.SincronizarPerfilUseCase
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.util.FakeAuthRepository
import com.perezgomez.recetario.util.FakeDispositivoFcmRepository
import com.perezgomez.recetario.util.FakeObservadorConectividad
import com.perezgomez.recetario.util.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FcmNotificacionesUseCasesTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeNotificadorFcm : NotificadorSistema {
        var canalesInicializados = 0
        val nuevasRecetas = mutableListOf<Triple<String?, String, String>>()
        val likesPush = mutableListOf<Triple<String?, String, String>>()

        override fun inicializarCanales() { canalesInicializados++ }
        override fun avisarLikes(nuevos: List<LikeNuevo>) = Unit
        override fun avisarRecomendacion(receta: Receta) = Unit
        override fun avisarNuevaReceta(recetaId: String?, titulo: String, cuerpo: String) {
            nuevasRecetas.add(Triple(recetaId, titulo, cuerpo))
        }
        override fun avisarPushLike(recetaId: String?, titulo: String, cuerpo: String) {
            likesPush.add(Triple(recetaId, titulo, cuerpo))
        }
    }

    private class FakePrefsFcm : NotificacionesPrefs {
        val likes = mutableMapOf<String, Map<String, Int>>()
        val reco = mutableMapOf<String, Set<String>>()
        val recientes = mutableMapOf<String, Long>()

        override fun likesConocidos(userId: String) = likes[userId]
        override fun guardarLikesConocidos(userId: String, likes: Map<String, Int>) { this.likes[userId] = likes }
        override fun recomendadas(userId: String) = reco[userId].orEmpty()
        override fun guardarRecomendadas(userId: String, ids: Set<String>) { reco[userId] = ids }
        override fun yaNotificadoPushReciente(clave: String, ventanaMs: Long, ahoraMs: Long): Boolean {
            val ultimo = recientes[clave] ?: return false
            return (ahoraMs - ultimo) in 0L..ventanaMs
        }
        override fun registrarPushReciente(clave: String, ahoraMs: Long) { recientes[clave] = ahoraMs }
    }

    @Test
    fun parserPayloadOficial_nuevaRecetaYLike_extraeCamposYDestinoDetalle() {
        val pushReceta = NotificacionPushParser.parsear(
            data = mapOf("recetaId" to "rec-99", "tipo" to "NUEVA_RECETA"),
            tituloRemoto = "Chef Sofía publicó una receta",
            cuerpoRemoto = "Mole Verde Oaxaqueño",
            canalOrigen = "recomendaciones",
        )
        assertEquals(TipoNotificacionPush.NUEVA_RECETA, pushReceta.tipo)
        assertEquals("rec-99", pushReceta.recetaId)
        assertEquals("Chef Sofía publicó una receta", pushReceta.titulo)
        assertEquals("Mole Verde Oaxaqueño", pushReceta.cuerpo)

        val destino = NotificacionPushParser.resolverDestino("rec-99", "NUEVA_RECETA")
        assertEquals(DestinoNotificacion.DetalleReceta("rec-99"), destino)

        val pushLike = NotificacionPushParser.parsear(
            data = mapOf("recetaId" to "rec-12", "tipo" to "LIKE"),
            tituloRemoto = null,
            cuerpoRemoto = null,
        )
        assertEquals(TipoNotificacionPush.LIKE, pushLike.tipo)
        assertEquals("¡Nuevo me gusta en tu receta!", pushLike.titulo)
        assertNull(NotificacionPushParser.resolverDestino("   ", "NUEVA_RECETA"))
    }

    @Test
    fun procesarPushNuevaReceta_muestraEnCanalDedicadoYEvitaDuplicadoConWorkManagerYEntregasRapidas() {
        val notificador = FakeNotificadorFcm()
        val prefs = FakePrefsFcm()
        val auth = FakeAuthRepository(Usuario("u1", "Chef Carlos", "carlos@test.com"))
        val useCase = ProcesarNotificacionPushUseCase(notificador, prefs, auth)

        val push = NotificacionPush(
            tipo = TipoNotificacionPush.NUEVA_RECETA,
            recetaId = "rec-nueva-1",
            titulo = "Chef Sofía publicó una receta",
            cuerpo = "Tamales Oaxaqueños",
        )

        // Primera entrega: se muestra y registra en recomendadas para que RecomendacionWorker no duplique
        assertTrue(useCase(push, ahoraMs = 100_000L))
        assertEquals(1, notificador.nuevasRecetas.size)
        assertEquals("rec-nueva-1", notificador.nuevasRecetas.single().first)
        assertTrue("rec-nueva-1" in prefs.recomendadas("u1"))

        // Segunda entrega dentro de 30 segundos: deduplicada
        assertFalse(useCase(push, ahoraMs = 110_000L))
        assertEquals(1, notificador.nuevasRecetas.size)
    }

    @Test
    fun procesarPush_visitanteSuprimeNotificacionesDeSeguimiento_exploradorYCocineroSiLasReciben() {
        val push = NotificacionPush(
            tipo = TipoNotificacionPush.NUEVA_RECETA,
            recetaId = "rec-nueva-permiso",
            titulo = "Chef Sofía publicó una receta",
            cuerpo = "Pozole Verde",
        )

        // 1) Visitante sin registro -> NO recibe notificaciones de seguimiento
        val notificadorVisitante = FakeNotificadorFcm()
        val ucVisitante = ProcesarNotificacionPushUseCase(
            notificador = notificadorVisitante,
            prefs = FakePrefsFcm(),
            authRepository = FakeAuthRepository(null),
        )
        assertFalse(ucVisitante(push, ahoraMs = 300_000L))
        assertTrue(notificadorVisitante.nuevasRecetas.isEmpty())

        // 2) Explorador autenticado -> SÍ recibe notificaciones de seguimiento
        val notificadorExplorador = FakeNotificadorFcm()
        val ucExplorador = ProcesarNotificacionPushUseCase(
            notificador = notificadorExplorador,
            prefs = FakePrefsFcm(),
            authRepository = FakeAuthRepository(
                Usuario("exp-1", "Explorador Luis", "luis@test.com", RolUsuario.EXPLORADOR),
            ),
        )
        assertTrue(ucExplorador(push, ahoraMs = 300_000L))
        assertEquals(1, notificadorExplorador.nuevasRecetas.size)

        // 3) Cocinero autenticado -> SÍ recibe notificaciones de seguimiento
        val notificadorCocinero = FakeNotificadorFcm()
        val ucCocinero = ProcesarNotificacionPushUseCase(
            notificador = notificadorCocinero,
            prefs = FakePrefsFcm(),
            authRepository = FakeAuthRepository(
                Usuario("coc-1", "Chef Ana", "ana@test.com", RolUsuario.COCINERO),
            ),
        )
        assertTrue(ucCocinero(push, ahoraMs = 300_000L))
        assertEquals(1, notificadorCocinero.nuevasRecetas.size)
    }

    @Test
    fun procesarPushLike_actualizaLineaBaseDeLikesWorkerParaEvitarDuplicacion() {
        val notificador = FakeNotificadorFcm()
        val prefs = FakePrefsFcm().apply {
            likes["u1"] = mapOf("rec-propia-1" to 4)
        }
        val auth = FakeAuthRepository(Usuario("u1", "Chef Carlos", "carlos@test.com"))
        val useCase = ProcesarNotificacionPushUseCase(notificador, prefs, auth)

        val push = NotificacionPush(
            tipo = TipoNotificacionPush.LIKE,
            recetaId = "rec-propia-1",
            titulo = "¡Nuevo me gusta en tu receta!",
            cuerpo = "A alguien le gustó \"Chilaquiles\"",
        )

        assertTrue(useCase(push, ahoraMs = 200_000L))
        assertEquals(1, notificador.likesPush.size)
        assertEquals(5, prefs.likesConocidos("u1")?.get("rec-propia-1"))
    }

    @Test
    fun notificacionNavBus_publicaYConsumeDestinoDetalleReceta() {
        val bus = NotificacionNavBus()
        assertNull(bus.destinoPendiente.value)

        assertFalse(bus.publicarDesdeExtras(recetaId = null, tipo = "NUEVA_RECETA"))
        assertTrue(bus.publicarDesdeExtras(recetaId = "rec-42", tipo = "NUEVA_RECETA"))
        assertEquals(DestinoNotificacion.DetalleReceta("rec-42"), bus.destinoPendiente.value)

        bus.consumir(DestinoNotificacion.DetalleReceta("rec-42"))
        assertNull(bus.destinoPendiente.value)
    }

    @Test
    fun casosDeUsoRegistroYActualizacionToken_respetanSesionYValidanLongitud() = runTest {
        val fcmRepo = FakeDispositivoFcmRepository()
        val authVisitante = FakeAuthRepository(null)
        val authCocinero = FakeAuthRepository(Usuario("u1", "Ana", "ana@test.com"))

        // Visitante no registra en backend
        assertTrue(RegistrarDispositivoFcmUseCase(fcmRepo, authVisitante)().isSuccess)
        assertEquals(0, fcmRepo.llamadasRegistrar)

        // Cocinero sí registra
        assertTrue(RegistrarDispositivoFcmUseCase(fcmRepo, authCocinero)().isSuccess)
        assertEquals(1, fcmRepo.llamadasRegistrar)

        // Token corto inválido es rechazado en dominio
        val actualizar = ActualizarTokenFcmUseCase(fcmRepo)
        assertTrue(actualizar("corto").isFailure)
        assertEquals(0, fcmRepo.llamadasActualizarToken)

        assertTrue(actualizar("token-valido-1234567890").isSuccess)
        assertEquals(1, fcmRepo.llamadasActualizarToken)
        assertEquals("token-valido-1234567890", fcmRepo.ultimoTokenActualizado)
    }

    @Test
    fun fcmSesionViewModel_registraTrasLoginReintentaAlReconectarYReaccionaAPermiso() = runTest {
        val auth = FakeAuthRepository(Usuario("u1", "Chef Ana", "ana@test.com"))
        val fcmRepo = FakeDispositivoFcmRepository()
        val conectividad = FakeObservadorConectividad(conectadoInicial = false)
        val notificador = FakeNotificadorFcm()
        val navBus = NotificacionNavBus()

        val vm = FcmSesionViewModel(
            registrarDispositivoFcmUseCase = RegistrarDispositivoFcmUseCase(fcmRepo, auth),
            desasociarDispositivoFcmUseCase = DesasociarDispositivoFcmUseCase(fcmRepo, auth, notificador),
            procesarInvalidacionFcmPendienteUseCase = ProcesarInvalidacionFcmPendienteUseCase(fcmRepo),
            sincronizarPerfilUseCase = SincronizarPerfilUseCase(auth),
            obtenerSesionActualUseCase = ObtenerSesionActualUseCase(auth),
            cerrarSesionUseCase = CerrarSesionUseCase(auth),
            inicializarCanalesNotificacionUseCase = com.perezgomez.recetario.core.notificaciones.domain.InicializarCanalesNotificacionUseCase(notificador),
            gestionarDestinoNotificacionUseCase = GestionarDestinoNotificacionUseCase(navBus),
            observarConectividadUseCase = com.perezgomez.recetario.core.domain.usecase.ObservarConectividadUseCase(conectividad),
            controlarLecturaRecetaUseCase = com.perezgomez.recetario.core.hardware.tts.domain.usecase.ControlarLecturaRecetaUseCase(com.perezgomez.recetario.util.FakeRecetaTtsService()),
            observarEstadoFcmUseCase = ObservarEstadoFcmUseCase(fcmRepo),
        )

        // 1) Tras login/registro exitoso
        vm.onSesionAutenticada()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, fcmRepo.llamadasRegistrar)

        // 2) Al recuperar conectividad -> procesa invalidaciones pendientes y reintenta sincronización
        conectividad.establecerConectividad(true)
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, fcmRepo.llamadasProcesarPendiente)
        assertEquals(2, fcmRepo.llamadasRegistrar)

        // 3) Al conceder permiso POST_NOTIFICATIONS -> inicializa canales y sincroniza
        vm.onPermisoNotificacionesConcedido()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, notificador.canalesInicializados)
        assertEquals(3, fcmRepo.llamadasRegistrar)

        // 4) Procesar extras de notificación -> publica y consume destino
        assertTrue(vm.procesarExtrasNotificacion("rec-77", "NUEVA_RECETA"))
        assertEquals(DestinoNotificacion.DetalleReceta("rec-77"), vm.destinoPendiente.value)
        vm.consumirDestino(DestinoNotificacion.DetalleReceta("rec-77"))
        assertNull(vm.destinoPendiente.value)
    }

    @Test
    fun fcmSesionViewModel_sinSesion_procesaInvalidacionPendienteAlArrancarYReconectar_eIgnoraExtrasPrivados() = runTest {
        val auth = FakeAuthRepository(null)
        val fcmRepo = FakeDispositivoFcmRepository()
        val conectividad = FakeObservadorConectividad(conectadoInicial = false)
        val notificador = FakeNotificadorFcm()
        val navBus = NotificacionNavBus()

        val vm = FcmSesionViewModel(
            registrarDispositivoFcmUseCase = RegistrarDispositivoFcmUseCase(fcmRepo, auth),
            desasociarDispositivoFcmUseCase = DesasociarDispositivoFcmUseCase(fcmRepo, auth, notificador),
            procesarInvalidacionFcmPendienteUseCase = ProcesarInvalidacionFcmPendienteUseCase(fcmRepo),
            sincronizarPerfilUseCase = SincronizarPerfilUseCase(auth),
            obtenerSesionActualUseCase = ObtenerSesionActualUseCase(auth),
            cerrarSesionUseCase = CerrarSesionUseCase(auth),
            inicializarCanalesNotificacionUseCase = com.perezgomez.recetario.core.notificaciones.domain.InicializarCanalesNotificacionUseCase(notificador),
            gestionarDestinoNotificacionUseCase = GestionarDestinoNotificacionUseCase(navBus),
            observarConectividadUseCase = com.perezgomez.recetario.core.domain.usecase.ObservarConectividadUseCase(conectividad),
            controlarLecturaRecetaUseCase = com.perezgomez.recetario.core.hardware.tts.domain.usecase.ControlarLecturaRecetaUseCase(com.perezgomez.recetario.util.FakeRecetaTtsService()),
            observarEstadoFcmUseCase = ObservarEstadoFcmUseCase(fcmRepo),
        )

        // Arranque tras cierre de sesión offline -> debe ejecutar invalidación pendiente sin registrar dispositivo
        vm.sincronizarSesionInicial(onSesionExpirada = {})
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, fcmRepo.llamadasProcesarPendiente)
        assertEquals(0, fcmRepo.llamadasRegistrar)

        // Reconexión sin sesión -> vuelve a intentar invalidación pendiente sin registrar visitante
        conectividad.establecerConectividad(true)
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(2, fcmRepo.llamadasProcesarPendiente)
        assertEquals(0, fcmRepo.llamadasRegistrar)

        // Extras de push privado tras cierre de sesión -> ignorados
        assertFalse(vm.procesarExtrasNotificacion("rec-77", "NUEVA_RECETA"))
        assertFalse(vm.procesarExtrasNotificacion("rec-77", "LIKE"))
        assertNull(vm.destinoPendiente.value)
    }

    @Test
    fun desasociarDispositivoUseCase_cancelaNotificacionesYRevocaEnCierreYExpiracion() = runTest {
        val auth = FakeAuthRepository(Usuario("u1", "Chef Ana", "ana@test.com"))
        val fcmRepo = FakeDispositivoFcmRepository()
        val notificador = com.perezgomez.recetario.util.FakeNotificadorSistema()
        val useCase = DesasociarDispositivoFcmUseCase(fcmRepo, auth, notificador)

        assertTrue(useCase().isSuccess)
        assertEquals(1, notificador.llamadasCancelarTodas)
        assertEquals(1, fcmRepo.llamadasDesasociar)

        assertTrue(useCase.porSesionExpirada().isSuccess)
        assertEquals(2, notificador.llamadasCancelarTodas)
        assertEquals(1, fcmRepo.llamadasInvalidarPorExpiracion)
    }
}
