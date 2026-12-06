package com.perezgomez.recetario.features.follow.domain.usecases

import com.perezgomez.recetario.features.auth.domain.entities.RolUsuario
import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.follow.domain.entities.CocineroSeguido
import com.perezgomez.recetario.features.follow.domain.entities.EstadoSeguimiento
import com.perezgomez.recetario.features.follow.domain.repositories.FollowRepository
import com.perezgomez.recetario.util.FakeAuthRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FollowUseCasesTest {

    private lateinit var followRepository: StubFollowRepository
    private lateinit var authCocinero: FakeAuthRepository
    private lateinit var authVisitante: FakeAuthRepository

    @Before
    fun setUp() {
        followRepository = StubFollowRepository()
        authCocinero = FakeAuthRepository(Usuario("user-1", "Chef Carlos", "carlos@test.com"))
        authVisitante = FakeAuthRepository(null)
    }

    @Test
    fun seguirYDejarDeSeguir_cocineroAOtroAutor_actualizaFlujoReactivo() = runTest {
        val observar = ObservarEstadoSeguimientoUseCase(followRepository, authCocinero)
        val seguir = SeguirCocineroUseCase(followRepository, authCocinero)
        val dejarDeSeguir = DejarDeSeguirCocineroUseCase(followRepository, authCocinero)

        assertFalse(observar("chef-2").first().siguiendo)

        val resSeguir = seguir("chef-2", esRecetaPropia = false).getOrThrow()
        assertTrue(resSeguir.siguiendo)
        assertTrue(observar("chef-2").first().siguiendo)

        val resDejar = dejarDeSeguir("chef-2", esRecetaPropia = false).getOrThrow()
        assertFalse(resDejar.siguiendo)
        assertFalse(observar("chef-2").first().siguiendo)
    }

    @Test
    fun prevencionAutoseguimiento_porIdOPorEsRecetaPropia_bloqueaOperacion() = runTest {
        val seguir = SeguirCocineroUseCase(followRepository, authCocinero)
        val dejarDeSeguir = DejarDeSeguirCocineroUseCase(followRepository, authCocinero)

        val porMismoId = seguir("user-1", esRecetaPropia = false)
        assertTrue(porMismoId.isFailure)
        assertEquals("No puedes seguirte a ti mismo.", porMismoId.exceptionOrNull()?.message)

        val porBanderaPropia = seguir("chef-2", esRecetaPropia = true)
        assertTrue(porBanderaPropia.isFailure)
        assertEquals("No puedes seguirte a ti mismo.", porBanderaPropia.exceptionOrNull()?.message)

        val dejarPropio = dejarDeSeguir("user-1", esRecetaPropia = true)
        assertTrue(dejarPropio.isFailure)
        assertEquals(0, followRepository.llamadasSeguir)
        assertEquals(0, followRepository.llamadasDejarDeSeguir)
    }

    @Test
    fun restriccionVisitante_bloqueaSeguirYDejarDeSeguirYEmiteFalse() = runTest {
        val observar = ObservarEstadoSeguimientoUseCase(followRepository, authVisitante)
        val seguir = SeguirCocineroUseCase(followRepository, authVisitante)
        val dejarDeSeguir = DejarDeSeguirCocineroUseCase(followRepository, authVisitante)

        assertFalse(observar("chef-2").first().siguiendo)

        val resSeguir = seguir("chef-2")
        assertTrue(resSeguir.isFailure)
        assertEquals("Inicia sesión para seguir a otros cocineros.", resSeguir.exceptionOrNull()?.message)

        val resDejar = dejarDeSeguir("chef-2")
        assertTrue(resDejar.isFailure)
        assertEquals(0, followRepository.llamadasSeguir)
        assertEquals(0, followRepository.llamadasDejarDeSeguir)
    }

    @Test
    fun autorEnBlanco_retornaErrorSinInvocarRepositorio() = runTest {
        val seguir = SeguirCocineroUseCase(followRepository, authCocinero)
        val res = seguir("")
        assertTrue(res.isFailure)
        assertEquals(0, followRepository.llamadasSeguir)
    }

    @Test
    fun refrescarEstadoSeguimiento_autenticadoInvocaRepo_visitanteYAutoseguimientoNoInvocan() = runTest {
        val refrescarCocinero = RefrescarEstadoSeguimientoUseCase(followRepository, authCocinero)
        val refrescarVisitante = RefrescarEstadoSeguimientoUseCase(followRepository, authVisitante)

        // Visitante no autenticado no realiza peticiones remotas
        val resVisitante = refrescarVisitante("chef-2")
        assertTrue(resVisitante.isFailure)
        assertEquals(0, followRepository.llamadasRefrescar)

        // Receta propia / mismo autor retorna false sin red
        val resPropio = refrescarCocinero("user-1").getOrThrow()
        assertFalse(resPropio.siguiendo)
        assertEquals(0, followRepository.llamadasRefrescar)

        // Otro cocinero sí sincroniza con el repositorio remoto
        followRepository.seguir("chef-2")
        val resOtro = refrescarCocinero("chef-2").getOrThrow()
        assertTrue(resOtro.siguiendo)
        assertEquals(1, followRepository.llamadasRefrescar)
    }

    @Test
    fun sincronizarYObservarSeguidos_requiereAutenticacionYEmiteListaReactiva() = runTest {
        val sincronizarCocinero = SincronizarSeguidosUseCase(followRepository, authCocinero)
        val sincronizarVisitante = SincronizarSeguidosUseCase(followRepository, authVisitante)
        val observarCocinero = ObservarSeguidosUseCase(followRepository, authCocinero)
        val observarVisitante = ObservarSeguidosUseCase(followRepository, authVisitante)

        assertTrue(sincronizarVisitante().isFailure)
        assertTrue(observarVisitante().first().isEmpty())
        assertEquals(0, followRepository.llamadasSincronizar)

        followRepository.seguir("chef-2")
        val lista = sincronizarCocinero().getOrThrow()
        assertEquals(listOf("chef-2"), lista.map { it.autorId })
        assertEquals(listOf("chef-2"), observarCocinero().first().map { it.autorId })
        assertEquals(1, followRepository.llamadasSincronizar)
    }

    @Test
    fun rolExploradorAutenticado_puedeSeguirDejarDeSeguirRefrescarYSincronizarSeguidos() = runTest {
        val authExplorador = FakeAuthRepository(
            Usuario("exp-1", "Explorador Luis", "luis@test.com", RolUsuario.EXPLORADOR),
        )
        val observar = ObservarEstadoSeguimientoUseCase(followRepository, authExplorador)
        val seguir = SeguirCocineroUseCase(followRepository, authExplorador)
        val dejarDeSeguir = DejarDeSeguirCocineroUseCase(followRepository, authExplorador)
        val refrescar = RefrescarEstadoSeguimientoUseCase(followRepository, authExplorador)
        val sincronizar = SincronizarSeguidosUseCase(followRepository, authExplorador)

        assertTrue(seguir("chef-2").getOrThrow().siguiendo)
        assertTrue(observar("chef-2").first().siguiendo)
        assertTrue(refrescar("chef-2").getOrThrow().siguiendo)
        assertEquals(listOf("chef-2"), sincronizar().getOrThrow().map { it.autorId })

        assertFalse(dejarDeSeguir("chef-2").getOrThrow().siguiendo)
        assertFalse(observar("chef-2").first().siguiendo)
    }

    private class StubFollowRepository : FollowRepository {
        private val seguidos = MutableStateFlow<Set<String>>(emptySet())
        var llamadasSeguir = 0
        var llamadasDejarDeSeguir = 0
        var llamadasRefrescar = 0
        var llamadasSincronizar = 0

        override fun observarEstadoSeguimiento(cocineroId: String): Flow<EstadoSeguimiento> =
            seguidos.map { EstadoSeguimiento(cocineroId = cocineroId, siguiendo = cocineroId in it, esSimulado = false) }

        override fun observarSeguidos(): Flow<List<CocineroSeguido>> =
            seguidos.map { set -> set.map { CocineroSeguido(autorId = it) } }

        override suspend fun refrescarEstadoSeguimiento(cocineroId: String): Result<EstadoSeguimiento> {
            llamadasRefrescar++
            return Result.success(
                EstadoSeguimiento(cocineroId = cocineroId, siguiendo = cocineroId in seguidos.value, esSimulado = false),
            )
        }

        override suspend fun sincronizarSeguidos(): Result<List<CocineroSeguido>> {
            llamadasSincronizar++
            return Result.success(seguidos.value.map { CocineroSeguido(autorId = it) })
        }

        override suspend fun seguir(cocineroId: String): Result<EstadoSeguimiento> {
            llamadasSeguir++
            seguidos.value = seguidos.value + cocineroId
            return Result.success(EstadoSeguimiento(cocineroId, siguiendo = true, esSimulado = false))
        }

        override suspend fun dejarDeSeguir(cocineroId: String): Result<EstadoSeguimiento> {
            llamadasDejarDeSeguir++
            seguidos.value = seguidos.value - cocineroId
            return Result.success(EstadoSeguimiento(cocineroId, siguiendo = false, esSimulado = false))
        }
    }
}
